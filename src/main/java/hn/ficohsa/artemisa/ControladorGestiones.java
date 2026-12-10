package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.gestiones.aplicacion.ConsultarGestiones;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/intermediario/gestiones")
final class ControladorGestiones {
    private final ConsultarGestiones gestiones;
    private final ControladorSesion sesiones;
    private final LimiteSolicitudes limite;

    ControladorGestiones(ConsultarGestiones gestiones, ControladorSesion sesiones, LimiteSolicitudes limite) {
        this.gestiones = gestiones;
        this.sesiones = sesiones;
        this.limite = limite;
    }

    @GetMapping({"", "/"})
    ResponseEntity<?> buscar(@RequestParam(required = false) String numero, HttpServletRequest peticion) {
        validarSesion(peticion);
        String limpio = numero == null ? "" : numero.replaceAll("(?U)[\\s#]", "");
        if (!limpio.matches("[0-9]{1,15}") || Long.parseLong(limpio) <= 0) {
            return ResponseEntity.badRequest().body(Map.of("errors",
                Map.of("numero", List.of("Escribe solo el número de la gestión o de la solicitud."))));
        }
        long id = Long.parseLong(limpio);
        return ResponseEntity.ok(gestiones.buscar(id));
    }

    @GetMapping("/{gestion}")
    ConsultarGestiones.Detalle detalle(@PathVariable long gestion, HttpServletRequest peticion) {
        validarSesion(peticion);
        return gestiones.detalle(gestion)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No encontramos una gestión con ese número."));
    }

    private void validarSesion(HttpServletRequest peticion) {
        var sesion = sesiones.exigir(peticion);
        limite.exigir("gestiones:" + sesion.usuario(), 30);
    }

}
