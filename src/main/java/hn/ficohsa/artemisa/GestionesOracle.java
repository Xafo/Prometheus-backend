package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.gestiones.aplicacion.ConsultarGestiones;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class GestionesOracle implements ConsultarGestiones {
    private static final String ESTADO = """
        SELECT H.COD_GESTION, NVL(S.COD_SOLICITUD, 0) COD_SOLICITUD, NVL(H.COD_PROCESO, 0) COD_PROCESO,
          NVL(P.TXT_TITULO, ' ') PROCESO, NVL(TG.TXT_DESC, ' ') TIPO_GESTION, NVL(H.TXT_DESC, ' ') DESCRIPCION,
          NVL(H.COD_ETAPA, 0) COD_ETAPA, NVL(E.TXT_TITULO, ' ') ETAPA, NVL(E.TXT_DESC, ' ') ETAPA_DESC,
          NVL(EE.TXT_DESC, ' ') ESTADO_ETAPA, NVL(EG.TXT_DESC, 'ABIERTA') ESTADO, NVL(H.PJE_AVANCE, 0) AVANCE,
          H.FEC_REG, H.FEC_ASIGNACION, H.FEC_FIN
        FROM WSSO.BPM_GESTION_HEADER H
        LEFT JOIN WSSO.SOLICITUD S ON S.COD_GESTION = H.COD_GESTION
        LEFT JOIN WSSO.BPM_PROCESO P ON P.COD_PROCESO = H.COD_PROCESO
        LEFT JOIN WSSO.BPM_TIPO_GESTION TG ON TG.COD_PROCESO = H.COD_PROCESO AND TG.COD_TIPO_GESTION = H.COD_TIPO_GESTION
        LEFT JOIN WSSO.BPM_ESTADO_GESTION EG ON EG.COD_ESTADO = H.COD_ESTADO_GESTION
        LEFT JOIN WSSO.BPM_ETAPA E ON E.COD_ETAPA = H.COD_ETAPA
        LEFT JOIN WSSO.BPM_ESTADO_ETAPA EE ON EE.COD_ETAPA = H.COD_ETAPA AND EE.COD_ESTADO = H.COD_ESTADO_ETAPA
        """;
    private static final String ORDEN = " ORDER BY H.FEC_REG DESC NULLS LAST, H.COD_GESTION DESC";

    private final JdbcTemplate jdbc;

    GestionesOracle(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public List<Gestion> buscar(long id) {
        var filas = jdbc.query(ESTADO + " WHERE H.COD_GESTION = ? OR S.COD_SOLICITUD = ?" + ORDEN
            + " FETCH FIRST 20 ROWS ONLY", (r, n) -> estado(r), id, id);
        var unicas = new LinkedHashMap<Long, Gestion>();
        for (var fila : filas) unicas.putIfAbsent(fila.gestion(), fila);
        return List.copyOf(unicas.values());
    }

    @Override
    public Optional<Detalle> detalle(long gestion) {
        var filas = jdbc.query(ESTADO + " WHERE H.COD_GESTION = ?" + ORDEN + " FETCH FIRST 1 ROWS ONLY",
            (r, n) -> estado(r), gestion);
        if (filas.isEmpty()) return java.util.Optional.empty();
        var historial = jdbc.query("""
            SELECT D.COD_CORRELATIVO, NVL(D.COD_ETAPA, 0) COD_ETAPA, NVL(E.TXT_TITULO, ' ') ETAPA,
              NVL(E.TXT_DESC, ' ') ETAPA_DESC, NVL(EE.TXT_DESC, ' ') ESTADO_ETAPA,
              NVL(D.FEC_ASIGNACION, D.FEC_REG) FEC_ASIGNACION, D.FEC_FIN
            FROM WSSO.BPM_GESTION_DETALLE D
            LEFT JOIN WSSO.BPM_ETAPA E ON E.COD_ETAPA = D.COD_ETAPA
            LEFT JOIN WSSO.BPM_ESTADO_ETAPA EE ON EE.COD_ETAPA = D.COD_ETAPA AND EE.COD_ESTADO = D.COD_ESTADO_ETAPA
            WHERE D.COD_GESTION = ?
            ORDER BY D.COD_CORRELATIVO
            """, (r, n) -> new Movimiento(r.getLong("COD_CORRELATIVO"), r.getInt("COD_ETAPA"), r.getString("ETAPA").trim(),
                r.getString("ETAPA_DESC").trim(), r.getString("ESTADO_ETAPA").trim(),
                fecha(r, "FEC_ASIGNACION"), fecha(r, "FEC_FIN")), gestion);
        return java.util.Optional.of(new Detalle(filas.get(0), historial));
    }

    private static Gestion estado(ResultSet r) throws SQLException {
        return new Gestion(r.getLong("COD_GESTION"), r.getLong("COD_SOLICITUD"), r.getInt("COD_PROCESO"),
            r.getString("PROCESO").trim(), r.getString("TIPO_GESTION").trim(), r.getString("DESCRIPCION").trim(),
            r.getInt("COD_ETAPA"), r.getString("ETAPA").trim(), r.getString("ETAPA_DESC").trim(),
            r.getString("ESTADO_ETAPA").trim(), r.getString("ESTADO").trim(), r.getBigDecimal("AVANCE"),
            fecha(r, "FEC_REG"), fecha(r, "FEC_ASIGNACION"), fecha(r, "FEC_FIN"));
    }

    private static LocalDateTime fecha(ResultSet r, String columna) throws SQLException {
        Timestamp valor = r.getTimestamp(columna);
        return valor == null ? null : valor.toLocalDateTime();
    }
}
