package hn.ficohsa.artemisa;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
final class LimiteSolicitudes {
    private final Cache<String, AtomicInteger> ventanas = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(1)).maximumSize(50_000).build();

    void exigir(String clave, int maximo) {
        if (ventanas.get(clave, ignorada -> new AtomicInteger()).incrementAndGet() > maximo) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        }
    }
}
