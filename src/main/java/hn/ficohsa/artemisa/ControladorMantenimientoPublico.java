package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.publico.aplicacion.CotizarPublico.*;
import static hn.ficohsa.artemisa.publico.aplicacion.MantenerCotizadorPublico.*;

import hn.ficohsa.artemisa.publico.aplicacion.MantenerCotizadorPublico;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/cotizador-publico/admin")
final class ControladorMantenimientoPublico {
    private final MantenerCotizadorPublico servicio;
    private final ControladorSesion sesiones;
    private final PermisosPortal permisos;

    ControladorMantenimientoPublico(MantenerCotizadorPublico servicio, ControladorSesion sesiones, PermisosPortal permisos) {
        this.servicio = servicio;
        this.sesiones = sesiones;
        this.permisos = permisos;
    }

    @GetMapping("/catalogo")
    Catalogo catalogo(HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.catalogo();
    }

    @PostMapping("/campos")
    Campo crearCampo(@RequestBody Campo campo, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.crearCampo(campo);
    }

    @PostMapping("/listas")
    Lista crearLista(@RequestBody Lista lista, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.crearLista(lista);
    }

    @PostMapping("/agrupadores")
    Agrupador crearAgrupador(@RequestBody Agrupador agrupador, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.crearAgrupador(agrupador);
    }

    @GetMapping("/planes")
    List<ResumenAdmin> planes(HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.planes();
    }

    @PostMapping("/planes")
    Plan crearPlan(@RequestBody SolicitudPlan plan, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.guardarPlan(null, plan);
    }

    @GetMapping("/planes/{codigo}")
    Plan plan(@PathVariable String codigo, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.plan(codigo);
    }

    @PutMapping("/planes/{codigo}")
    Plan actualizarPlan(@PathVariable String codigo, @RequestBody SolicitudPlan plan, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.guardarPlan(codigo, plan);
    }

    @PutMapping("/planes/{codigo}/campos")
    Plan guardarCampos(@PathVariable String codigo, @RequestBody List<PlanCampo> campos, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.guardarCampos(codigo, campos);
    }

    @GetMapping("/planes/{codigo}/formulario")
    Formulario formulario(@PathVariable String codigo, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.formulario(codigo);
    }

    @PostMapping("/planes/{codigo}/tarifas")
    Tarifa crearBorrador(@PathVariable String codigo, @RequestParam(required = false) Integer desde, HttpServletRequest peticion) {
        return servicio.crearBorrador(codigo, desde, administrador(peticion));
    }

    @PutMapping("/planes/{codigo}/tarifas/{numero}/pasos")
    Tarifa guardarPasos(@PathVariable String codigo, @PathVariable int numero, @RequestBody List<Paso> pasos,
                        HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.guardarPasos(codigo, numero, pasos);
    }

    @DeleteMapping("/planes/{codigo}/tarifas/{numero}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void descartar(@PathVariable String codigo, @PathVariable int numero, HttpServletRequest peticion) {
        administrador(peticion);
        servicio.descartar(codigo, numero);
    }

    record Valores(Map<String, String> valores) {}

    @PostMapping("/planes/{codigo}/tarifas/{numero}/simular")
    Simulacion simular(@PathVariable String codigo, @PathVariable int numero, @RequestBody Valores valores,
                       HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.simular(codigo, numero, valores.valores());
    }

    @PostMapping("/planes/{codigo}/tarifas/{numero}/publicar")
    Tarifa publicar(@PathVariable String codigo, @PathVariable int numero, @RequestBody Publicacion solicitud,
                    HttpServletRequest peticion) {
        return servicio.publicar(codigo, numero, solicitud, administrador(peticion));
    }

    @GetMapping("/planes/{codigo}/exportar")
    Paquete exportar(@PathVariable String codigo, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.exportar(codigo);
    }

    @PostMapping("/planes/importar")
    Plan importar(@RequestBody Paquete paquete, @RequestParam(defaultValue = "false") boolean reemplazar, HttpServletRequest peticion) {
        administrador(peticion);
        return servicio.importar(paquete, reemplazar);
    }

    @ExceptionHandler(Rechazo.class)
    ProblemDetail rechazo(Rechazo error) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(error.estado()), error.getMessage());
        problema.setTitle(error.campo() == null ? error.getMessage() : "Hay datos por corregir.");
        if (error.campo() != null) problema.setProperty("errors", Map.of(error.campo(), List.of(error.getMessage())));
        if (error.estado() == 422) problema.setProperty("codigo", "TARIFA_PUBLICA");
        return problema;
    }

    private String administrador(HttpServletRequest peticion) {
        var usuario = sesiones.exigir(peticion).usuario();
        if (!permisos.administraCotizadorPublico(usuario)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes permiso para el mantenimiento del Cotizador Público.");
        }
        return usuario;
    }
}
