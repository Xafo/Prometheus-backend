package hn.ficohsa.artemisa;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
final class ControladorSesion {
    private static final String ATRIBUTO = "portal.sesion";
    record Login(String usuario, String clave) {}
    record Cambio(String usuario, String claveActual, String claveNueva) {}
    record Seleccion(String codigo) {}
    record Sesion(String usuario, String modulo, long id, int minutos,
                  SeguridadPortal.Intermediario intermediario) {}
    record Datos(String usuario, String nombre, String codIntermediario, String nombreIntermediario,
                 String ultimaConexion, int minutosExpiracion, List<String> permisos) {}

    private final SeguridadPortal oracle;
    private final CredencialesRsa rsa;
    private final CifradoLegado cifrado;
    private final LimiteSolicitudes limite;
    private final PermisosPortal permisos;
    private final IntentosIngreso intentos;
    private final int baseLegada;
    private final int moduloLegado;
    private final int programaLegado;

    ControladorSesion(SeguridadPortal oracle, CredencialesRsa rsa, LimiteSolicitudes limite, PermisosPortal permisos, IntentosIngreso intentos,
                      @Value("${ARTEMISA_SESION_BASE:5}") int baseLegada,
                      @Value("${ARTEMISA_SESION_MODULO:3}") int moduloLegado,
                      @Value("${ARTEMISA_SESION_PROGRAMA:23}") int programaLegado,
                      @Value("${ARTEMISA_CIFRADO_LLAVE}") int llave,
                      @Value("${ARTEMISA_CIFRADO_PREFIJO}") String prefijo) {
        this.oracle = oracle;
        this.rsa = rsa;
        this.limite = limite;
        this.permisos = permisos;
        this.intentos = intentos;
        this.baseLegada = baseLegada;
        this.moduloLegado = moduloLegado;
        this.programaLegado = programaLegado;
        this.cifrado = new CifradoLegado(llave, prefijo);
    }

    @GetMapping("/auth/llave-publica")
    Map<String, Object> llave() {
        return Map.of("rsaObligatorio", true, "llavePublica", rsa.publica());
    }

    @PostMapping("/auth/login")
    ResponseEntity<Map<String, Object>> login(@RequestBody Login solicitud, HttpServletRequest peticion) {
        limite.exigir("acceso:" + peticion.getRemoteAddr(), 5);
        String usuario;
        String clave;
        try {
            usuario = rsa.descifrar(solicitud.usuario()).trim();
            String original = rsa.descifrar(solicitud.clave());
            if (usuario.isEmpty() || usuario.length() > 50 || original.isEmpty() || original.length() > 128) {
                return invalido();
            }
            clave = cifrado.clave(original);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solicitud no válida.");
        }
        var validado = oracle.validar(usuario, clave);
        if (validado == null) return invalido(intentos.fallo(usuario));

        var perfil = oracle.perfiles(usuario).stream()
            .filter(p -> "INTERMEDIARIO".equalsIgnoreCase(p.descripcion())).findFirst().orElse(null);
        if (perfil == null) return invalido();
        if (validado.cambiarClave()) {
            intentos.reiniciar(usuario);
            return ResponseEntity.ok(Map.of("estado", "CambioClaveRequerido", "usuario", validado.codigo()));
        }
        var intermediarios = oracle.intermediarios(usuario);
        if (intermediarios.isEmpty()) return invalido();
        int minutos = validado.minutos() > 0 ? validado.minutos() : 20;
        long id = oracle.iniciar(usuario, minutos, baseLegada, moduloLegado, programaLegado, peticion.getRemoteAddr());
        if (id <= 1) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible.");
        var anterior = peticion.getSession(false);
        if (anterior != null) anterior.invalidate();
        var sesion = peticion.getSession(true);
        sesion.setMaxInactiveInterval((int) Math.min((long) minutos * 60, Integer.MAX_VALUE));
        sesion.setAttribute(ATRIBUTO, new Sesion(validado.codigo(), perfil.modulo(), id, minutos, intermediarios.get(0)));
        intentos.reiniciar(usuario);
        return ResponseEntity.ok(Map.of("estado", "Exitoso"));
    }

    private ResponseEntity<Map<String, Object>> invalido() { return invalido(false); }

