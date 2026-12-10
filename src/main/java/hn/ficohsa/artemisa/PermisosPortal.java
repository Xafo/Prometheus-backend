package hn.ficohsa.artemisa;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
final class PermisosPortal {
    private static final String ADMINISTRAR = "cotizador-publico.administrar";
    private final Set<String> administradores;

    PermisosPortal(@Value("${ARTEMISA_COTIZADOR_PUBLICO_ADMINISTRADORES:}") String configuracion) {
        administradores = Arrays.stream(configuracion.split(",")).map(PermisosPortal::normalizar)
            .filter(s -> !s.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    boolean administraCotizadorPublico(String usuario) { return administradores.contains(normalizar(usuario)); }

    List<String> consultar(String usuario) {
        return administraCotizadorPublico(usuario) ? List.of(ADMINISTRAR) : List.of();
    }

    private static String normalizar(String usuario) { return usuario.trim().toLowerCase(Locale.ROOT); }
}
