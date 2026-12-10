package hn.ficohsa.artemisa;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import hn.ficohsa.artemisa.publico.aplicacion.CotizarPublico;
import hn.ficohsa.artemisa.publico.aplicacion.MantenerCotizadorPublico;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
final class ConfiguracionCotizadorPublicoJson implements MantenerCotizadorPublico.Almacen {
    private final ObjectMapper json;
    private final Path carpeta;
    private final Path archivo;

    ConfiguracionCotizadorPublicoJson(ObjectMapper json,
        @Value("${ARTEMISA_COTIZADOR_PUBLICO_CARPETA:datos/cotizador-publico}") String carpeta) {
        this.json = json.copy().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.carpeta = Path.of(carpeta).toAbsolutePath().normalize();
        this.archivo = this.carpeta.resolve("configuracion-prometheus.json");
    }

    @Override
    public synchronized CotizarPublico.Datos leer() {
        try {
            if (Files.isRegularFile(archivo)) return json.readValue(archivo.toFile(), CotizarPublico.Datos.class);
            var pendiente = carpeta.resolve("cambio-pendiente.json");
            if (Files.isRegularFile(pendiente)) return json.readValue(pendiente.toFile(), CotizarPublico.Datos.class);
            var rutaCatalogo = carpeta.resolve("catalogo.json");
            if (!Files.exists(rutaCatalogo)) {
                try (var semilla = getClass().getResourceAsStream("/cotizador-publico-inicial.json")) {
                    if (semilla == null) throw new IOException("No se encontró la configuración inicial.");
                    return json.readValue(semilla, CotizarPublico.Datos.class);
                }
            }
            var catalogo = json.readValue(rutaCatalogo.toFile(), CotizarPublico.Catalogo.class);
            var planes = new ArrayList<CotizarPublico.Plan>();
            var directorioPlanes = carpeta.resolve("planes");
            if (Files.isDirectory(directorioPlanes)) {
                try (var archivos = Files.newDirectoryStream(directorioPlanes, "*.json")) {
                    for (Path ruta : archivos) {
                        if (Files.isRegularFile(ruta)) planes.add(json.readValue(ruta.toFile(), CotizarPublico.Plan.class));
                    }
                }
            }
            return new CotizarPublico.Datos(catalogo, List.copyOf(planes));
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo cargar la configuración del Cotizador Público.", e);
        }
    }

    @Override
    public synchronized <T> T modificar(Function<CotizarPublico.Datos, T> cambio) {
        var datos = leer();
        var origen = datos.catalogo();
        var catalogo = new CotizarPublico.Catalogo(copia(origen.campos()), copia(origen.listas()), copia(origen.agrupadores()));
        var nuevo = new CotizarPublico.Datos(catalogo, copia(datos.planes()));
        T resultado = cambio.apply(nuevo);
        try {
            Files.createDirectories(carpeta);
            var temporal = Files.createTempFile(carpeta, "cotizador-", ".tmp");
            try {
                json.writerWithDefaultPrettyPrinter().writeValue(temporal.toFile(), nuevo);
                Files.move(temporal, archivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporal);
            }
            return resultado;
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar la configuración del Cotizador Público.", e);
        }
    }

    private static <T> List<T> copia(List<T> origen) {
        return origen == null ? new ArrayList<>() : new ArrayList<>(origen);
    }
}