    private ResponseEntity<Map<String, Object>> invalido(boolean mostrarAyuda) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(Map.of("estado", "CredencialesInvalidas", "mostrarAyuda", mostrarAyuda));
    }

    @PostMapping("/auth/cambiar-clave")
    ResponseEntity<Map<String, Object>> cambiarClave(@RequestBody Cambio solicitud, HttpServletRequest peticion) {
        limite.exigir("acceso:" + peticion.getRemoteAddr(), 5);
        try {
            String usuario = rsa.descifrar(solicitud.usuario()).trim();
            String actual = rsa.descifrar(solicitud.claveActual());
            String nueva = rsa.descifrar(solicitud.claveNueva());
            if (usuario.isEmpty() || usuario.length() > 50 || actual.isEmpty() || actual.length() > 128 ||
                nueva.length() > 128) return invalido();

            var errores = new java.util.ArrayList<String>();
            if (nueva.length() < 8) errores.add("Debe tener al menos 8 caracteres.");
            if (nueva.chars().noneMatch(Character::isUpperCase)) errores.add("Debe incluir una mayúscula.");
            if (nueva.chars().noneMatch(Character::isLowerCase)) errores.add("Debe incluir una minúscula.");
            if (nueva.chars().noneMatch(Character::isDigit)) errores.add("Debe incluir un número.");
            if (nueva.equals(actual)) errores.add("Debe ser distinta de la actual.");
            if (!errores.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("estado", "ClaveNoValida", "errores", errores));
            }

            String cifrada = cifrado.clave(actual);
            if (oracle.validar(usuario, cifrada) == null) return invalido(intentos.fallo(usuario));
            if (!oracle.cambiarClave(usuario, cifrada, cifrado.clave(nueva))) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible.");
            }
            intentos.reiniciar(usuario);
            return ResponseEntity.ok(Map.of("estado", "Exitoso"));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solicitud no válida.");
        }
    }

    @PostMapping("/auth/logout")
    ResponseEntity<Void> salir(HttpServletRequest peticion) {
        var sesion = peticion.getSession(false);
        if (sesion != null) sesion.invalidate();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sesion")
    Datos datos(HttpServletRequest peticion) {
        var s = exigir(peticion);
        return new Datos(s.usuario(), oracle.nombre(s.usuario()), s.intermediario().codigo(),
            s.intermediario().nombre(), oracle.ultimaConexion(s.usuario()), s.minutos(), permisos.consultar(s.usuario()));
    }

    @GetMapping("/sesion/intermediarios")
    Map<String, Object> intermediarios(HttpServletRequest peticion) {
        var s = exigir(peticion);
        return Map.of("actual", s.intermediario().codigo(), "opciones", oracle.intermediarios(s.usuario()));
    }

    @PostMapping("/sesion/intermediario")
    ResponseEntity<?> seleccionar(@RequestBody Seleccion seleccion, HttpServletRequest peticion) {
        var s = exigir(peticion);
        String codigo = seleccion.codigo() == null ? "" : seleccion.codigo().trim();
        var asignado = oracle.intermediarios(s.usuario()).stream()
            .filter(i -> i.codigo().equals(codigo)).findFirst();
        if (asignado.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("errors",
                Map.of("codigo", List.of("Elige un intermediario asignado a tu usuario."))));
        }
        var elegido = asignado.get();
        if (!elegido.codigo().equals(s.intermediario().codigo())) peticion.changeSessionId();
        peticion.getSession(false).setAttribute(ATRIBUTO,
            new Sesion(s.usuario(), s.modulo(), s.id(), s.minutos(), elegido));
        return ResponseEntity.ok(elegido);
    }

    @GetMapping("/menu")
    List<SeguridadPortal.Opcion> menu(HttpServletRequest peticion) {
        var s = exigir(peticion);
        return oracle.menu(s.usuario(), s.modulo());
    }

    Sesion exigir(HttpServletRequest peticion) {
        HttpSession sesion = peticion.getSession(false);
        if (sesion != null && sesion.getAttribute(ATRIBUTO) instanceof Sesion s) {
            if (oracle.actualizar(s.id())) return s;
            sesion.invalidate();
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
}
