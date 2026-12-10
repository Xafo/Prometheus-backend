package hn.ficohsa.artemisa;

import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class SeguridadOracle implements SeguridadPortal {
    private final ProcedimientosOracle procedimientos;

    SeguridadOracle(ProcedimientosOracle procedimientos) { this.procedimientos = procedimientos; }

    private <T> List<T> cursor(String procedimiento, org.springframework.jdbc.core.RowMapper<T> mapa, Object... entradas) {
        return procedimientos.cursor("WSSO.PKG_SEGURIDAD_ONLINE." + procedimiento, mapa, entradas);
    }

    @Override
    public Usuario validar(String usuario, String clave) {
        var filas = cursor("sp_valida_usuario_online", (r, n) -> new Usuario(r.getString("COD_USUARIO"),
            r.getInt("SN_PREGUNTA_CAMBIA_CLAVE") == 1, r.getInt("NRO_MIN_EXPIRACION_CONEXION")), usuario, clave);
        return filas.size() == 1 ? filas.get(0) : null;
    }

    @Override
    public List<Perfil> perfiles(String usuario) {
        return cursor("sp_mostrar_perfiles", (r, n) -> new Perfil(r.getString("COD_MODULO"), r.getString("TXT_DESC")), usuario);
    }

    @Override
    public List<Intermediario> intermediarios(String usuario) {
        return cursor("sp_carga_usuario_asignado", (r, n) -> new Intermediario(r.getString("CODIGO"), r.getString("DESCRIPCION")), usuario)
            .stream().filter(i -> i.codigo() != null && !i.codigo().isBlank()).distinct().toList();
    }

    @Override
    public long iniciar(String usuario, int minutos, int base, int modulo, int programa, String ip) {
        return cursor("sp_inicia_sesion_online", (r, n) -> r.getLong("MENSAJE"),
            usuario, minutos, base, modulo, programa, ip).stream().findFirst().orElse(0L);
    }

    @Override
    public boolean cambiarClave(String usuario, String actual, String nueva) {
        return cursor("sp_cambiar_clave_online", (r, n) -> r.getInt("MENSAJE"), usuario, actual, nueva, usuario)
            .stream().findFirst().orElse(-1) == 0;
    }

    @Override
    public boolean actualizar(long id) {
        return cursor("sp_actualiza_sesion_online", (r, n) -> r.getInt("MENSAJE"), id).stream().findFirst().orElse(0) == 1;
    }

    @Override
    public List<Opcion> menu(String usuario, String modulo) {
        return cursor("sp_mostrar_menu_perfil", (r, n) -> new Opcion(r.getInt("COD_MENU"), r.getString("TXT_DESC"),
            r.getInt("PADRE"), r.getString("TXT_URL"), r.getString("ICONO_URL")), usuario, Integer.parseInt(modulo));
    }

    @Override
    public String nombre(String usuario) {
        return cursor("sp_obtener_nombre_usuario", (r, n) -> r.getString("NOMBRE_COMPLETO"), usuario)
            .stream().filter(java.util.Objects::nonNull).findFirst().orElse(usuario);
    }

    @Override
    public boolean deshabilitar(String usuario) {
        return cursor("sp_desabilita_usuario_online", (r, n) -> r.getInt("MENSAJE"), usuario)
            .stream().findFirst().orElse(-1) == 0;
    }

    @Override
    public String ultimaConexion(String usuario) {
        return cursor("sp_obtener_ultima_sesion", (r, n) -> java.util.Objects.toString(r.getString("DATOS"), ""), usuario)
            .stream().filter(s -> !s.isBlank()).findFirst().orElse(null);
    }

    @Override
    public boolean permiso(String usuario, String url) {
        return cursor("sp_valida_accesos", (r, n) -> r.getInt("RESULTADO"), usuario, url).stream().findFirst().orElse(0) == 1;
    }
}
