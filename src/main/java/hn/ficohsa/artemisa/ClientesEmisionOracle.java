package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.emisor.aplicacion.ClientesEmision;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class ClientesEmisionOracle implements ClientesEmision {
    private final ProcedimientosOracle oracle;

    ClientesEmisionOracle(ProcedimientosOracle oracle) {
        this.oracle = oracle;
    }

    @Override
    public Cumplimiento verificarCumplimiento(String documento) {
        String resultado = oracle.texto("WSSO.PKG_CLIENTE_JURIDICO.CONSULTA_CLIENTE", documento, null);
        return switch (resultado == null ? "" : resultado.trim()) {
            case "0" -> Cumplimiento.LIBRE;
            case "2" -> Cumplimiento.PEP;
            default -> Cumplimiento.BLOQUEADO;
        };
    }

    @Override
    public Optional<Cliente> buscar(String documento) {
        return oracle.cursor("FICOHSA.PR_INT_SERWEB.GET_CLIENTE_EMI", (r, n) -> {
            String nombre = Stream.of(r.getString("CNOMBRE"), r.getString("CAPELLIDO"), r.getString("CAPELLIDO2"))
                .filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.joining(" "));
            return new Cliente(r.getString("CCODCLI"), nombre, r.getString("CIDENTIDAD"), r.getString("TIPOPER"));
        }, documento).stream().filter(c -> c.codigo() != null && !c.codigo().isBlank()).findFirst();
    }

    @Override
    public Optional<String> estado(String codigo) {
        return oracle.cursor("WSSO.PKG_CLIENTE_JURIDICO.CONSULTA_CLIENTE_ACTUALIZAR",
            (r, n) -> r.getString("STSCLI"), codigo).stream()
            .filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty()).findFirst();
    }
}
