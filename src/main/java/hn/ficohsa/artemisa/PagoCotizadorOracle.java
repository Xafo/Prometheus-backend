package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.cotizador.aplicacion.PagoCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.CrearCotizacion;
import java.sql.Types;
import java.util.List;
import org.springframework.jdbc.core.CallableStatementCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class PagoCotizadorOracle implements PagoCotizador {
    private final ProcedimientosOracle oracle;
    private final JdbcTemplate jdbc;

    PagoCotizadorOracle(ProcedimientosOracle oracle, JdbcTemplate jdbc) {
        this.oracle = oracle;
        this.jdbc = jdbc;
    }

    @Override
    public List<Forma> formas(long idepol) {
        return oracle.cursor("FICOHSA.PR_INT_EMISOR.CONSULTA_FORMA_PAGO",
            (r, n) -> new Forma(java.util.Objects.toString(r.getString("CODPLAN"), "").trim(), r.getString("NOMPLAN"),
                r.getInt("NROGIROS")), idepol);
    }

    @Override
    public void tarificar(long idepol, String codigo) {
        if (!codigo.matches("[A-Za-z0-9]{1,20}-[A-Za-z0-9]{1,20}")) {
            throw new CrearCotizacion.Rechazo(400, "Forma de pago no válida.");
        }
        var partes = codigo.split("-");
        Boolean exito = jdbc.execute("{call FICOHSA.PR_INT_EMISOR.TARIFICA(?,?,?,?,?,?)}",
            (CallableStatementCallback<Boolean>) cmd -> {
                cmd.setLong(1, idepol);
                cmd.setInt(2, 1);
                cmd.setString(3, partes[0]);
                cmd.setString(4, partes[1]);
                cmd.registerOutParameter(5, Types.VARCHAR);
                cmd.registerOutParameter(6, Types.VARCHAR);
                cmd.execute();
                String error = cmd.getString(5);
                String descripcion = cmd.getString(6);
                return (error == null || error.isBlank()) && (descripcion == null || descripcion.isBlank());
            });
        if (!Boolean.TRUE.equals(exito)) {
            throw new CrearCotizacion.Rechazo(422, "Oracle no pudo calcular la prima.");
        }
    }
}
