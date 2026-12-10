package hn.ficohsa.artemisa;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.http.HttpServletRequest;
import hn.ficohsa.artemisa.emisor.aplicacion.BuscarClienteEmision;
import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza;
import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ProblemDetail;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/intermediario/emisor")
final class ControladorClientesEmisor {
    record Busqueda(String tipo, String documento) {}
    record Encontrado(String estado, String mensaje, BuscarClienteEmision.Cliente cliente, String ficha) {}
    private record Ficha(EmitirPoliza.Titular titular, String sesionHttp, String usuario, String intermediario) {}

    private final ControladorPlanes acceso;
    private final EmitirPoliza emision;
    private final CatalogosCotizador catalogos;
    private final LimiteSolicitudes limite;
    private final BuscarClienteEmision buscarCliente;
    private final boolean emisorHabilitado;
    private final boolean colectivaHabilitada;
    private final String intermediarioColectivo;
    private final Cache<String, Ficha> fichas = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(8)).maximumSize(20_000).build();

    ControladorClientesEmisor(ControladorPlanes acceso, EmitirPoliza emision, CatalogosCotizador catalogos, LimiteSolicitudes limite,
                              BuscarClienteEmision buscarCliente,
                              @Value("${ARTEMISA_EMISOR_HABILITADO:true}") boolean emisorHabilitado,
                              @Value("${ARTEMISA_EMISOR_OMERHSA_HABILITADO:false}") boolean colectivaHabilitada,
                              @Value("${ARTEMISA_EMISOR_OMERHSA_CODIGO:000268}") String intermediarioColectivo) {
        this.acceso = acceso;
        this.emision = emision;
        this.catalogos = catalogos;
        this.limite = limite;
        this.buscarCliente = buscarCliente;
        this.emisorHabilitado = emisorHabilitado;
        this.colectivaHabilitada = colectivaHabilitada;
        this.intermediarioColectivo = intermediarioColectivo;
    }

    @GetMapping("/estado")
    Map<String, Object> estado(HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        boolean colectiva = esColectiva(sesion);
        boolean disponible = disponible(sesion);
        var respuesta = new java.util.LinkedHashMap<String, Object>();
        respuesta.put("disponible", disponible);
        respuesta.put("colectiva", colectiva);
        respuesta.put("mensaje", disponible ? null : mensaje(sesion));
        return respuesta;
    }

    boolean esColectiva(ControladorSesion.Sesion sesion) {
        return intermediarioColectivo.equals(sesion.intermediario().codigo());
    }

    void exigirDisponible(ControladorSesion.Sesion sesion) {
        if (!disponible(sesion)) throw new EmitirPoliza.Rechazo(409, "VARIANTE_NO_DISPONIBLE", null, mensaje(sesion));
    }

    private boolean disponible(ControladorSesion.Sesion sesion) {
        return emisorHabilitado && (!esColectiva(sesion) || colectivaHabilitada);
    }

    private String mensaje(ControladorSesion.Sesion sesion) {
        return esColectiva(sesion) ? "La emisión de OMERHSA todavía no está disponible en el portal nuevo. Use el Emisor del portal anterior."
            : "La emisión todavía no está habilitada en este ambiente.";
    }

    @PostMapping("/clientes/buscar")
    ResponseEntity<?> buscar(@RequestBody Busqueda solicitud, HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        limite.exigir("buscar-cliente:" + sesion.usuario(), 20);
        var resultado = buscarCliente.ejecutar(solicitud.tipo(), solicitud.documento());
        return switch (resultado.estado()) {
            case DOCUMENTO_INVALIDO -> ResponseEntity.badRequest().body(Map.of("errors",
                Map.of("documento", List.of("Escribe un documento válido para el tipo seleccionado."))));
            case PEP -> ResponseEntity.ok(new Encontrado("pep",
                "Cliente PEP: necesita el visto bueno del oficial de negocios antes de emitir.", null, null));
            case BLOQUEADO -> ResponseEntity.ok(new Encontrado("bloqueado",
                "Este cliente tiene una restricción de cumplimiento. Consulte con su oficial de negocios.", null, null));
            case NO_EXISTE -> ResponseEntity.ok(new Encontrado("no-existe",
                "No encontramos un cliente con ese documento.", null, null));
            case ENCONTRADO -> ResponseEntity.ok(emitirFicha(resultado.cliente(), sesion, peticion));
        };
    }

    Encontrado emitirFicha(BuscarClienteEmision.Cliente cliente, ControladorSesion.Sesion sesion,
                              HttpServletRequest peticion) {
        var token = registrarFicha(new EmitirPoliza.Titular(cliente.codigo(), "ACT".equals(cliente.estado()),
            "juridico".equals(cliente.tipo())), sesion, peticion);
        return new Encontrado("encontrado", "ACT".equals(cliente.estado()) ? "" : "El cliente está pendiente de activar.",
            cliente, token);
    }

    @GetMapping("/clientes/direcciones-cobro")
    List<EmitirPoliza.Direccion> direcciones(@RequestHeader(value = "X-Cliente-Emision", required = false) String token,
                                HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        var ficha = ficha(token, sesion, peticion);
        return emision.repositorio().direcciones(ficha.codigo());
    }

    String registrarFicha(EmitirPoliza.Titular titular, ControladorSesion.Sesion sesion, HttpServletRequest peticion) {
        String token = UUID.randomUUID().toString();
        fichas.put(token, new Ficha(titular, peticion.getSession(false).getId(), sesion.usuario(), sesion.intermediario().codigo()));
        return token;
    }

    EmitirPoliza.Titular ficha(String token, ControladorSesion.Sesion sesion, HttpServletRequest peticion) {
        var ficha = token != null && token.length() == 36 ? fichas.getIfPresent(token) : null;
        if (ficha == null || !ficha.sesionHttp().equals(peticion.getSession(false).getId()) ||
            !ficha.usuario().equals(sesion.usuario()) || !ficha.intermediario().equals(sesion.intermediario().codigo())) {
            throw new EmitirPoliza.Rechazo(404, "CLIENTE_NO_VALIDO", null, "La ficha del cliente venció o no corresponde a la sesión.");
        }
        return ficha.titular();
    }

    @ExceptionHandler(EmitirPoliza.Rechazo.class)
    ProblemDetail rechazo(EmitirPoliza.Rechazo error) { return ControladorPolizasEmisor.problema(error); }

    @GetMapping("/catalogos/oficinas")
    List<Opcion> oficinas(HttpServletRequest peticion) {
        acceso.exigirAcceso(peticion);
        return catalogos.sucursales();
    }

    @GetMapping("/catalogos/monedas")
    List<Opcion> monedas(@RequestParam(required = false) String producto, HttpServletRequest peticion) {
        acceso.exigirAcceso(peticion);
        if (producto == null || !producto.matches("[A-Za-z0-9]{1,8}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica el producto.");
        }
        return catalogos.monedas(producto);
    }

}
