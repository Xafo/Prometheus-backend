package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record CrearCotizacion(CatalogosCotizador catalogos, ConsultarPlanesCotizador planes,
                              BuscarClienteCotizador clientes, Escritura escritura) {
    public record Solicitud(String plan, String moneda, String sucursal, String puntoServicio, String identidad,
                           String nombre, String telefono, String celular, String email, String direccion) {}
    public record Registro(ClavePlan plan, String intermediario, String cliente, BigDecimal punto,
                           String usuario, Solicitud datos) {}
    public interface Escritura { long guardar(Registro registro); }

    public static final class Rechazo extends RuntimeException {
        private final int estado;
        private final String codigo;
        private final Map<String, List<String>> campos;

        public Rechazo(int estado, String mensaje) { this(estado, null, mensaje, Map.of()); }
        public Rechazo(int estado, String codigo, String mensaje) { this(estado, codigo, mensaje, Map.of()); }
        public Rechazo(Map<String, List<String>> campos) { this(400, null, "Revisa las condiciones de la cotización.", campos); }
        private Rechazo(int estado, String codigo, String mensaje, Map<String, List<String>> campos) {
            super(mensaje);
            this.estado = estado;
            this.codigo = codigo;
            this.campos = Map.copyOf(campos);
        }
        public String codigo() { return codigo; }
        public int estado() { return estado; }
        public Map<String, List<String>> campos() { return campos; }
    }

    public long ejecutar(Solicitud solicitud, String usuario, String intermediario) {
        var errores = new LinkedHashMap<String, List<String>>();
        var plan = ClavePlan.leer(solicitud.plan()).orElse(null);
        if (plan == null) errores.put("plan", List.of("Elige un plan."));
        var datos = new Solicitud(valor(solicitud.plan()), valor(solicitud.moneda()), valor(solicitud.sucursal()),
            valor(solicitud.puntoServicio()), valor(solicitud.identidad()), valor(solicitud.nombre()),
            valor(solicitud.telefono()), valor(solicitud.celular()), valor(solicitud.email()), valor(solicitud.direccion()));
        if (datos.nombre().length() < 2 || datos.nombre().length() > 100) {
            errores.put("nombre", List.of("Escribe el nombre del cliente (2 a 100 caracteres)."));
        }
        if (!datos.telefono().matches("[0-9+() -]{0,20}")) errores.put("telefono", List.of("Teléfono no válido."));
        if (!datos.celular().matches("[0-9+() -]{0,20}")) errores.put("celular", List.of("Celular no válido."));
        if (!datos.email().isEmpty() && (datos.email().length() > 100 || !datos.email().matches("[^\\s@]+@[^\\s@]+"))) {
            errores.put("email", List.of("Correo no válido."));
        }
        if (datos.direccion().length() > 200) errores.put("direccion", List.of("Máximo 200 caracteres."));
        if (!datos.puntoServicio().matches("[0-9]{1,10}")) errores.put("puntoServicio", List.of("Elige un punto de servicio."));
        if (!errores.isEmpty()) throw new Rechazo(errores);

        String clave = plan.texto();
        boolean permitido = catalogos.areas().stream().anyMatch(a ->
            planes.ejecutar(a.codigo(), usuario).stream().anyMatch(p -> clave.equals(p.clave())));
        if (!permitido) throw new Rechazo(403, "No tienes permiso para cotizar este plan.");
        var vigencia = catalogos.vigente(plan);
        if (vigencia == null) throw new Rechazo(422, "No se encontró el plan.");
        if (!vigencia) throw new Rechazo(422, "La vigencia del plan está vencida.");

        if (!contiene(catalogos.monedas(plan.producto()), datos.moneda()) ||
            (plan.moneda() != null && !"T".equals(plan.moneda()) && !plan.moneda().equals(datos.moneda()))) {
            errores.put("moneda", List.of("Elige una moneda válida para este plan."));
        }
        if (!contiene(catalogos.sucursales(), datos.sucursal())) errores.put("sucursal", List.of("Elige una sucursal."));
        if (!contiene(catalogos.puntosServicio(intermediario), datos.puntoServicio())) {
            errores.put("puntoServicio", List.of("Elige un punto de servicio de tu intermediario."));
        }
        if (!errores.isEmpty()) throw new Rechazo(errores);

        String codigo = ClientesCotizador.CODIGO_GENERICO;
        if (!datos.identidad().isEmpty()) {
            ClientesCotizador.Cliente cliente;
            try { cliente = clientes.ejecutar(datos.identidad()).orElse(null); }
            catch (IllegalArgumentException e) { throw new Rechazo(Map.of("identidad", List.of(e.getMessage()))); }
            if (cliente != null) {
                if (cliente.bloqueado()) throw new Rechazo(422, "Este ID/RTN no se puede cotizar.");
                if (cliente.codCli() != null && !cliente.codCli().isBlank()) codigo = cliente.codCli();
            }
        }
        return escritura.guardar(new Registro(plan, intermediario, codigo, new BigDecimal(datos.puntoServicio()), usuario, datos));
    }

    private static boolean contiene(List<CatalogosCotizador.Opcion> opciones, String codigo) {
        return opciones.stream().anyMatch(opcion -> codigo.equals(opcion.codigo()));
    }

    private static String valor(String dato) { return dato == null ? "" : dato.trim(); }
}
