package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.ClavePlan;
import hn.ficohsa.artemisa.cotizador.aplicacion.ConsultarPlanesCotizador;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/intermediario/cotizaciones/cotizador/catalogos")
final class ControladorCatalogosCotizador {
    record Vigencia(Boolean vigente, boolean existe) {}
    private final ControladorSesion sesiones;
    private final SeguridadPortal seguridad;
    private final CatalogosCotizador catalogos;
    private final ConsultarPlanesCotizador planes;

    ControladorCatalogosCotizador(ControladorSesion sesiones, SeguridadPortal seguridad,
                                CatalogosCotizador catalogos, ConsultarPlanesCotizador planes) {
        this.sesiones = sesiones;
        this.seguridad = seguridad;
        this.catalogos = catalogos;
        this.planes = planes;
    }

    @GetMapping("/areas")
    List<CatalogosCotizador.Opcion> areas(HttpServletRequest peticion) {
        acceso(peticion);
        return catalogos.areas();
    }

    @GetMapping("/planes")
    List<ConsultarPlanesCotizador.Plan> planes(@RequestParam(required = false) String area, HttpServletRequest peticion) {
        var sesion = acceso(peticion);
        validarCodigo(area, "Indica el área.");
        return planes.ejecutar(area, sesion.usuario());
    }

    @GetMapping("/monedas")
    List<CatalogosCotizador.Opcion> monedas(@RequestParam(required = false) String producto, HttpServletRequest peticion) {
        acceso(peticion);
        validarCodigo(producto, "Indica el producto.");
        return catalogos.monedas(producto);
    }

    @GetMapping("/sucursales")
    List<CatalogosCotizador.Opcion> sucursales(HttpServletRequest peticion) {
        acceso(peticion);
        return catalogos.sucursales();
    }

    @GetMapping("/puntos-servicio")
    List<CatalogosCotizador.Opcion> puntosServicio(HttpServletRequest peticion) {
        return catalogos.puntosServicio(acceso(peticion).intermediario().codigo());
    }

    @GetMapping("/plan-vigente")
    Vigencia vigencia(@RequestParam(required = false) String plan, HttpServletRequest peticion) {
        acceso(peticion);
        var clave = ClavePlan.leer(plan)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Plan no válido."));
        return new Vigencia(catalogos.vigente(clave), true);
    }

    @GetMapping("/departamentos")
    List<CatalogosCotizador.Opcion> departamentos(@RequestParam(required = false) String pais, HttpServletRequest peticion) {
        acceso(peticion);
        validarCodigo(pais, "Indica pais.");
        return catalogos.departamentos(pais);
    }

    @GetMapping("/ciudades")
    List<CatalogosCotizador.Opcion> ciudades(@RequestParam(required = false) String pais, @RequestParam(required = false) String departamento, HttpServletRequest peticion) {
        acceso(peticion);
        validarCodigo(pais, "Indica pais.");
        validarCodigo(departamento, "Indica departamento.");
        return catalogos.ciudades(pais, departamento);
    }

    @GetMapping("/municipios")
    List<CatalogosCotizador.Opcion> municipios(@RequestParam(required = false) String pais, @RequestParam(required = false) String departamento, @RequestParam(required = false) String ciudad, HttpServletRequest peticion) {
        acceso(peticion);
        validarCodigo(pais, "Indica pais.");
        validarCodigo(departamento, "Indica departamento.");
        validarCodigo(ciudad, "Indica ciudad.");
        return catalogos.municipios(pais, departamento, ciudad);
    }

    @GetMapping("/zonas")
    List<CatalogosCotizador.Opcion> zonas(@RequestParam(required = false) String pais, @RequestParam(required = false) String departamento, @RequestParam(required = false) String ciudad, @RequestParam(required = false) String municipio, HttpServletRequest peticion) {
        acceso(peticion);
        validarCodigo(pais, "Indica pais.");
        validarCodigo(departamento, "Indica departamento.");
        validarCodigo(ciudad, "Indica ciudad.");
        validarCodigo(municipio, "Indica municipio.");
        return catalogos.zonas(pais, departamento, ciudad, municipio);
    }

    @GetMapping("/zonas-sismicas")
    List<CatalogosCotizador.Opcion> zonasSismicas(@RequestParam(required = false) String pais, @RequestParam(required = false) String departamento, @RequestParam(required = false) String ciudad, HttpServletRequest peticion) {
        acceso(peticion);
        validarCodigo(pais, "Indica pais.");
        validarCodigo(departamento, "Indica departamento.");
        validarCodigo(ciudad, "Indica ciudad.");
        return catalogos.zonasSismicas(pais, departamento, ciudad);
    }

    @GetMapping("/tipos-inventario")
    List<CatalogosCotizador.Opcion> tiposInventario(@RequestParam(required = false) String plan, HttpServletRequest peticion) {
        acceso(peticion);
        var clave = ClavePlan.leer(plan)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Plan no válido."));
        return catalogos.tiposInventario(clave);
    }

    @GetMapping("/tipos-equipo")
    List<CatalogosCotizador.Opcion> tiposEquipo(HttpServletRequest peticion) {
        acceso(peticion);
        return catalogos.tiposEquipo();
    }

    private ControladorSesion.Sesion acceso(HttpServletRequest peticion) {
        var sesion = sesiones.exigir(peticion);
        if (!seguridad.permiso(sesion.usuario(), "CotizadorDinamico/CotizadorDinamico.aspx")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return sesion;
    }

    private static void validarCodigo(String codigo, String mensaje) {
        if (codigo == null || !codigo.matches("[A-Za-z0-9]{1,20}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
        }
    }
}
