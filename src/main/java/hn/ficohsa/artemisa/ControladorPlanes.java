package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/intermediario/emisor")
final class ControladorPlanes {
    private final EmitirPoliza servicio;
    private final ControladorSesion sesiones;
    private final SeguridadPortal seguridad;

    ControladorPlanes(EmitirPoliza servicio, ControladorSesion sesiones, SeguridadPortal seguridad) {
        this.servicio = servicio;
        this.sesiones = sesiones;
        this.seguridad = seguridad;
    }

    @GetMapping("/planes")
    List<EmitirPoliza.Plan> planes(HttpServletRequest peticion) {
        return servicio.repositorio().planes(contexto(exigirAcceso(peticion)));
    }

    static EmitirPoliza.Contexto contexto(ControladorSesion.Sesion sesion) {
        return new EmitirPoliza.Contexto(sesion.usuario(), sesion.intermediario().codigo());
    }

    ControladorSesion.Sesion exigirAcceso(HttpServletRequest peticion) {
        var sesion = sesiones.exigir(peticion);
        if (!seguridad.permiso(sesion.usuario(), "EmisoAutos/BuscarCliente.aspx")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return sesion;
    }
}
