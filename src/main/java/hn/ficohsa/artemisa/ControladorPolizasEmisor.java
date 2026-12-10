package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza.*;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import hn.ficohsa.artemisa.cotizador.aplicacion.CrearCotizacion;
import hn.ficohsa.artemisa.cotizador.aplicacion.DatosParticulares;
import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza;
import hn.ficohsa.artemisa.emisor.aplicacion.MejorasEmision;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/intermediario/emisor")
final class ControladorPolizasEmisor {
    private static final Logger LOG = LoggerFactory.getLogger(ControladorPolizasEmisor.class);
    private static final String ENCABEZADO = "X-Expediente-Emision";
    record Respuesta(String numero, int certificado, String producto, String plan, String moneda, String expediente,
                     boolean colectiva, Long gestion) {}
    record Pago(String formaPago) {}
    record Valores(List<String> campos, Map<String, String> valores) {}
    record SolicitudBeneficiario(String codigo, BigDecimal monto) {}
    record Observacion(String observacion) {}
    record Gestion(long gestion) {}

    private static final class Turno {
        final String sesion;
        final Contexto contexto;
        final Expediente expediente;
        String formaTarificada;
        Emision emitida;

        Turno(String sesion, Contexto contexto, Expediente expediente) {
            this.sesion = sesion;
            this.contexto = contexto;
            this.expediente = expediente;
        }
    }

    private final ControladorPlanes acceso;
    private final ControladorClientesEmisor clientes;
    private final EmitirPoliza servicio;
    private final MejorasEmision mejoras;
    private final DatosParticulares normal;
    private final DatosParticulares colectiva;

    private final Cache<String, Turno> expedientes = Caffeine.newBuilder().expireAfterWrite(Duration.ofHours(8))
        .maximumSize(20_000).build();
    private final Object[] candados = IntStream.range(0, 256).mapToObj(i -> new Object()).toArray();

    ControladorPolizasEmisor(ControladorPlanes acceso, ControladorClientesEmisor clientes, EmitirPoliza servicio,
                            MejorasEmision mejoras, DatosParticulares.Emision datos) {
        this.acceso = acceso;
        this.clientes = clientes;
        this.servicio = servicio;
        this.mejoras = mejoras;
        this.normal = datos.paraEmision(false);
        this.colectiva = datos.paraEmision(true);
    }

    @PostMapping("/polizas")
    @ResponseStatus(HttpStatus.CREATED)
    Respuesta crear(@RequestBody Solicitud solicitud, HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        clientes.exigirDisponible(sesion);
        var ficha = clientes.ficha(peticion.getHeader("X-Cliente-Emision"), sesion, peticion);
        var contexto = ControladorPlanes.contexto(sesion);
        return crearTurno(servicio.crear(contexto, ficha, solicitud, clientes.esColectiva(sesion)), contexto, peticion);
    }

    @GetMapping("/polizas/datos-particulares")
    DatosParticulares.Formulario formulario(HttpServletRequest peticion) {
        var e = exigir(peticion).expediente;
        var formulario = datos(e).formulario(e.poliza().idepol(), e.poliza().certificado(), true);
        var guardada = formulario.campos().stream().anyMatch(c -> c.valor() != null && !c.valor().isBlank());
        return new DatosParticulares.Formulario(formulario.certificado(), guardada, formulario.campos(), formulario.listas());
    }

    @PostMapping("/polizas/datos-particulares/listas")
    Map<String, List<Opcion>> listas(@RequestBody Valores solicitud, HttpServletRequest peticion) {
        var e = exigir(peticion).expediente;
        return datos(e).listas(e.poliza().idepol(), e.poliza().certificado(), solicitud.campos(), solicitud.valores());
    }

    @PutMapping("/polizas/datos-particulares")
    DatosParticulares.Formulario guardar(@RequestBody Valores solicitud, HttpServletRequest peticion) {
        var turno = exigir(peticion);
        var e = turno.expediente;
        synchronized (candado(e)) {
            pendiente(turno);
            var formulario = datos(e).guardar(e.poliza().idepol(), e.poliza().certificado(), true, solicitud.valores());
            turno.formaTarificada = null;
            return formulario;
        }
    }

    @GetMapping("/polizas/formas-pago")
    List<FormaPago> formas(HttpServletRequest peticion) {
        return servicio.repositorio().formas(exigir(peticion).expediente.poliza().idepol());
    }

    @GetMapping("/polizas/prima")
    Prima prima(HttpServletRequest peticion) {
        var e = exigir(peticion).expediente;
        if (e.colectiva()) throw new Rechazo(409, "PRIMA_COLECTIVA", null, "Consulta la prima del certificado al tarificar.");
        return servicio.repositorio().prima(e);
    }

    @PostMapping("/polizas/tarificar")
    Tarifa tarificar(@RequestBody Pago solicitud, HttpServletRequest peticion) {
        var turno = exigir(peticion);
        synchronized (candado(turno.expediente)) {
            pendiente(turno);
            var tarifa = servicio.tarificar(turno.expediente, solicitud.formaPago());
            turno.formaTarificada = tarifa.formaPago();
            return tarifa;
        }
    }

    @GetMapping("/polizas/beneficiario")
    Beneficiarios beneficiarios(HttpServletRequest peticion) {
        return servicio.beneficiarios(exigir(peticion).expediente);
    }

