package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.cotizador.aplicacion.BuscarClienteCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.ClientesCotizador;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/intermediario/cotizaciones/cotizador/clientes")
final class ControladorClientesCotizador {
    private final ControladorSesion sesiones;
    private final SeguridadPortal seguridad;
    private final BuscarClienteCotizador buscar;

    ControladorClientesCotizador(ControladorSesion sesiones, SeguridadPortal seguridad, BuscarClienteCotizador buscar) {
        this.sesiones = sesiones;
        this.seguridad = seguridad;
        this.buscar = buscar;
    }

    @GetMapping("/{identidad}")
    ClientesCotizador.Cliente buscar(@PathVariable String identidad, HttpServletRequest peticion) {
        var sesion = sesiones.exigir(peticion);
        if (!seguridad.permiso(sesion.usuario(), "CotizadorDinamico/CotizadorDinamico.aspx")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        try {
            return buscar.ejecutar(identidad).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        } catch (IllegalArgumentException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage());
        }
    }
}
