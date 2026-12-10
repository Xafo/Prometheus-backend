package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.publico.aplicacion.CotizarPublico;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/publico/cotizador")
final class ControladorCotizadorPublico {
    private final CotizarPublico servicio;
    private final LimiteSolicitudes limite;

    ControladorCotizadorPublico(CotizarPublico servicio, LimiteSolicitudes limite) {
        this.servicio = servicio;
        this.limite = limite;
    }

    @GetMapping("/planes")
    List<CotizarPublico.Resumen> planes(HttpServletRequest peticion) {
        return ejecutar(peticion, servicio::planes);
    }

    @GetMapping("/planes/{codigo}/formulario")
    CotizarPublico.Formulario formulario(@PathVariable String codigo, HttpServletRequest peticion) {
        return ejecutar(peticion, () -> servicio.formulario(codigo));
    }

    @PostMapping("/cotizar")
    CotizarPublico.Resultado cotizar(@RequestBody CotizarPublico.Solicitud solicitud, HttpServletRequest peticion) {
        return ejecutar(peticion, () -> servicio.cotizar(solicitud));
    }

    private <T> T ejecutar(HttpServletRequest peticion, Supplier<T> operacion) {
        limite.exigir("cotizador-publico:" + peticion.getRemoteAddr(), 60);
        try { return operacion.get(); }
        catch (CotizarPublico.NoDisponible e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (CotizarPublico.ValoresInvalidos e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new TarifaPublicaInvalida(e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "El Cotizador Público todavía no tiene una configuración disponible.");
        }
    }

    @ExceptionHandler(CotizarPublico.ValoresInvalidos.class)
    ProblemDetail valoresInvalidos(CotizarPublico.ValoresInvalidos error) {
        var problema = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problema.setTitle(error.getMessage());
        problema.setProperty("errors", error.campos());
        return problema;
    }

    @ExceptionHandler(TarifaPublicaInvalida.class)
    ProblemDetail tarifaInvalida(TarifaPublicaInvalida error) {
        var problema = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        problema.setTitle(error.getMessage());
        problema.setProperty("codigo", "TARIFA_PUBLICA");
        return problema;
    }

    private static final class TarifaPublicaInvalida extends RuntimeException {
        TarifaPublicaInvalida(String mensaje) { super(mensaje); }
    }
}
