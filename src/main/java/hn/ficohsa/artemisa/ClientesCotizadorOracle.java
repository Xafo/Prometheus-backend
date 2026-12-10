package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.cotizador.aplicacion.ClientesCotizador;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class ClientesCotizadorOracle implements ClientesCotizador {
    private final ProcedimientosOracle oracle;

    ClientesCotizadorOracle(ProcedimientosOracle oracle) {
        this.oracle = oracle;
    }

    @Override
    public Optional<Cliente> buscar(String identidad) {
        return oracle.cursor("WSSO.PKG_COTIZADORES.SP_VERIFICA_CLIENTE", (r, n) -> {
            String codigo = r.getString("codcli");
            return new Cliente(codigo, java.util.Objects.toString(r.getString("nomcliente"), ""),
                limpiar(r.getString("fijo")), limpiar(r.getString("movil")), limpiar(r.getString("email")),
                limpiar(r.getString("direccion")), r.getInt("pep") > 0, CODIGO_GENERICO.equals(codigo));
        }, identidad).stream().findFirst();
    }

    private static String limpiar(String dato) {
        return dato == null || "0".equals(dato.trim()) ? "" : dato.trim();
    }
}
