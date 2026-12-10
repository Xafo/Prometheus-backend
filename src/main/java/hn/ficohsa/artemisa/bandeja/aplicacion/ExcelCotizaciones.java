package hn.ficohsa.artemisa.bandeja.aplicacion;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ExcelCotizaciones {
    private static final String HOJA = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PAQUETE_REL = "http://schemas.openxmlformats.org/package/2006/relationships";

    private ExcelCotizaciones() {}

    public static byte[] generar(List<ConsultarBandeja.Cotizacion> filas) {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            entrada(zip, "[Content_Types].xml", """
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                <Default Extension="xml" ContentType="application/xml"/>
                <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                </Types>
                """);
            entrada(zip, "_rels/.rels", relaciones(relacion("rId1", "officeDocument", "xl/workbook.xml")));
            entrada(zip, "xl/_rels/workbook.xml.rels", relaciones(relacion("rId1", "worksheet", "worksheets/sheet1.xml")
                + relacion("rId2", "styles", "styles.xml")));
            entrada(zip, "xl/workbook.xml", "<workbook xmlns=\"" + HOJA + "\" xmlns:r=\"" + REL + "\">"
                + "<sheets><sheet name=\"Cotizaciones\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            entrada(zip, "xl/styles.xml", """
                <styleSheet xmlns="%s">
                <numFmts count="1"><numFmt numFmtId="164" formatCode="yyyy-mm-dd"/></numFmts>
                <fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
                <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
                <borders count="1"><border/></borders>
                <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
                <cellXfs count="4"><xf xfId="0"/><xf xfId="0" fontId="1" applyFont="1"/>
                <xf xfId="0" numFmtId="164" applyNumberFormat="1"/><xf xfId="0" numFmtId="4" applyNumberFormat="1"/></cellXfs>
                <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
                </styleSheet>
                """.formatted(HOJA));
            entrada(zip, "xl/worksheets/sheet1.xml", hoja(filas));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el Excel.", e);
        }
        return bytes.toByteArray();
    }

    private static String hoja(List<ConsultarBandeja.Cotizacion> filas) {
        var h = new StringBuilder("<worksheet xmlns=\"" + HOJA + "\">"
            + "<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>"
            + "<cols><col min=\"1\" max=\"19\" width=\"18\" customWidth=\"1\"/></cols><sheetData>");
        fila(h, 1, "N.º cotización", "Fecha", "Producto", "Plan", "Cliente", "Documento", "Moneda", "Prima neta",
            "Gastos de emisión", "Recargos", "Impuesto", "Prima total", "Etapa", "Agente", "Sucursal", "Punto de servicio",
            "Teléfono", "Celular", "Correo");
        int i = 2;
        for (var c : filas) {
            fila(h, i++, c.idepol(), c.fechaIngreso() == null ? null : c.fechaIngreso().toLocalDate(), c.codProd(),
                c.plan(), c.cliente(), c.documento(), c.moneda(), c.primaNeta(), c.gastosEmision(), c.recargos(), c.impuesto(),
                c.primaTotal(), c.etapa(), c.agente(), c.sucursal(), c.descPuntoServicio(), c.telefono(), c.celular(), c.email());
        }
        return h.append("</sheetData></worksheet>").toString();
    }

    private static void fila(StringBuilder h, int numero, Object... valores) {
        h.append("<row r=\"").append(numero).append("\">");
        for (int i = 0; i < valores.length; i++) {
            var dato = valores[i];
            if (dato == null) continue;
            h.append("<c r=\"").append((char) ('A' + i)).append(numero).append('"');
            if (dato instanceof LocalDate fecha) {
                h.append(" s=\"2\"><v>").append(ChronoUnit.DAYS.between(LocalDate.of(1899, 12, 30), fecha)).append("</v>");
            } else if (dato instanceof Number) {
                if (dato instanceof java.math.BigDecimal) h.append(" s=\"3\"");
                h.append("><v>").append(dato).append("</v>");
            } else {
                if (numero == 1) h.append(" s=\"1\"");
                h.append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(xml(dato.toString())).append("</t></is>");
            }
            h.append("</c>");
        }
        h.append("</row>");
    }

    private static String xml(String valor) {
        return valor.replaceAll("[^\\x09\\x0A\\x0D\\x20-\\uD7FF\\uE000-\\uFFFD\\x{10000}-\\x{10FFFF}]", "")
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String relaciones(String internas) { return "<Relationships xmlns=\"" + PAQUETE_REL + "\">" + internas + "</Relationships>"; }
    private static String relacion(String id, String tipo, String destino) {
        return "<Relationship Id=\"" + id + "\" Type=\"" + REL + "/" + tipo + "\" Target=\"" + destino + "\"/>";
    }

    private static void entrada(ZipOutputStream zip, String nombre, String texto) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(("<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + texto).getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
