package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.bandeja.aplicacion.ConsultarBandeja;
import hn.ficohsa.artemisa.cotizador.aplicacion.ClavePlan;
import hn.ficohsa.artemisa.cotizador.aplicacion.ConsultarPlanesCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.CrearCotizacion;
import hn.ficohsa.artemisa.cotizador.aplicacion.DatosParticulares;
import hn.ficohsa.artemisa.cotizador.aplicacion.RiesgosCotizacion;
import java.util.Locale;
import java.util.function.Predicate;
import hn.ficohsa.artemisa.cotizador.aplicacion.PagoCotizador;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/intermediario/cotizaciones/cotizador/cotizaciones")
final class ControladorCotizaciones {
    record Certificado(int numero) {}
    record SolicitudTarifa(String formaPago) {}
    record Valores(List<String> campos, Map<String, String> valores) {}
    record Prima(boolean calculada, String moneda, BigDecimal neta, BigDecimal gastos, BigDecimal recargos,
                 BigDecimal impuesto, BigDecimal total, String formaPago, BigDecimal primeraCuota,
                 int cuotasRestantes, BigDecimal montoCuota) {}
    record Detalle(ConsultarBandeja.Cotizacion cotizacion, ClavePlan plan, ConsultarPlanesCotizador.Reglas reglas,
                   List<Certificado> certificados, Prima prima) {}

    private final ControladorSesion sesiones;
    private final SeguridadPortal seguridad;
    private final CrearCotizacion creacion;
    private final ConsultarBandeja bandeja;
    private final DatosParticulares datos;
    private final PagoCotizador pagos;
    private final RiesgosCotizacion riesgos;
    private final Object[] candados = java.util.stream.IntStream.range(0, 256)
        .mapToObj(i -> new Object()).toArray();

    ControladorCotizaciones(ControladorSesion sesiones, SeguridadPortal seguridad,
                            CrearCotizacion creacion, ConsultarBandeja bandeja,
                            DatosParticulares datos, PagoCotizador pagos, RiesgosCotizacion riesgos) {
        this.sesiones = sesiones;
        this.seguridad = seguridad;
        this.creacion = creacion;
        this.bandeja = bandeja;
        this.datos = datos;
        this.pagos = pagos;
        this.riesgos = riesgos;
    }

    @PostMapping
    ResponseEntity<?> crear(@RequestBody CrearCotizacion.Solicitud solicitud, HttpServletRequest peticion) {
        var sesion = acceso(peticion);
        long idepol = creacion.ejecutar(solicitud, sesion.usuario(), sesion.intermediario().codigo());
        return ResponseEntity.created(URI.create(peticion.getRequestURI() + "/" + idepol)).body(Map.of("idepol", idepol));
    }

    @GetMapping("/{idepol}")
    Detalle detalle(@PathVariable long idepol, HttpServletRequest peticion) {
        var cotizacion = propia(idepol, peticion);
        var plan = plan(cotizacion);
        return new Detalle(cotizacion, plan, ConsultarPlanesCotizador.reglas(plan.producto()),
            leerCertificados(idepol), prima(cotizacion));
    }

    @GetMapping("/{idepol}/prima")
    Prima prima(@PathVariable long idepol, HttpServletRequest peticion) {
        return prima(propia(idepol, peticion));
    }

    @GetMapping("/{idepol}/certificados")
    List<Certificado> certificados(@PathVariable long idepol, HttpServletRequest peticion) {
        propia(idepol, peticion);
        return leerCertificados(idepol);
    }

