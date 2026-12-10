package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.bandeja.aplicacion.ConsultarBandeja.Cotizacion;
import hn.ficohsa.artemisa.bandeja.aplicacion.PapeleriaCotizacion.*;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
final class PdfCotizacionChromium implements Renderizador {
    private static final long TAMANO_MAXIMO = 32L * 1024 * 1024;
    private static final Set<String> ETIQUETAS = Set.of("p", "div", "span", "h1", "h2", "h3", "h4", "table", "thead",
        "tbody", "tr", "th", "td", "b", "strong", "i", "em", "u", "ul", "ol", "li", "blockquote", "pre", "center");
    private final Semaphore turnos = new Semaphore(2, true);
    private final String ejecutable;

    PdfCotizacionChromium(@Value("${ARTEMISA_PDF_EJECUTABLE:}") String ejecutable) { this.ejecutable = ejecutable; }

    @Override
    public byte[] generar(Cotizacion cotizacion, Anexo anexo) {
        if (ejecutable.isBlank() || !Files.isRegularFile(Path.of(ejecutable))) {
            throw new NoDisponible("Configura la ruta de Microsoft Edge o Chromium para generar el PDF.");
        }
        if (!turnos.tryAcquire()) throw new NoDisponible("Hay documentos en preparación. Intenta nuevamente.");
        Path carpeta = null;
        Process proceso = null;
        try {
            carpeta = Files.createTempDirectory("prometheus-pdf-");
            var pagina = carpeta.resolve("cotizacion.html");
            var pdf = carpeta.resolve("cotizacion.pdf");
            Files.writeString(pagina, documento(cotizacion, anexo));
            proceso = new ProcessBuilder(ejecutable, "--headless", "--disable-gpu", "--disable-extensions",
                "--no-first-run", "--disable-background-networking", "--disable-sync", "--no-pdf-header-footer",
                "--host-resolver-rules=MAP * ~NOTFOUND", "--user-data-dir=" + carpeta.resolve("perfil"),
                "--print-to-pdf=" + pdf, pagina.toUri().toString())
                .redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!proceso.waitFor(45, TimeUnit.SECONDS) || proceso.exitValue() != 0 || !Files.isRegularFile(pdf) ||
                Files.size(pdf) < 5 || Files.size(pdf) > TAMANO_MAXIMO) {
                throw new NoDisponible("No se pudo generar el PDF de la cotización.");
            }
            var bytes = Files.readAllBytes(pdf);
            if (bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F') {
                throw new NoDisponible("El navegador no generó un PDF válido.");
            }
            return bytes;
        } catch (IOException e) {
            throw new NoDisponible("No se pudo iniciar la generación del PDF.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NoDisponible("La generación del PDF fue interrumpida.");
        } finally {
            if (proceso != null && proceso.isAlive()) {
                proceso.descendants().forEach(ProcessHandle::destroyForcibly);
                proceso.destroyForcibly();
            }
            if (carpeta != null) borrar(carpeta);
            turnos.release();
        }
    }

    static String documento(Cotizacion c, Anexo anexo) throws IOException {
        var html = new StringBuilder("""
            <!doctype html><html lang="es"><head><meta charset="utf-8">
            <meta http-equiv="Content-Security-Policy" content="default-src 'none';style-src 'unsafe-inline';base-uri 'none';form-action 'none'">
            <title>Cotización</title><style>
            @page{size:letter;margin:18mm}body{color:#15274a;font:11pt Arial,sans-serif}
            header{border-bottom:2px solid #1c4990;padding-bottom:8px}
            table{border-collapse:collapse;max-width:100%}th,td{border:1px solid #aab6c8;padding:5px}
            section+section{break-before:page}footer{border-top:1px solid #aab6c8;margin-top:12px}
            </style></head><body>
            """);
        html.append("<header><strong>Ficohsa Seguros</strong><h1>Cotización ").append(c.idepol()).append("</h1><p>")
            .append(escapar(c.cliente())).append(" · ").append(escapar(c.plan())).append("</p></header>");
        for (String bloque : anexo.bloques()) html.append("<section>").append(limpiar(bloque)).append("</section>");
        if (anexo.pie() != null && !anexo.pie().isBlank()) html.append("<footer>").append(limpiar(anexo.pie())).append("</footer>");
        return html.append("</body></html>").toString();
    }

    static String limpiar(String entrada) throws IOException {
        var limpio = new StringBuilder();
        new ParserDelegator().parse(new StringReader(entrada), new HTMLEditorKit.ParserCallback() {
            @Override
            public void handleStartTag(HTML.Tag tag, MutableAttributeSet atributos, int pos) {
                if (!ETIQUETAS.contains(tag.toString())) return;
                limpio.append('<').append(tag);
                if (tag == HTML.Tag.TD || tag == HTML.Tag.TH) {
                    for (var atributo : new HTML.Attribute[]{HTML.Attribute.ROWSPAN, HTML.Attribute.COLSPAN}) {
                        var valor = Objects.toString(atributos.getAttribute(atributo), "");
                        if (valor.matches("[1-9][0-9]?")) limpio.append(' ').append(atributo).append("=\"").append(valor).append('"');
                    }
                }
                limpio.append('>');
            }

            @Override
            public void handleEndTag(HTML.Tag tag, int pos) {
                if (ETIQUETAS.contains(tag.toString())) limpio.append("</").append(tag).append('>');
            }

            @Override
            public void handleSimpleTag(HTML.Tag tag, MutableAttributeSet atributos, int pos) {
                if (tag == HTML.Tag.BR || tag == HTML.Tag.HR) limpio.append('<').append(tag).append('>');
            }

            @Override
            public void handleText(char[] data, int pos) { limpio.append(escapar(new String(data))); }
        }, true);
        return limpio.toString();
    }

    private static String escapar(String texto) {
        return Objects.toString(texto, "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static void borrar(Path carpeta) {
        try (var archivos = Files.walk(carpeta)) {
            for (var p : archivos.sorted(Comparator.reverseOrder()).toList()) {
                try { Files.deleteIfExists(p); }
                catch (IOException e) { p.toFile().deleteOnExit(); }
            }
        } catch (IOException e) {
            carpeta.toFile().deleteOnExit();
        }
    }
}
