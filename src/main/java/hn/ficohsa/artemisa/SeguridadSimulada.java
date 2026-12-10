package hn.ficohsa.artemisa;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("simulado")
final class SeguridadSimulada implements SeguridadPortal {
    private final ConcurrentHashMap<String, String> cuentas = new ConcurrentHashMap<>();
    private final AtomicLong siguiente = new AtomicLong(1);
    private final List<Opcion> opciones = List.of(
        new Opcion(10, "Cotizaciones", 0, "", ""),
        new Opcion(11, "Cotizador", 10, "CotizadorDinamico/CotizadorDinamico.aspx", ""),
        new Opcion(12, "Bandeja de cotizaciones", 10, "CotizadorDinamico/Bandeja.aspx", ""),
        new Opcion(20, "Emisión", 0, "", ""),
        new Opcion(138, "Emisor", 20, "EmisoAutos/BuscarCliente.aspx", ""));

    SeguridadSimulada(@Value("${ARTEMISA_CIFRADO_LLAVE}") int llave, @Value("${ARTEMISA_CIFRADO_PREFIJO}") String prefijo) {
        String claveDemo = new CifradoLegado(llave, prefijo).clave("Demo1234");
        cuentas.put("inter.demo", claveDemo);
        cuentas.put("omer.demo", claveDemo);
    }

    @Override
    public Usuario validar(String usuario, String clave) {
        return clave.equals(cuentas.get(usuario)) ? new Usuario(usuario, false, 20) : null;
    }

    @Override
    public List<Perfil> perfiles(String usuario) { return List.of(new Perfil("3", "INTERMEDIARIO")); }

    @Override
    public List<Intermediario> intermediarios(String usuario) {
        if ("omer.demo".equals(usuario)) return List.of(new Intermediario("000268", "OMERHSA"));
        return List.of(new Intermediario("000101", "Intermediario de prueba"), new Intermediario("000102", "Segundo intermediario"));
    }

    @Override
    public long iniciar(String usuario, int minutos, int base, int modulo, int programa, String ip) { return siguiente.incrementAndGet(); }
    @Override
    public boolean cambiarClave(String usuario, String actual, String nueva) { return cuentas.replace(usuario, actual, nueva); }
    @Override
    public boolean actualizar(long id) { return id > 1 && id <= siguiente.get(); }
    @Override
    public List<Opcion> menu(String usuario, String modulo) { return opciones; }
    @Override
    public String nombre(String usuario) { return usuario; }
    @Override
    public boolean deshabilitar(String usuario) { return cuentas.remove(usuario) != null; }
    @Override
    public String ultimaConexion(String usuario) { return null; }
    @Override
    public boolean permiso(String usuario, String url) { return cuentas.containsKey(usuario) && opciones.stream().anyMatch(o -> url.equals(o.url())); }
}