    @PutMapping("/polizas/beneficiario")
    Beneficiarios guardarBeneficiario(@RequestBody SolicitudBeneficiario solicitud, HttpServletRequest peticion) {
        var turno = exigir(peticion);
        synchronized (candado(turno.expediente)) {
            pendiente(turno);
            return servicio.guardarBeneficiario(turno.expediente, solicitud.codigo(), solicitud.monto());
        }
    }

    @PostMapping("/polizas/emitir")
    Emision emitir(@RequestBody Pago pago, HttpServletRequest peticion) {
        var turno = exigir(peticion);
        var e = turno.expediente;
        synchronized (candado(e)) {
            if (turno.emitida != null && Objects.equals(turno.formaTarificada, pago.formaPago())) return turno.emitida;
            pendiente(turno);
            if (turno.formaTarificada == null || !turno.formaTarificada.equals(pago.formaPago())) {
                throw new Rechazo(409, "PRIMA_SIN_CALCULAR", null, "Calcula la prima con la forma de pago que usarás.");
            }
            mejoras.verificarAntesDeEmitir(e, turno.contexto);
            var resultado = servicio.emitir(e, pago.formaPago());
            if (e.gestion() != null && resultado.exito()) {
                boolean cerrada = false;
                try {
                    cerrada = mejoras.repositorio().cerrar(e.gestion(), turno.contexto.usuario());
                } catch (RuntimeException error) {
                    LOG.warn("La póliza se emitió, pero falló el cierre de la gestión {}.", e.gestion(), error);
                }
                resultado = new Emision(true, resultado.numero(), resultado.certificado(), resultado.operacion(), cerrada, resultado.mensaje());
            }
            return turno.emitida = resultado;
        }
    }

    @GetMapping("/mejoras")
    List<MejorasEmision.Pendiente> mejoras(HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        if (clientes.esColectiva(sesion)) throw MejorasEmision.soloNormal();
        return mejoras.repositorio().listar(sesion.usuario());
    }

    @PostMapping("/polizas/mejoras")
    Gestion pedir(@RequestBody Observacion solicitud, HttpServletRequest peticion) {
        var turno = exigir(peticion);
        synchronized (candado(turno.expediente)) {
            pendiente(turno);
            return new Gestion(mejoras.solicitar(turno.expediente, turno.contexto, solicitud.observacion()));
        }
    }

    @PostMapping("/mejoras/{gestion}/retomar")
    Respuesta retomar(@PathVariable long gestion, HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        if (clientes.esColectiva(sesion)) throw MejorasEmision.soloNormal();
        clientes.exigirDisponible(sesion);
        var contexto = ControladorPlanes.contexto(sesion);
        return crearTurno(mejoras.retomar(gestion, contexto), contexto, peticion);
    }

    @ExceptionHandler(EmitirPoliza.Rechazo.class)
    ProblemDetail rechazo(EmitirPoliza.Rechazo error) {
        return problema(error);
    }

    @ExceptionHandler(CrearCotizacion.Rechazo.class)
    ProblemDetail rechazoDatos(CrearCotizacion.Rechazo error) {
        var detalle = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(error.estado()), error.getMessage());
        detalle.setTitle(error.getMessage());
        if (!error.campos().isEmpty()) detalle.setProperty("errors", error.campos());
        if (error.estado() == 422) detalle.setProperty("codigo", "REGLA_NEGOCIO");
        return detalle;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail datosInvalidos(IllegalArgumentException error) {
        var detalle = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, error.getMessage());
        detalle.setTitle(error.getMessage());
        return detalle;
    }

    static ProblemDetail problema(EmitirPoliza.Rechazo error) {
        var detalle = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(error.estado()), error.getMessage());
        detalle.setTitle(error.getMessage());
        if (error.codigo() != null) detalle.setProperty("codigo", error.codigo());
        if (error.campo() != null) detalle.setProperty("errors", Map.of(error.campo(), List.of(error.getMessage())));
        return detalle;
    }

    private Respuesta crearTurno(Expediente e, Contexto c, HttpServletRequest peticion) {
        String token = UUID.randomUUID().toString();
        expedientes.put(token, new Turno(peticion.getSession(false).getId(), c, e));
        return new Respuesta(e.poliza().numero(), e.poliza().certificado(), e.plan().descProducto(), e.plan().descPlan(),
            e.moneda(), token, e.colectiva(), e.gestion());
    }

    private Turno exigir(HttpServletRequest peticion) {
        var sesion = acceso.exigirAcceso(peticion);
        clientes.exigirDisponible(sesion);
        var contexto = ControladorPlanes.contexto(sesion);
        var token = peticion.getHeader(ENCABEZADO);
        var turno = token == null || token.length() != 36 ? null : expedientes.getIfPresent(token);
        if (turno == null || !turno.sesion.equals(peticion.getSession(false).getId()) || !turno.contexto.equals(contexto)) {
            throw new Rechazo(404, "EXPEDIENTE_NO_VALIDO", null, "Esta emisión venció o no corresponde a tu sesión.");
        }
        return turno;
    }

    private DatosParticulares datos(Expediente e) { return e.colectiva() ? colectiva : normal; }

    private Object candado(Expediente e) { return candados[Math.floorMod(e.poliza().idepol(), candados.length)]; }

    private static void pendiente(Turno turno) {
        if (turno.emitida != null) throw new Rechazo(409, "POLIZA_EMITIDA", null, "Esta póliza ya se emitió.");
    }
}
