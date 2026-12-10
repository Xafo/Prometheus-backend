package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import hn.ficohsa.artemisa.cotizador.aplicacion.DatosParticulares;
import java.sql.ResultSet;
import java.sql.Types;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.CallableStatementCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class DatosParticularesOracle implements DatosParticulares.Repositorio, DatosParticulares.Emision {
    private static final Pattern SELECT = Pattern.compile("(?is)^(SELECT|WITH)\\b");
    private static final Pattern BLOQUEADO = Pattern.compile(
        "(?i)[;@?]|--|/\\*|\\b(INSERT|UPDATE|DELETE|MERGE|DROP|ALTER|CREATE|TRUNCATE|GRANT|EXECUTE|BEGIN|DECLARE|CALL|INTO|NEXTVAL|CURRVAL)\\b");
    private static final Pattern MARCADOR = Pattern.compile("(?i)'(:(?:CAMPO[0-9]{1,3}|NIDEPOL|NNUMCERT))'|(:(?:CAMPO[0-9]{1,3}|NIDEPOL|NNUMCERT))\\b");

    private record Definicion(DatosParticulares.Campo campo, String sql) {}

    private final ProcedimientosOracle oracle;
    private final JdbcTemplate jdbc;
    private final String consultar;
    private final String persistir;

    @Override
    public DatosParticulares paraEmision(boolean colectiva) {
        return new DatosParticulares(new DatosParticularesOracle(oracle, jdbc, "DATOS_PARTICULARES",
            colectiva ? "GEN_DATOS_PARTICULARES_OMER" : "GEN_DATOS_PARTICULARES"));
    }


    @org.springframework.beans.factory.annotation.Autowired
    DatosParticularesOracle(ProcedimientosOracle oracle, JdbcTemplate jdbc) {
        this(oracle, jdbc, "DATOS_PARTICULARES_COT", "GEN_DATOS_PARTICULARES");
    }

    private DatosParticularesOracle(ProcedimientosOracle oracle, JdbcTemplate jdbc, String consultar, String persistir) {
        this.consultar = "FICOHSA.PR_INT_EMISOR." + consultar;
        this.persistir = "FICOHSA.PR_INT_EMISOR." + persistir;
        this.oracle = oracle;
        this.jdbc = jdbc;
    }

    @Override
    public List<DatosParticulares.Campo> campos(long id, Integer cert) {
        return definiciones(id, cert).stream().map(Definicion::campo).toList();
    }

    private List<Definicion> definiciones(long id, Integer cert) {
        return oracle.cursor(consultar, (r, n) -> {
            String campo = normalizar(r.getString(1));
            boolean lista = "S".equals(r.getString(9));
            String tipo = lista ? "lista" : switch (normalizar(r.getString(2))) {
                case "N" -> "numero";
                case "D" -> "fecha";
                default -> "texto";
            };
            var dependientes = Arrays.stream(Objects.toString(r.getString(12), "").split("\\|"))
                .map(DatosParticularesOracle::normalizar).filter(DatosParticulares::campoValido).toList();
            return new Definicion(new DatosParticulares.Campo(campo, Objects.toString(r.getString(5), campo), tipo,
                entero(r.getString(3), 1), entero(r.getString(4), 0), dependientes, r.getString(16)), lista ? r.getString(10) : null);
        }, id, cert == null ? new ProcedimientosOracle.Nulo(Types.NUMERIC) : cert).stream().filter(d -> DatosParticulares.campoValido(d.campo().id())).toList();
    }

    @Override
    public Map<String, List<Opcion>> listas(long id, int cert, List<String> campos, Map<String, String> valores) {
        if (campos.isEmpty()) return Map.of();
        var resultado = new LinkedHashMap<String, List<Opcion>>();
        var definiciones = definiciones(id, null);
        for (String campo : campos) {
            var d = definiciones.stream().filter(def -> def.campo().id().equals(campo) && "lista".equals(def.campo().tipo()))
                .findFirst().orElseThrow(() -> new hn.ficohsa.artemisa.cotizador.aplicacion.CrearCotizacion.Rechazo(404, "No encontramos la lista."));
            resultado.put(campo, opciones(d.sql(), id, cert, valores));
        }
        return resultado;
    }

    private List<Opcion> opciones(String sql, long id, int cert, Map<String, String> valores) {
        if (sql == null || sql.isBlank()) return List.of();
        String origen = sql.trim().replaceFirst(";\\s*$", "");
        if (!SELECT.matcher(origen).find() || BLOQUEADO.matcher(origen).find()) return List.of();
        var parametros = new ArrayList<>();
        var matcher = MARCADOR.matcher(origen);
        var consulta = new StringBuilder();
        while (matcher.find()) {
            String marca = normalizar((matcher.group(1) == null ? matcher.group(2) : matcher.group(1)).substring(1));
            parametros.add(switch (marca) {
                case "NIDEPOL" -> id;
                case "NNUMCERT" -> cert;
                default -> valores.get(marca);
            });
            matcher.appendReplacement(consulta, "?");
        }
        matcher.appendTail(consulta);
        return jdbc.query(consulta.toString(), (r, n) -> {
            String codigo = Objects.toString(r.getString(1), "").trim();
            String etiqueta = r.getMetaData().getColumnCount() > 1 ? r.getString(2) : null;
            return new Opcion(codigo, Objects.toString(etiqueta, codigo).trim());
        }, parametros.toArray());
    }

    @Override
    public boolean guardar(long id, int cert, String valores) {
        return Boolean.TRUE.equals(jdbc.execute("{call " + persistir + "(?,?,?,?,?,?,?,?,?,?)}",
            (CallableStatementCallback<Boolean>) cmd -> {
                cmd.setString(1, Long.toString(id));
                cmd.setString(2, Integer.toString(cert));
                cmd.setNull(3, Types.NUMERIC);
                cmd.setNull(4, Types.VARCHAR);
                cmd.setNull(5, Types.DATE);
                cmd.setNull(6, Types.DATE);
                cmd.setString(7, valores);
                cmd.registerOutParameter(8, Types.REF_CURSOR);
                cmd.registerOutParameter(9, Types.VARCHAR);
                cmd.registerOutParameter(10, Types.VARCHAR);
                cmd.execute();
                String codigo = cmd.getString(9);
                try (var cursor = (ResultSet) cmd.getObject(8)) {
                    return (codigo == null || codigo.isBlank()) && cursor != null && cursor.next();
                }
            }));
    }

    private static int entero(String texto, int valorPorDefecto) {
        try { return Integer.parseInt(Objects.toString(texto, "").trim()); }
        catch (NumberFormatException e) { return valorPorDefecto; }
    }

    private static String normalizar(String valor) {
        return Objects.toString(valor, "").trim().toUpperCase(Locale.ROOT);
    }
}
