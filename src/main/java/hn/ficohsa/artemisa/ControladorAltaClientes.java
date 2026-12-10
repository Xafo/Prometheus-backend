package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.emisor.aplicacion.CompletarCliente.*;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import hn.ficohsa.artemisa.emisor.aplicacion.BuscarClienteEmision;
import hn.ficohsa.artemisa.emisor.aplicacion.CompletarCliente;
import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza;
import hn.ficohsa.artemisa.emisor.aplicacion.ClientesEmision;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/intermediario/emisor")
final class ControladorAltaClientes {
    record ClienteCreado(BuscarClienteEmision.Cliente cliente, String ficha, String aviso) {}
    record RepresentanteSolicitud(String tipo, String documento) {}
    private final ControladorPlanes acceso;
    private final ControladorClientesEmisor fichas;
    private final CompletarCliente servicio;
    private final ClientesEmision buscar;
    private final LimiteSolicitudes limite;
    private final Object[] candados = IntStream.range(0, 256).mapToObj(i -> new Object()).toArray();
    private final Object candadoAlta = new Object();

    ControladorAltaClientes(ControladorPlanes acceso, ControladorClientesEmisor fichas, CompletarCliente servicio,
                           ClientesEmision buscar, LimiteSolicitudes limite) {
        this.acceso = acceso;
        this.fichas = fichas;
        this.servicio = servicio;
        this.buscar = buscar;
        this.limite = limite;
    }

    @GetMapping("/catalogos/cliente")
    Catalogo catalogo(HttpServletRequest peticion) {
        acceso.exigirAcceso(peticion);
        return servicio.repo().catalogo();
    }

    @GetMapping("/catalogos/cliente-juridico")
    CatalogoJuridico catalogoJuridico(HttpServletRequest peticion) {
        acceso.exigirAcceso(peticion);
        return servicio.repo().catalogoJuridico();
    }

    @GetMapping("/catalogos/geografia")
    List<Opcion> geografia(@RequestParam(required = false) String pais, @RequestParam(required = false) String departamento,
                           @RequestParam(required = false) String ciudad, @RequestParam(required = false) String municipio,
                           HttpServletRequest peticion) {
        acceso.exigirAcceso(peticion);
        return servicio.geografia(pais, departamento, ciudad, municipio);
    }

    @PostMapping("/clientes")
    @ResponseStatus(HttpStatus.CREATED)
    ClienteCreado crear(@RequestBody Persona p, HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        fichas.exigirDisponible(sesion);
        limitar(sesion);
        synchronized (candadoAlta) {
            return creado(servicio.crearPersona(p, sesion.usuario(), fichas.esColectiva(sesion)), sesion, peticion);
        }
    }

    @PostMapping("/clientes/juridicos")
    @ResponseStatus(HttpStatus.CREATED)
    ClienteCreado crearJuridico(@RequestBody Empresa e, HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        fichas.exigirDisponible(sesion);
        limitar(sesion);
        synchronized (candadoAlta) {
            return creado(servicio.crearJuridico(e), sesion, peticion);
        }
    }

    @GetMapping("/clientes/contacto")
    Contacto contacto(HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        return servicio.repo().contacto(ficha(sesion, peticion).codigo());
    }

    @PostMapping("/clientes/direcciones")
    Contacto direccion(@RequestBody Direccion d, HttpServletRequest p) {
        return modificar(p, false, f -> servicio.direccion(f.codigo(), d));
    }

    @PostMapping("/clientes/telefonos")
    Contacto telefono(@RequestBody Telefono t, HttpServletRequest p) {
        return modificar(p, false, f -> servicio.telefono(f.codigo(), t));
    }

    @PostMapping("/clientes/correos")
    Contacto correo(@RequestBody Correo c, HttpServletRequest p) {
        return modificar(p, false, f -> servicio.correo(f.codigo(), c));
    }

    @PutMapping("/clientes/cumplimiento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void otros(@RequestBody Otros c, HttpServletRequest p) {
        modificar(p, false, f -> {
            servicio.otros(f.codigo(), c);
            return null;
        });
    }

