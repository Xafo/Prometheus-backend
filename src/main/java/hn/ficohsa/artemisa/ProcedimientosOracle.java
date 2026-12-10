package hn.ficohsa.artemisa;

import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.jdbc.core.CallableStatementCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class ProcedimientosOracle {
    private final JdbcTemplate jdbc;

    ProcedimientosOracle(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    <T> List<T> cursor(String procedimiento, RowMapper<T> mapa, Object... entradas) {
        return ejecutar(procedimiento, Types.REF_CURSOR, (llamada, salida) -> {
            var filas = new ArrayList<T>();
            try (ResultSet cursor = (ResultSet) llamada.getObject(salida)) {
                if (cursor != null) {
                    while (cursor.next()) filas.add(mapa.mapRow(cursor, filas.size()));
                }
            }
            return filas;
        }, entradas);
    }

    record Nulo(int tipo) {}

    void llamar(String procedimiento, Object... entradas) {
        String argumentos = String.join(",", Collections.nCopies(entradas.length, "?"));
        jdbc.execute("{call " + procedimiento + "(" + argumentos + ")}",
            (CallableStatementCallback<Void>) llamada -> {
                enlazar(llamada, entradas);
                llamada.execute();
                return null;
            });
    }

    private static void enlazar(CallableStatement llamada, Object[] entradas) throws SQLException {
        for (int i = 0; i < entradas.length; i++) {
            Object valor = entradas[i];
            if (valor instanceof Nulo nulo) llamada.setNull(i + 1, nulo.tipo());
            else if (valor == null) llamada.setNull(i + 1, Types.VARCHAR);
            else llamada.setObject(i + 1, valor);
        }
    }

    String texto(String procedimiento, Object... entradas) {
        return ejecutar(procedimiento, Types.VARCHAR, CallableStatement::getString, entradas);
    }

    private <T> T ejecutar(String procedimiento, int tipoSalida, LectorSalida<T> lector, Object... entradas) {
        String argumentos = String.join(",", Collections.nCopies(entradas.length + 1, "?"));
        return jdbc.execute("{call " + procedimiento + "(" + argumentos + ")}",
            (CallableStatementCallback<T>) llamada -> {
                enlazar(llamada, entradas);
                int salida = entradas.length + 1;
                llamada.registerOutParameter(salida, tipoSalida);
                llamada.execute();
                return lector.leer(llamada, salida);
            });
    }

    private interface LectorSalida<T> {
        T leer(CallableStatement llamada, int salida) throws SQLException;
    }
}