    @GetMapping("/{idepol}/datos-particulares")
    DatosParticulares.Formulario formulario(@PathVariable long idepol,
        @RequestParam(required = false) Integer certificado, HttpServletRequest peticion) {
        propia(idepol, peticion);
        var certificados = leerCertificados(idepol);
        if (certificado != null && certificados.stream().noneMatch(c -> c.numero() == certificado)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return datos.formulario(idepol, certificado == null ? siguiente(certificados) : certificado, certificado != null);
    }

    @PostMapping("/{idepol}/datos-particulares/listas")
    Map<String, List<hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion>> listas(
        @PathVariable long idepol, @RequestBody Valores solicitud, HttpServletRequest peticion) {
        propia(idepol, peticion);
        return datos.listas(idepol, siguiente(leerCertificados(idepol)), solicitud.campos(), solicitud.valores());
    }

    @PostMapping("/{idepol}/datos-particulares/listas/{campo}")
    List<hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion> lista(
        @PathVariable long idepol, @PathVariable String campo, @RequestBody Valores solicitud, HttpServletRequest peticion) {
        return listas(idepol, new Valores(List.of(campo), solicitud.valores()), peticion).get(campo.toUpperCase(Locale.ROOT));
    }

    @PutMapping("/{idepol}/certificados/{cert}/datos-particulares")
    Object guardarDatos(@PathVariable long idepol, @PathVariable int cert, @RequestBody Valores solicitud,
                        HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            var cotizacion = propia(idepol, peticion);
            var certificados = leerCertificados(idepol);
            boolean existe = certificados.stream().anyMatch(c -> c.numero() == cert);
            if (!existe && cert != siguiente(certificados)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            if (!existe && cert > ConsultarPlanesCotizador.reglas(cotizacion.codProd()).maximoCertificados()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Este producto no admite más certificados.");
            }
            return datos.guardar(idepol, cert, existe, solicitud.valores());
        }
    }

    @GetMapping("/{idepol}/formas-pago")
    List<PagoCotizador.Forma> formas(@PathVariable long idepol, HttpServletRequest peticion) {
        propia(idepol, peticion);
        return pagos.formas(idepol);
    }

    @PostMapping("/{idepol}/tarificar")
    Prima tarificar(@PathVariable long idepol, @RequestBody SolicitudTarifa solicitud, HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            var cotizacion = propia(idepol, peticion);
            var formas = pagos.formas(idepol);
            if (formas.isEmpty()) {
                throw new CrearCotizacion.Rechazo(409, "DATOS_INCOMPLETOS", "Completa y guarda los datos particulares.");
            }
            if (formas.stream().noneMatch(f -> f.codigo().equals(solicitud.formaPago()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige una forma de pago de la lista.");
            }
            pagos.tarificar(idepol, solicitud.formaPago());
            return prima(bandeja.obtener(cotizacion.usuarioCreador(), idepol)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        }
    }

    @PostMapping("/{idepol}/certificados")
    Certificado agregarCertificado(@PathVariable long idepol, HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            var c = propia(idepol, peticion);
            var reglas = ConsultarPlanesCotizador.reglas(c.codProd());
            var existentes = leerCertificados(idepol);
            int siguiente = siguiente(existentes);
            if (!reglas.permiteAgregarCertificados() || siguiente > reglas.maximoCertificados()) {
                throw new CrearCotizacion.Rechazo(409, "Este producto no permite agregar más certificados.");
            }
            if (existentes.isEmpty()) {
                throw new CrearCotizacion.Rechazo(409, "Primero completa los datos del riesgo.");
            }
            riesgos.repositorio().copiarCertificado(idepol, siguiente);
            return leerCertificados(idepol).stream().filter(cert -> cert.numero() == siguiente).findFirst()
                .orElseThrow(() -> new CrearCotizacion.Rechazo(422, "No se pudo agregar el certificado."));
        }
    }

    @GetMapping("/{idepol}/certificados/{cert}/coberturas")
    List<RiesgosCotizacion.Cobertura> coberturas(@PathVariable long idepol, @PathVariable int cert, HttpServletRequest peticion) {
        propia(idepol, peticion);
        return riesgos.repositorio().coberturas(idepol, cert);
    }

    @GetMapping("/{idepol}/certificados/{cert}/ubicaciones")
    List<RiesgosCotizacion.Ubicacion> ubicaciones(@PathVariable long idepol, @PathVariable int cert, HttpServletRequest peticion) {
        verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::ubicacion);
        return riesgos.repositorio().ubicaciones(idepol, cert);
    }

    @PostMapping("/{idepol}/certificados/{cert}/ubicaciones")
    List<RiesgosCotizacion.Ubicacion> agregarUbicacion(@PathVariable long idepol, @PathVariable int cert,
        @RequestBody RiesgosCotizacion.NuevaUbicacion solicitud, HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::ubicacion);
            return riesgos.guardarUbicacion(idepol, cert, solicitud);
        }
    }

    @DeleteMapping("/{idepol}/certificados/{cert}/ubicaciones")
    List<RiesgosCotizacion.Ubicacion> eliminarUbicacion(@PathVariable long idepol, @PathVariable int cert,
        HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::ubicacion);
            riesgos.repositorio().borrarUbicaciones(idepol, cert);
            return riesgos.repositorio().ubicaciones(idepol, cert);
        }
    }

    @GetMapping("/{idepol}/certificados/{cert}/inventario")
    List<RiesgosCotizacion.Item> inventario(@PathVariable long idepol, @PathVariable int cert, HttpServletRequest peticion) {
        verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::inventario);
        return riesgos.repositorio().inventario(idepol, cert);
    }

    @PostMapping("/{idepol}/certificados/{cert}/inventario")
    List<RiesgosCotizacion.Item> agregarItem(@PathVariable long idepol, @PathVariable int cert,
        @RequestBody RiesgosCotizacion.NuevoItem solicitud, HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            var c = verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::inventario);
            return riesgos.guardarItem(idepol, cert, plan(c), solicitud);
        }
    }

    @DeleteMapping("/{idepol}/certificados/{cert}/inventario/{id}")
    List<RiesgosCotizacion.Item> eliminarItem(@PathVariable long idepol, @PathVariable int cert,
        @PathVariable long id, HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::inventario);
            return riesgos.borrarItem(idepol, cert, id);
        }
    }

    @GetMapping("/{idepol}/certificados/{cert}/equipos")
    List<RiesgosCotizacion.Equipo> equipos(@PathVariable long idepol, @PathVariable int cert, HttpServletRequest peticion) {
        verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::equipo);
        return riesgos.repositorio().equipos(idepol, cert);
    }

    @PostMapping("/{idepol}/certificados/{cert}/equipos")
    List<RiesgosCotizacion.Equipo> agregarEquipo(@PathVariable long idepol, @PathVariable int cert,
        @RequestBody RiesgosCotizacion.NuevoEquipo solicitud, HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::equipo);
            return riesgos.guardarEquipo(idepol, cert, solicitud);
        }
    }

    @DeleteMapping("/{idepol}/certificados/{cert}/equipos/{id}")
    List<RiesgosCotizacion.Equipo> eliminarEquipo(@PathVariable long idepol, @PathVariable int cert,
        @PathVariable long id, HttpServletRequest peticion) {
        synchronized (candado(idepol)) {
            verificarRiesgo(idepol, cert, peticion, ConsultarPlanesCotizador.Reglas::equipo);
            return riesgos.borrarEquipo(idepol, cert, id);
        }
    }

    private ConsultarBandeja.Cotizacion verificarRiesgo(long idepol, int cert, HttpServletRequest peticion,
        Predicate<ConsultarPlanesCotizador.Reglas> permitido) {
        var cotizacion = propia(idepol, peticion);
        if (!permitido.test(ConsultarPlanesCotizador.reglas(cotizacion.codProd()))) {
            throw new CrearCotizacion.Rechazo(409, "Este producto no admite esta operación.");
        }
        if (leerCertificados(idepol).stream().noneMatch(c -> c.numero() == cert)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return cotizacion;
    }

    private static ClavePlan plan(ConsultarBandeja.Cotizacion cotizacion) {
        return ClavePlan.leer(String.join("-", cotizacion.codProd(), cotizacion.codPlan(), cotizacion.revPlan()))
            .orElseThrow(() -> new CrearCotizacion.Rechazo(422, "La cotización tiene un plan no reconocido."));
    }

    @ExceptionHandler(CrearCotizacion.Rechazo.class)
    ResponseEntity<?> rechazo(CrearCotizacion.Rechazo error) {
        var problema = org.springframework.http.ProblemDetail.forStatus(HttpStatus.valueOf(error.estado()));
        problema.setTitle(error.getMessage());
        if (!error.campos().isEmpty()) problema.setProperty("errors", error.campos());
        if (error.codigo() != null) problema.setProperty("codigo", error.codigo());
        return ResponseEntity.status(error.estado()).body(problema);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> solicitudInvalida(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("title", error.getMessage()));
    }

    private int siguiente(List<Certificado> certificados) {
        return certificados.stream().mapToInt(Certificado::numero).max().orElse(0) + 1;
    }

    private Object candado(long id) {
        return candados[(int) Math.floorMod(id, candados.length)];
    }

    private List<Certificado> leerCertificados(long idepol) {
        return riesgos.repositorio().certificados(idepol).stream().map(Certificado::new).toList();
    }

    private static Prima prima(ConsultarBandeja.Cotizacion c) {
        return new Prima(c.primaTotal().signum() > 0, c.codMoneda(), c.primaNeta(), c.gastosEmision(),
            c.recargos(), c.impuesto(), c.primaTotal(), c.formaPago(), c.primeraCuota(), c.cuotasRestantes(), c.montoCuota());
    }

    private ConsultarBandeja.Cotizacion propia(long idepol, HttpServletRequest peticion) {
        return bandeja.obtener(acceso(peticion).usuario(), idepol)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private ControladorSesion.Sesion acceso(HttpServletRequest peticion) {
        var sesion = sesiones.exigir(peticion);
        if (!seguridad.permiso(sesion.usuario(), "CotizadorDinamico/CotizadorDinamico.aspx")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return sesion;
    }
}
