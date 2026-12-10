package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.bandeja.aplicacion.PapeleriaCotizacion.*;

import java.util.Objects;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class PapeleriaCotizacionOracle implements Anexos {
    private static final String ENVIAR = "WSSO.PKG_COTIZADORES.sp_envia_papeleria";
    private final ProcedimientosOracle oracle;

    PapeleriaCotizacionOracle(ProcedimientosOracle oracle) { this.oracle = oracle; }

    @Override
    public Anexo obtener(long id) {
        var salida = Objects.toString(oracle.texto(ENVIAR, id, null, 0), "").trim();
        long anexo;
        try {
            anexo = Long.parseLong(salida);
            if (anexo <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            throw new NoDisponible("El sistema de pólizas no devolvió un anexo para imprimir.");
        }
        var partes = oracle.cursor("WSSO.PR_WEB_IMPRESION.CONSULTAR_ANEXO", (r, n) ->
            Objects.toString(r.getString("TEXTOANEXO"), ""), anexo).stream().filter(t -> !t.isBlank()).toList();
        var pies = oracle.cursor("WSSO.PR_WEB_IMPRESION.CONSULTA_PLANREV_ANEXO", (r, n) ->
            Objects.toString(r.getString("FOOTER"), ""), anexo);
        return new Anexo(partes, pies.stream().filter(t -> !t.isBlank()).findFirst().orElse(""));
    }

    @Override
    public void enviar(long id, String correo) {
        var resultado = Objects.toString(oracle.texto(ENVIAR, id, correo, -1), "").trim();
        if (!"1".equals(resultado)) {
            throw new NoDisponible("2".equals(resultado) ? "El sistema de pólizas informó un problema al enviar el correo."
                : "El sistema de pólizas no confirmó el resultado del envío.");
        }
    }
}
