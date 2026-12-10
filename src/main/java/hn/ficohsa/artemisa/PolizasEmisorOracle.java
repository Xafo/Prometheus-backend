package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza.*;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.CallableStatementCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class PolizasEmisorOracle implements Repositorio {
    private static final Logger LOG = LoggerFactory.getLogger(PolizasEmisorOracle.class);
    private static final String E = "FICOHSA.PR_INT_EMISOR.";
    private final ProcedimientosOracle oracle;
    private final JdbcTemplate jdbc;
    private final Object turnoColectivo = new Object();

    PolizasEmisorOracle(ProcedimientosOracle oracle, JdbcTemplate jdbc) {
        this.oracle = oracle;
        this.jdbc = jdbc;
    }

    @Override
    public List<Plan> planes(Contexto s) {
        return jdbc.query("""
            SELECT DISTINCT CUW.IDEMIWEB, P.CODPROD, P.DESCPROD, PP.CODPLAN, PP.REVPLAN,
                   SUBSTR(PP.DESCPLANPROD, 1, 150) DESCPLAN
            FROM FICOHSA.CONFIG_USUARIO_WEB CUW
            JOIN FICOHSA.PRODUCTO P ON P.CODPROD = CUW.CODPROD AND P.INDEMIWEB = 'S'
            JOIN FICOHSA.PROD_USUARIO_POL PUP ON PUP.CODPROD = P.CODPROD AND PUP.CODUSR = CUW.CODUSR
                AND PUP.CODGRPUSR = 'SISTEMAS' AND PUP.CODUSR = 'WSSO'
            JOIN FICOHSA.PLAN_PROD PP ON PP.CODPROD = CUW.CODPROD AND PP.CODPLAN = CUW.CODPLAN
                AND PP.REVPLAN = CUW.REVPLAN AND PP.STSPLAN NOT IN ('INH')
            WHERE CUW.CODUSRWEB = ? AND CUW.CODINTER = ?
            ORDER BY P.CODPROD, PP.CODPLAN, CUW.IDEMIWEB
            """, (r, n) -> new Plan(r.getLong("IDEMIWEB"), texto(r, "CODPROD"), texto(r, "DESCPROD"),
                texto(r, "CODPLAN"), texto(r, "REVPLAN"), texto(r, "DESCPLAN")), s.usuario(), s.intermediario());
    }

    @Override
    public List<Direccion> direcciones(String cliente) {
        return oracle.cursor(E + "GET_DIREC_COBRO", (r, n) -> new Direccion(r.getInt("NUMDIR"), texto(r, "DIREC")), cliente);
    }

    @Override
    public Poliza crear(String cliente, Solicitud s, boolean colectiva) {
        if (!colectiva) return crear(cliente, s, "CREAR_POLIZA");
        synchronized (turnoColectivo) {
            var p = crear(cliente, s, "CREAR_POLIZA_OMERHSA");
            int cert = ultimo(p.idepol());
            var codigos = jdbc.query("SELECT CODCLI FROM FICOHSA.CERTIFICADO WHERE IDEPOL = ? AND NUMCERT = ?",
                (r, n) -> texto(r, "CODCLI"), p.idepol(), cert);
            if (cert <= 0 || codigos.size() != 1 || !codigos.get(0).equals(cliente.trim())) throw carrera();
            return new Poliza(p.idepol(), p.numero(), cert);
        }
    }

    private Poliza crear(String cliente, Solicitud s, String proc) {
        return jdbc.execute("{call " + E + proc + "(?,?,?,?,?,?,?,?,?,?,?,?)}", (CallableStatementCallback<Poliza>) c -> {
            c.setLong(1, s.idEmiWeb());
            c.setNull(2, Types.NUMERIC);
            c.setString(3, cliente);
            c.setDate(4, Date.valueOf(s.inicioVigencia()));
            c.setString(5, s.oficinaEmision());
            c.setString(6, s.oficinaSuscripcion());
            c.setString(7, s.moneda());
            c.setInt(8, s.direccionCobro());
            c.registerOutParameter(9, Types.NUMERIC);
            for (int i = 10; i <= 12; i++) c.registerOutParameter(i, Types.VARCHAR);
            c.execute();
            verificar(proc, c.getString(11), c.getString(12));
            long id = c.getLong(9);
            if (id <= 0) throw new Rechazo(422, "ORACLE", null, "Oracle no devolvió la póliza creada.");
            return new Poliza(id, Objects.toString(c.getString(10), ""), 1);
        });
    }

    @Override
    public List<FormaPago> formas(long id) {
        return oracle.cursor(E + "CONSULTA_FORMA_PAGO",
            (r, n) -> new FormaPago(texto(r, "CODPLAN"), texto(r, "NOMPLAN"), r.getInt("NROGIROS")), id);
    }

    @Override
    public Prima tarificar(Expediente e, String plan, String modalidad) {
        if (e.colectiva()) {
            synchronized (turnoColectivo) {
                verificarCertificado(e);
                tarificar(e.poliza(), "TARIFICA_OMER", plan, modalidad);
                verificarCertificado(e);
                return prima(e);
            }
        }
        tarificar(e.poliza(), "TARIFICA", plan, modalidad);
        return prima(e);
    }

    private void tarificar(Poliza p, String proc, String plan, String modalidad) {
        jdbc.execute("{call " + E + proc + "(?,?,?,?,?,?)}", (CallableStatementCallback<Void>) c -> {
            c.setLong(1, p.idepol());
            c.setInt(2, p.certificado());
            c.setString(3, plan);
            c.setString(4, modalidad);
            c.registerOutParameter(5, Types.VARCHAR);
            c.registerOutParameter(6, Types.VARCHAR);
            c.execute();
            verificar(proc, c.getString(5), c.getString(6));
            return null;
        });
    }

    @Override
    public Prima prima(Expediente e) {
        return oracle.cursor(E + "CONSULTA_PRIMA", (r, n) -> {
            if (!columna(r.getMetaData(), "MTOPRIMATOTAL")) return Prima.vacia(e.moneda());
            var total = valor(r, "MTOPRIMATOTAL");
            return new Prima(total.signum() > 0, e.moneda(), valor(r, "MTOPRIMANETA"), valor(r, "MTOGASTOS"),
                valor(r, "MTORECARGOS"), valor(r, "MTOIVA"), total, "", valor(r, "MTOPRIGIRO"),
                valor(r, "NUMGIRO").intValue(), valor(r, "MTOGIROS"));
        }, e.poliza().idepol()).stream().filter(Prima::calculada).findFirst().orElseGet(() -> Prima.vacia(e.moneda()));
    }

    @Override
    public Emision emitir(Expediente e, String plan, String modalidad) {
        var p = e.poliza();
        if (!e.colectiva()) {
            emitir(p, "EMITIR", plan, modalidad);
            return new Emision(true, p.numero(), p.certificado(), null, null, null);
        }
        synchronized (turnoColectivo) {
            verificarCertificado(e);
            emitir(p, "EMITIR_OMER", plan, modalidad);
            try {
                Long operacion = jdbc.execute("{call " + E + "OPERACION_OMER(?,?,?,?)}", (CallableStatementCallback<Long>) c -> {
                    c.setString(1, Long.toString(p.idepol()));
                    c.setString(2, Integer.toString(p.certificado()));
                    c.setNull(3, Types.VARCHAR);
                    c.registerOutParameter(4, Types.NUMERIC);
                    c.execute();
                    long numero = c.getLong(4);
                    return numero > 0 ? numero : null;
                });
                return new Emision(true, p.numero(), p.certificado(), operacion, null, null);
            } catch (org.springframework.dao.DataAccessException error) {
                LOG.warn("Se emitió el certificado {}, pero no se pudo leer su operación.", p.certificado(), error);
                return new Emision(true, p.numero(), p.certificado(), null, null,
                    "El certificado se emitió. No se pudo consultar el número de operación.");
            }
        }
    }

    private void emitir(Poliza p, String proc, String plan, String modalidad) {
        jdbc.execute("{call " + E + proc + "(?,?,?,?,?)}", (CallableStatementCallback<Void>) c -> {
            c.setLong(1, p.idepol());
            c.setString(2, plan);
            c.setString(3, modalidad);
            c.registerOutParameter(4, Types.VARCHAR);
            c.registerOutParameter(5, Types.VARCHAR);
            c.execute();
            verificar(proc, c.getString(4), c.getString(5));
            return null;
        });
    }

    @Override
    public Beneficiarios beneficiarios(long id) {
        record Fila(int orden, Beneficiario beneficiario) {}
        var filas = oracle.cursor(E + "SP_CONSULTA_BENEFICIARIO_GUARDADO", (r, n) ->
            new Fila(r.getInt("ORDEN"), new Beneficiario(texto(r, "CODLVAL"), texto(r, "DESCRIP"), valor(r, "MTOCESIONARIO"))), id);
        var opciones = new LinkedHashMap<String, hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion>();
        for (var fila : filas) {
            var b = fila.beneficiario();
            if (!b.codigo().isEmpty()) opciones.putIfAbsent(b.codigo(),
                new hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion(b.codigo(), b.descripcion()));
        }
        return new Beneficiarios(List.copyOf(opciones.values()),
            filas.stream().filter(f -> f.orden() == 1).map(Fila::beneficiario).findFirst().orElse(null));
    }

    @Override
    public void guardarBeneficiario(long id, String codigo, BigDecimal monto) {
        try {
            oracle.llamar(E + "SP_INSERTA_ENDOSO_BENEF", codigo, id, monto);
        } catch (org.springframework.dao.DataAccessException error) {
            if (error.getMostSpecificCause() instanceof SQLException sql && sql.getErrorCode() == 1403) {
                throw new Rechazo(409, "DATOS_INCOMPLETOS", null, "Guarda los datos particulares antes del beneficiario.");
            }
            throw error;
        }
    }

    private int ultimo(long id) {
        Integer cert = jdbc.execute("{call " + E + "OBTENER_CERT_OMERHSA(?,?)}", (CallableStatementCallback<Integer>) c -> {
            c.setLong(1, id);
            c.registerOutParameter(2, Types.NUMERIC);
            c.execute();
            return c.getInt(2);
        });
        return cert == null ? 0 : cert;
    }

    private void verificarCertificado(Expediente e) {
        if (ultimo(e.poliza().idepol()) != e.poliza().certificado()) throw carrera();
    }

    private static Rechazo carrera() {
        return new Rechazo(409, "CERTIFICADO_DESPLAZADO", null, "Otra emisión está en curso en la póliza colectiva. Inicia una nueva emisión.");
    }

    private static void verificar(String proc, String codigo, String descripcion) {
        var limpia = Objects.toString(codigo, "").trim().replaceFirst("^-", "");
        if ((limpia.isEmpty() || "0".equals(limpia)) && (descripcion == null || descripcion.isBlank())) return;
        if ("20219".equals(limpia)) throw new Rechazo(422, "SIN_COLECTIVA", null, "No hay póliza colectiva OMERHSA abierta para este mes.");
        LOG.warn("Oracle rechazó {} con código {}.", proc, limpia);
        throw new Rechazo(422, "REGLA_NEGOCIO", null, "Oracle no pudo completar la operación.");
    }

    private static String texto(ResultSet r, String c) throws SQLException { return Objects.toString(r.getString(c), "").trim(); }

    private static boolean columna(ResultSetMetaData meta, String nombre) throws SQLException {
        for (int i = 1; i <= meta.getColumnCount(); i++) if (nombre.equalsIgnoreCase(meta.getColumnLabel(i))) return true;
        return false;
    }

    private static BigDecimal valor(ResultSet r, String nombre) throws SQLException {
        return columna(r.getMetaData(), nombre) ? Objects.requireNonNullElse(r.getBigDecimal(nombre), BigDecimal.ZERO) : BigDecimal.ZERO;
    }
}
