package hn.ficohsa.artemisa;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
final class IntentosIngreso {
    private final SeguridadPortal seguridad;
    private final Cache<String, AtomicInteger> conteo = Caffeine.newBuilder()
        .expireAfterAccess(Duration.ofMinutes(15)).maximumSize(50_000).build();

    IntentosIngreso(SeguridadPortal seguridad) { this.seguridad = seguridad; }

    boolean fallo(String usuario) {
        var clave = usuario.toUpperCase(Locale.ROOT);
        var contador = conteo.get(clave, k -> new AtomicInteger());
        int n = contador.incrementAndGet();
        if (n == 6) {
            seguridad.deshabilitar(usuario);
            conteo.invalidate(clave);
        }
        return n >= 3;
    }

    void reiniciar(String usuario) { conteo.invalidate(usuario.toUpperCase(Locale.ROOT)); }
}
