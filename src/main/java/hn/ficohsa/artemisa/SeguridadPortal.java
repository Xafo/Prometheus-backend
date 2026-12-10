package hn.ficohsa.artemisa;

import java.util.List;

interface SeguridadPortal {
    record Usuario(String codigo, boolean cambiarClave, int minutos) {}
    record Perfil(String modulo, String descripcion) {}
    record Intermediario(String codigo, String nombre) {}
    record Opcion(int id, String descripcion, int padre, String url, String icono) {}

    Usuario validar(String usuario, String clave);
    List<Perfil> perfiles(String usuario);
    List<Intermediario> intermediarios(String usuario);
    long iniciar(String usuario, int minutos, int base, int modulo, int programa, String ip);
    boolean cambiarClave(String usuario, String actual, String nueva);
    boolean actualizar(long id);
    List<Opcion> menu(String usuario, String modulo);
    String nombre(String usuario);
    boolean deshabilitar(String usuario);
    String ultimaConexion(String usuario);
    boolean permiso(String usuario, String url);
}