    @PostMapping("/clientes/activar")
    ResponseEntity<?> activar(HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        return modificar(sesion, peticion, false, f -> {
            var motivos = servicio.activar(f.codigo(), f.juridico());
            if (!motivos.isEmpty()) {
                var error = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
                error.setTitle("El cliente todavía no se puede activar.");
                error.setProperty("codigo", "NO_ACTIVADO");
                error.setProperty("motivos", motivos);
                return ResponseEntity.unprocessableEntity().body(error);
            }
            var ficha = fichas.registrarFicha(new EmitirPoliza.Titular(f.codigo(), true, f.juridico()), sesion, peticion);
            return ResponseEntity.ok(Map.of("ficha", ficha));
        });
    }

    @GetMapping("/clientes/juridico")
    Juridico juridico(HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        var f = ficha(sesion, peticion);
        exigirJuridico(f);
        return servicio.repo().juridico(f.codigo());
    }

    @PostMapping("/clientes/representantes")
    Juridico representante(@RequestBody RepresentanteSolicitud r, HttpServletRequest p) {
        var sesion = acceso.exigirAcceso(p);
        limitar(sesion);
        return modificar(sesion, p, true, f -> servicio.representante(f.codigo(), r.tipo(), r.documento()));
    }

    @PostMapping("/clientes/propiedad")
    Juridico propiedad(@RequestBody MiembroSolicitud m, HttpServletRequest p) {
        var sesion = acceso.exigirAcceso(p);
        limitar(sesion);
        return modificar(sesion, p, true, f -> servicio.miembro(f.codigo(), m, true));
    }

    @PostMapping("/clientes/control")
    Juridico control(@RequestBody MiembroSolicitud m, HttpServletRequest p) {
        var sesion = acceso.exigirAcceso(p);
        limitar(sesion);
        return modificar(sesion, p, true, f -> servicio.miembro(f.codigo(), m, false));
    }

    @PostMapping("/clientes/referencias")
    Juridico referencia(@RequestBody Referencia r, HttpServletRequest p) {
        return modificar(p, true, f -> servicio.referencia(f.codigo(), r));
    }

    @PostMapping("/clientes/proveedores")
    Juridico proveedor(@RequestBody Proveedor proveedor, HttpServletRequest p) {
        return modificar(p, true, f -> servicio.proveedor(f.codigo(), proveedor));
    }

    @PostMapping("/clientes/paises-opera")
    Juridico pais(@RequestBody PaisOpera pais, HttpServletRequest p) {
        return modificar(p, true, f -> servicio.pais(f.codigo(), pais));
    }

    @ExceptionHandler(EmitirPoliza.Rechazo.class)
    ProblemDetail rechazo(EmitirPoliza.Rechazo r) { return ControladorPolizasEmisor.problema(r); }

    private ClienteCreado creado(Alta alta, ControladorSesion.Sesion sesion, HttpServletRequest p) {
        var cliente = alta.cliente();
        var token = fichas.registrarFicha(new EmitirPoliza.Titular(cliente.codigo(), false, "juridico".equals(cliente.tipo())), sesion, p);
        return new ClienteCreado(cliente, token, alta.aviso());
    }

    private <T> T modificar(HttpServletRequest p, boolean juridico, Function<EmitirPoliza.Titular, T> cambio) {
        return modificar(acceso.exigirAcceso(p), p, juridico, cambio);
    }

    private <T> T modificar(ControladorSesion.Sesion sesion, HttpServletRequest p, boolean juridico,
                            Function<EmitirPoliza.Titular, T> cambio) {
        fichas.exigirDisponible(sesion);
        var f = ficha(sesion, p);
        if (juridico) exigirJuridico(f);
        synchronized (candados[Math.floorMod(f.codigo().hashCode(), candados.length)]) {
            if (f.activo() || !"VAL".equals(buscar.estado(f.codigo()).orElse("")))
                throw new EmitirPoliza.Rechazo(409, "CLIENTE_ACTIVO", null, "Solo se pueden completar clientes pendientes de activar.");
            return cambio.apply(f);
        }
    }

    private EmitirPoliza.Titular ficha(ControladorSesion.Sesion sesion, HttpServletRequest p) {
        return fichas.ficha(p.getHeader("X-Cliente-Emision"), sesion, p);
    }

    private void limitar(ControladorSesion.Sesion s) { limite.exigir("buscar-cliente:" + s.usuario(), 20); }

    private static void exigirJuridico(EmitirPoliza.Titular f) {
        if (!f.juridico()) throw new EmitirPoliza.Rechazo(409, "NO_JURIDICO", null, "El cliente no es una persona jurídica.");
    }
}
