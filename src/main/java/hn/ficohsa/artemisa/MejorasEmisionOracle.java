package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.emisor.aplicacion.MejorasEmision.*;

import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza.Contexto;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class MejorasEmisionOracle implements Repositorio {
    private static final String E = "FICOHSA.PR_INT_EMISOR.";
    private final ProcedimientosOracle oracle;
    private final JdbcTemplate jdbc;

    MejorasEmisionOracle(ProcedimientosOracle oracle, JdbcTemplate jdbc) {
        this.oracle = oracle;
        this.jdbc = jdbc;
    }

    @Override
    public List<Pendiente> listar(String usuario) {
        return oracle.cursor(E + "SP_CONSULTA_MEJORAS", (r, n) -> new Pendiente(r.getLong("COD_GESTION"),
            texto(r, "FEC_REG"), texto(r, "NOMBRE_CLIENTE"), r.getInt("COD_ETAPA")), usuario);
    }

    @Override
    public Referencia poliza(long gestion, Contexto contexto) {
        if (listar(contexto.usuario()).stream().noneMatch(m -> m.gestion() == gestion)) return null;
        var ref = referencia(gestion);
        if (ref == null) return null;
        var filas = jdbc.query("""
            SELECT DISTINCT P.CODCLI, P.CODPROD, P.CODMONEDA, CR.CODPLAN, CR.REVPLAN
              FROM FICOHSA.POLIZA P
              JOIN FICOHSA.PART_INTER_POL PP ON PP.IDEPOL = P.IDEPOL
              JOIN FICOHSA.CERT_RAMO CR ON CR.IDEPOL = P.IDEPOL
             WHERE P.IDEPOL = ? AND PP.CODINTER = ?
               AND PP.INDLIDER = 'S' AND PP.FECANU IS NULL AND CR.NUMCERT = 1
               AND CR.CODRAMOCERT = '0002' AND P.STSPOL IN ('VAL', 'INC')
            """, (r, n) -> new Referencia(ref.idepol(), ref.numero(), texto(r, "CODCLI"), texto(r, "CODPROD"),
                texto(r, "CODPLAN"), texto(r, "REVPLAN"), texto(r, "CODMONEDA")), ref.idepol(), contexto.intermediario());
        return filas.size() == 1 ? filas.get(0) : null;
    }

    @Override
    public Long vinculada(long idepol, String usuario) {
        for (var mejora : listar(usuario)) {
            var ref = referencia(mejora.gestion());
            if (ref != null && ref.idepol() == idepol) return mejora.gestion();
        }
        return null;
    }

    @Override
    public Long crear(long idepol, String usuario, String observacion) {
        var pendientes = jdbc.queryForList("SELECT 1 FROM FICOHSA.POLIZA WHERE IDEPOL = ? AND STSPOL IN ('VAL', 'INC')",
            Integer.class, idepol);
        if (pendientes.size() != 1) return null;
        return numero(oracle.texto(E + "SP_CREA_SOL_POL_NUEVA", 13, idepol, observacion, usuario, "0002", 1, 1, 3, 16));
    }

    @Override
    public boolean cerrar(long gestion, String usuario) {
        record Etapa(String usuario, int etapa) {}
        var fila = oracle.cursor(E + "SP_DATOS_GENERAL_GESTION",
            (r, n) -> new Etapa(texto(r, "COD_USUARIO_EXT"), r.getInt("COD_ETAPA")), gestion).stream()
            .filter(f -> f.usuario().equalsIgnoreCase(usuario) && f.etapa() > 0).findFirst();
        if (fila.isEmpty()) return false;
        int etapa = fila.get().etapa();
        var estado = numero(oracle.texto(E + "SP_TRAE_ETAPA_FIN", etapa));
        if (estado == null) return false;
        oracle.llamar("WSSO.PKG_BPM.SP_BPM_GESTION_DETALLE_ASIG", etapa, gestion, estado, 1,
            "FINALIZA GESTION POR EMISION DE POLIZA", usuario, "-1");
        return true;
    }

    private record Ref(long idepol, String numero) {}

    private Ref referencia(long gestion) {
        var partes = Objects.toString(oracle.texto(E + "SP_TRAE_IDEPOL_GESTION", gestion), "").split("\\|", 2);
        if (partes.length != 2) return null;
        var idepol = numero(partes[0]);
        return idepol == null ? null : new Ref(idepol, partes[1]);
    }

    private static Long numero(String salida) {
        try {
            long n = Long.parseLong(Objects.toString(salida, "").trim());
            return n > 0 ? n : null;
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private static String texto(ResultSet r, String c) throws SQLException { return Objects.toString(r.getString(c), "").trim(); }
}
