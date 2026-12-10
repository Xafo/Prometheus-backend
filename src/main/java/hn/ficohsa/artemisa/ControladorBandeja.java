package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.bandeja.aplicacion.ConsultarBandeja;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/intermediario/cotizaciones/bandeja")
final class ControladorBandeja {
    private final ControladorSesion sesiones;
    private final SeguridadPortal seguridad;
    private final ConsultarBandeja consulta;

    ControladorBandeja(ControladorSesion sesiones, SeguridadPortal seguridad, ConsultarBandeja consulta) {
        this.sesiones = sesiones;
        this.seguridad = seguridad;
        this.consulta = consulta;
    }

    @GetMapping({"", "/"})
    ConsultarBandeja.Pagina listar(HttpServletRequest peticion,
        @RequestParam(required = false) LocalDate desde, @RequestParam(required = false) LocalDate hasta,
        @RequestParam(required = false) String codProd, @RequestParam(required = false) String codPlan,
        @RequestParam(required = false) String puntoServicio, @RequestParam(required = false) String texto,
        @RequestParam(defaultValue = "1") int pagina, @RequestParam(defaultValue = "25") int tamano,
        @RequestParam(defaultValue = "fechaIngreso") String orden, @RequestParam(defaultValue = "desc") String dir) {
        String usuario = usuario(peticion);
        try {
            var filtro = consulta.filtros(consulta.rango(desde, hasta), codProd, codPlan, puntoServicio,
                texto, pagina, tamano, orden, dir);
            return consulta.listar(usuario, filtro);
        } catch (IllegalArgumentException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage());
        }
    }

    @GetMapping("/opciones")
    ConsultarBandeja.Opciones opciones(HttpServletRequest peticion, @RequestParam(required = false) LocalDate desde,
                                     @RequestParam(required = false) LocalDate hasta) {
        String usuario = usuario(peticion);
        try {
            return consulta.opciones(usuario, consulta.rango(desde, hasta));
        } catch (IllegalArgumentException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage());
        }
    }

    @GetMapping("/{idepol:[0-9]+}")
    ConsultarBandeja.Cotizacion obtener(@PathVariable long idepol, HttpServletRequest peticion) {
        return consulta.obtener(usuario(peticion), idepol)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    String usuario(HttpServletRequest peticion) {
        var sesion = sesiones.exigir(peticion);
        if (!seguridad.permiso(sesion.usuario(), "CotizadorDinamico/Bandeja.aspx")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return sesion.usuario();
    }
}
