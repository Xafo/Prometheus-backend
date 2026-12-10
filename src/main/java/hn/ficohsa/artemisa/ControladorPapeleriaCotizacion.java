package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.bandeja.aplicacion.ConsultarBandeja;
import hn.ficohsa.artemisa.bandeja.aplicacion.ExcelCotizaciones;
import hn.ficohsa.artemisa.bandeja.aplicacion.PapeleriaCotizacion;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/intermediario/cotizaciones")
final class ControladorPapeleriaCotizacion {
    record Correo(String correo) {}
    private final ControladorBandeja acceso;
    private final ConsultarBandeja bandeja;
    private final PapeleriaCotizacion papeleria;
    private final LimiteSolicitudes limites;

    ControladorPapeleriaCotizacion(ControladorBandeja acceso, ConsultarBandeja bandeja, PapeleriaCotizacion papeleria,
                                   LimiteSolicitudes limites) {
        this.acceso = acceso;
        this.bandeja = bandeja;
        this.papeleria = papeleria;
        this.limites = limites;
    }

    @GetMapping("/bandeja/exportar")
    ResponseEntity<byte[]> exportar(@RequestParam(required = false) LocalDate desde, @RequestParam(required = false) LocalDate hasta,
        @RequestParam(required = false) String codProd, @RequestParam(required = false) String codPlan,
        @RequestParam(required = false) String puntoServicio, @RequestParam(required = false) String texto,
        @RequestParam(defaultValue = "fechaIngreso") String orden, @RequestParam(defaultValue = "desc") String dir,
        HttpServletRequest peticion) {
        var usuario = acceso.usuario(peticion);
        try {
            var filtros = bandeja.filtros(bandeja.rango(desde, hasta), codProd, codPlan, puntoServicio, texto, 1, 25, orden, dir);
            var bytes = ExcelCotizaciones.generar(bandeja.exportar(usuario, filtros));
            var hoy = LocalDate.now(ZoneId.of("America/Tegucigalpa")).format(DateTimeFormatter.BASIC_ISO_DATE);
            return archivo(bytes, "Cotizaciones-" + hoy + ".xlsx",
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @PostMapping("/cotizaciones/{idepol}/pdf")
    ResponseEntity<byte[]> pdf(@PathVariable long idepol, HttpServletRequest peticion) {
        var cotizacion = propia(idepol, peticion);
        return archivo(papeleria.pdf(cotizacion), "Cotizacion-" + idepol + ".pdf", MediaType.APPLICATION_PDF);
    }

    @PostMapping("/cotizaciones/{idepol}/correo")
    ResponseEntity<?> enviar(@PathVariable long idepol, @RequestBody Correo solicitud, HttpServletRequest peticion) {
        propia(idepol, peticion);
        String correo;
        try {
            correo = PapeleriaCotizacion.correo(solicitud.correo());
        } catch (IllegalArgumentException e) {
            var problema = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
            problema.setTitle(e.getMessage());
            problema.setProperty("errors", Map.of("correo", List.of(e.getMessage())));
            return ResponseEntity.badRequest().body(problema);
        }
        papeleria.enviar(idepol, correo);
        return ResponseEntity.ok(Map.of("enviado", true));
    }

    @ExceptionHandler(PapeleriaCotizacion.NoDisponible.class)
    ProblemDetail noDisponible(PapeleriaCotizacion.NoDisponible error) {
        var problema = ProblemDetail.forStatus(HttpStatus.BAD_GATEWAY);
        problema.setTitle(error.getMessage());
        return problema;
    }

    private ConsultarBandeja.Cotizacion propia(long idepol, HttpServletRequest peticion) {
        String usuario = acceso.usuario(peticion);
        limites.exigir("papeleria:" + usuario, 10);
        return bandeja.obtener(usuario, idepol).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static ResponseEntity<byte[]> archivo(byte[] bytes, String nombre, MediaType tipo) {
        return ResponseEntity.ok().contentType(tipo).header(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(nombre).build().toString()).body(bytes);
    }
}
