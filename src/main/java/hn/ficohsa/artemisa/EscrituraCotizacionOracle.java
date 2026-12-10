package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.cotizador.aplicacion.CrearCotizacion;
import java.sql.Date;
import java.sql.Types;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.jdbc.core.CallableStatementCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class EscrituraCotizacionOracle implements CrearCotizacion.Escritura {
    private final JdbcTemplate jdbc;

    EscrituraCotizacionOracle(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    @Transactional
    public long guardar(CrearCotizacion.Registro registro) {
        var plan = registro.plan();
        var datos = registro.datos();
        long idepol = jdbc.execute("{call WSSO.PKG_COTIZADORES.CREAR_POLIZA(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)}",
            (CallableStatementCallback<Long>) cmd -> {
                cmd.setString(1, plan.producto());
                cmd.setString(2, registro.intermediario());
                cmd.setString(3, plan.plan());
                cmd.setString(4, plan.revision());
                cmd.setBigDecimal(5, registro.punto());
                cmd.setNull(6, Types.NUMERIC);
                cmd.setString(7, registro.cliente());
                cmd.setDate(8, Date.valueOf(LocalDate.now(ZoneId.of("America/Tegucigalpa"))));
                cmd.setString(9, datos.sucursal());
                cmd.setString(10, datos.sucursal());
                cmd.setString(11, datos.moneda());
                cmd.setInt(12, 1);
                cmd.registerOutParameter(13, Types.NUMERIC);
                cmd.registerOutParameter(14, Types.VARCHAR);
                cmd.registerOutParameter(15, Types.VARCHAR);
                cmd.registerOutParameter(16, Types.VARCHAR);
                cmd.execute();
                String codigo = cmd.getString(15);
                long id = cmd.getLong(13);
                if ((codigo != null && !codigo.isBlank()) || id <= 0) {
                    throw new CrearCotizacion.Rechazo(422, "Oracle no pudo crear la cotización.");
                }
                return id;
            });
        jdbc.execute("{call WSSO.PKG_COTIZADORES.SP_GRABA_COTIZACION(?,?,?,?,?,?,?,?,?,?,?,?,?,?)}",
            (CallableStatementCallback<Void>) cmd -> {
                cmd.setString(1, plan.producto());
                cmd.setString(2, registro.intermediario());
                cmd.setString(3, plan.plan());
                cmd.setString(4, plan.revision());
                cmd.setBigDecimal(5, registro.punto());
                cmd.setString(6, registro.cliente());
                cmd.setLong(7, idepol);
                cmd.setString(8, datos.nombre());
                cmd.setString(9, datos.telefono());
                cmd.setString(10, datos.celular());
                cmd.setString(11, datos.email());
                cmd.setString(12, registro.usuario());
                cmd.setString(13, datos.identidad());
                cmd.setString(14, datos.direccion());
                cmd.execute();
                return null;
            });
        Integer total = jdbc.queryForObject(
            "SELECT COUNT(*) FROM WSSO.COTIZACIONES WHERE IDEPOL = ? AND CODUSUARIO = ?",
            Integer.class, idepol, registro.usuario());
        if (!Integer.valueOf(1).equals(total)) {
            throw new CrearCotizacion.Rechazo(422, "No se pudo registrar la cotización.");
        }
        return idepol;
    }
}
