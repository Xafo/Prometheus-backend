package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.bandeja.aplicacion.ConsultarBandeja.*;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class BandejaOracle implements Repositorio {
    private static final String COLUMNAS = """
        C.IDEPOL, C.FECHAINGRESO, C.CODPROD, C.CODPLAN, C.REVPLAN,
        FICOHSA.PR_INT_CATALOGO.GET_DESCPLAN(C.CODPROD, C.CODPLAN, C.REVPLAN) PLAN,
        NVL(UPPER(C.NOMBRE_CLIENTE), ' ') NOMBRE_CLI,
        NVL(C.DOCUMENTO, ' ') DOCUMENTO,
        (SELECT SUBSTR(L.DESCRIP, 1, 50) FROM LVAL L WHERE L.TIPOLVAL = 'TIPOMON' AND L.CODLVAL = PP.CODMONEDA) MONEDA,
        PP.CODMONEDA,
        NVL(PP2.MTOPRIMANETA, 0) PRIMA_NETA, NVL(PP2.MTOGASTOS, 0) GASTOS_EMISION,
        NVL(PP2.MTORECARGOS, 0) RECARGOS, NVL(PP2.MTOIVA, 0) IMPUESTO, NVL(PP2.MTOPRIMATOTAL, 0) PRIMATOTAL,
        CASE WHEN PP2.CODPLAN IS NOT NULL THEN PP2.CODPLAN || '-' || PP2.MODPLAN END FORMA_PAGO,
        NVL(PP2.MTOPRIGIRO, 0) PRIMERA_CUOTA, NVL(PP2.NUMGIRO, 0) CUOTAS_RESTANTES, NVL(PP2.MTOGIROS, 0) MONTO_CUOTA,
        NVL((SELECT BE.TXT_DESC FROM BPM_GESTION_HEADER BGH, BPM_ETAPA BE
              WHERE BGH.COD_ETAPA = BE.COD_ETAPA AND BGH.COD_GESTION = C.IDGESTION), 'N/A') ETAPA,
        NVL(C.IDGESTION, 0) GESTION,
        (SELECT V.DESCRIPCION FROM VW_AGENTES_ONLINE V WHERE V.CODIGO = C.CODINTER) AGENTE,
        C.CODINTER,
        (SELECT O.DESCOFICINA FROM OFICINA O WHERE O.CODOFI = PP.CODOFIEMI) SUCURSAL,
        C.PUNTOSERVICIO,
        (SELECT VE.NOM_OFICIAL FROM V_ESTR_COMERCIAL VE WHERE VE.CODPUNTOSERVICIO = C.PUNTOSERVICIO) DESC_PUNTOSERVICIO,
        NVL(C.TELEFONO, '0') TELEFONO, NVL(C.CELULAR, '0') CELULAR, NVL(C.EMAIL, ' ') EMAIL,
        NVL(C.DIRECCION, ' ') DIRECCION,
        NVL(C.CODUSUARIO, ' ') USUARIO, NVL(C.CODUSUARIO_MOD, ' ') USUARIO_MOD, C.FECHAMOD FEC_MOD,
        (SELECT P.CODAREA FROM PRODUCTO P WHERE P.CODPROD = PP.CODPROD) AREA
        """;
    private static final String DESDE = """
        FROM WSSO.COTIZACIONES C
        JOIN POLIZA PP ON PP.IDEPOL = C.IDEPOL
        LEFT JOIN PRIMA_POL_ONLINE PP2 ON PP2.IDEPOL = C.IDEPOL
        """;
    private static final String RANGO = " C.CODUSUARIO = ? AND C.FECHAINGRESO >= ? AND C.FECHAINGRESO < ?";
    private final JdbcTemplate jdbc;

    BandejaOracle(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private record Fila(Cotizacion cotizacion, long total) {}
    private record Opcion(Plan plan, Punto punto) {}

    @Override
    public Pagina listar(String usuario, Filtros f) {
        var condiciones = new StringBuilder(RANGO);
        var args = parametros(usuario, f.rango());
        agregar(condiciones, args, "C.CODPROD", f.codProd());
        agregar(condiciones, args, "C.CODPLAN", f.codPlan());
        agregar(condiciones, args, "C.PUNTOSERVICIO", f.puntoServicio());
        if (f.texto() != null) {
            condiciones.append(" AND (INSTR(UPPER(C.NOMBRE_CLIENTE), ?) > 0");
            String texto = f.texto().toUpperCase(Locale.ROOT);
            args.add(texto);
            String clave = texto.replaceAll("[^A-Z0-9]", "");
            if (!clave.isEmpty()) {
                condiciones.append(" OR INSTR(TO_CHAR(C.IDEPOL), ?) > 0 OR INSTR(UPPER(REGEXP_REPLACE(C.DOCUMENTO, '[^0-9A-Za-z]', '')), ?) > 0");
                args.add(clave);
                args.add(clave);
            }
            condiciones.append(")");
        }
        String orden = switch (f.orden()) {
            case FECHAINGRESO -> "C.FECHAINGRESO";
            case IDEPOL -> "C.IDEPOL";
            case CLIENTE -> "UPPER(C.NOMBRE_CLIENTE)";
            case PRIMATOTAL -> "NVL(PP2.MTOPRIMATOTAL, 0)";
            case PLAN -> "C.CODPLAN";
        };
        var paginados = new ArrayList<>(args);
        paginados.add((f.pagina() - 1L) * f.tamano());
        paginados.add(f.tamano());
        var filas = jdbc.query("SELECT " + COLUMNAS + ", COUNT(*) OVER () TOTAL " + DESDE + " WHERE " + condiciones
            + " ORDER BY " + orden + (f.descendente() ? " DESC" : " ASC")
            + ", C.IDEPOL DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
            (r, n) -> new Fila(cotizacion(r), r.getLong("TOTAL")), paginados.toArray());
        long total = filas.isEmpty() && f.pagina() > 1
            ? jdbc.queryForObject("SELECT COUNT(*) " + DESDE + " WHERE " + condiciones, Long.class, args.toArray())
            : filas.isEmpty() ? 0 : filas.get(0).total();
        return new Pagina(filas.stream().map(Fila::cotizacion).toList(), total, f.pagina(), f.tamano());
    }

    @Override
    public Optional<Cotizacion> obtener(String usuario, long idepol) {
        return jdbc.query("SELECT " + COLUMNAS + DESDE + " WHERE C.CODUSUARIO = ? AND C.IDEPOL = ?",
            (r, n) -> cotizacion(r), usuario, idepol).stream().findFirst();
    }

    @Override
    public Opciones opciones(String usuario, Rango rango) {
        var filas = jdbc.query("""
        SELECT DISTINCT C.CODPROD, C.CODPLAN,
        FICOHSA.PR_INT_CATALOGO.GET_DESCPLAN(C.CODPROD, C.CODPLAN, C.REVPLAN) PLAN,
        C.PUNTOSERVICIO,
        (SELECT VE.NOM_OFICIAL FROM V_ESTR_COMERCIAL VE WHERE VE.CODPUNTOSERVICIO = C.PUNTOSERVICIO) DESC_PUNTOSERVICIO
        FROM WSSO.COTIZACIONES C
        JOIN POLIZA PP ON PP.IDEPOL = C.IDEPOL
        WHERE C.CODUSUARIO = ? AND C.FECHAINGRESO >= ? AND C.FECHAINGRESO < ?
            """, (r, n) -> new Opcion(new Plan(t(r, "CODPROD"), t(r, "CODPLAN"), t(r, "PLAN")),
                new Punto(t(r, "PUNTOSERVICIO"), t(r, "DESC_PUNTOSERVICIO"))), parametros(usuario, rango).toArray());
        return new Opciones(filas.stream().map(Opcion::plan).distinct().sorted(Comparator.comparing(Plan::plan)).toList(),
            filas.stream().map(Opcion::punto).filter(p -> !p.codigo().isEmpty()).distinct()
                .sorted(Comparator.comparing(Punto::descripcion)).toList());
    }

    private static ArrayList<Object> parametros(String usuario, Rango rango) {
        return new ArrayList<>(List.of(usuario, Date.valueOf(rango.desde()), Date.valueOf(rango.hasta().plusDays(1))));
    }

    private static void agregar(StringBuilder condiciones, List<Object> args, String columna, String valor) {
        if (valor == null) return;
        condiciones.append(" AND ").append(columna).append(" = ?");
        args.add(valor);
    }

    private static Cotizacion cotizacion(ResultSet r) throws SQLException {
        return new Cotizacion(r.getLong("IDEPOL"), fecha(r, "FECHAINGRESO"),
            t(r, "CODPROD"), t(r, "CODPLAN"), t(r, "REVPLAN"), t(r, "PLAN"), t(r, "NOMBRE_CLI"), t(r, "DOCUMENTO"),
            t(r, "MONEDA"), t(r, "CODMONEDA"), r.getBigDecimal("PRIMA_NETA"), r.getBigDecimal("GASTOS_EMISION"),
            r.getBigDecimal("RECARGOS"), r.getBigDecimal("IMPUESTO"), r.getBigDecimal("PRIMATOTAL"),
            t(r, "ETAPA"), r.getLong("GESTION"), t(r, "AGENTE"), t(r, "CODINTER"), t(r, "SUCURSAL"),
            t(r, "PUNTOSERVICIO"), t(r, "DESC_PUNTOSERVICIO"), contacto(r, "TELEFONO"), contacto(r, "CELULAR"),
            t(r, "EMAIL"), t(r, "DIRECCION"), t(r, "USUARIO"), t(r, "USUARIO_MOD"), fecha(r, "FEC_MOD"), t(r, "AREA"),
            t(r, "FORMA_PAGO"), r.getBigDecimal("PRIMERA_CUOTA"), r.getInt("CUOTAS_RESTANTES"), r.getBigDecimal("MONTO_CUOTA"));
    }

    private static String t(ResultSet r, String columna) throws SQLException {
        return java.util.Objects.toString(r.getString(columna), "").trim();
    }

    private static String contacto(ResultSet r, String columna) throws SQLException {
        String valor = t(r, columna);
        return "0".equals(valor) ? "" : valor;
    }

    private static LocalDateTime fecha(ResultSet r, String columna) throws SQLException {
        var valor = r.getTimestamp(columna);
        return valor == null ? null : valor.toLocalDateTime();
    }
}
