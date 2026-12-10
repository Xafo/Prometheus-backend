package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public record DatosParticulares(Repositorio repositorio) {
    public record Campo(String id, String etiqueta, String tipo, int longitud, int decimales,
                        List<String> dependientes, String valor) {}
    public record Formulario(int certificado, boolean existe, List<Campo> campos,
                             Map<String, List<CatalogosCotizador.Opcion>> listas) {}

    public interface Emision { DatosParticulares paraEmision(boolean colectiva); }

    public interface Repositorio {
        List<Campo> campos(long cotizacion, Integer certificado);
        Map<String, List<CatalogosCotizador.Opcion>> listas(long cotizacion, int certificado,
            List<String> campos, Map<String, String> valores);
        boolean guardar(long cotizacion, int certificado, String valores);
    }

    public static boolean campoValido(String id) { return id != null && id.matches("CAMPO[0-9]{1,3}"); }

    public Formulario formulario(long id, int certificado, boolean existe) {
        var campos = repositorio.campos(id, existe ? certificado : null);
        Map<String, String> valores = new LinkedHashMap<>();
        campos.forEach(c -> { if (c.valor() != null && !c.valor().isBlank()) valores.put(c.id(), c.valor()); });
        var listas = campos.stream().filter(c -> "lista".equals(c.tipo())).filter(c -> campos.stream()
            .noneMatch(padre -> padre.dependientes().contains(c.id()) && !valores.containsKey(padre.id())))
            .map(Campo::id).toList();
        return new Formulario(certificado, existe, campos, repositorio.listas(id, certificado, listas, valores));
    }

    public Map<String, List<CatalogosCotizador.Opcion>> listas(long id, int cert, List<String> ids, Map<String, String> valores) {
        if (ids == null || ids.isEmpty() || ids.size() > 50 || ids.stream().anyMatch(c -> c == null || !campoValido(c.toUpperCase(Locale.ROOT)))) {
            throw new IllegalArgumentException("Campos no válidos.");
        }
        return repositorio.listas(id, cert, ids.stream().map(c -> c.toUpperCase(Locale.ROOT)).distinct().toList(), limpiar(valores));
    }

    public Formulario guardar(long id, int cert, boolean existe, Map<String, String> entrada) {
        var recibidos = limpiar(entrada);
        var campos = repositorio.campos(id, existe ? cert : null);
        if (campos.isEmpty()) throw new CrearCotizacion.Rechazo(409, "La cotización no tiene campos configurados.");
        var errores = new LinkedHashMap<String, List<String>>();
        for (var nombre : recibidos.keySet()) {
            if (campos.stream().noneMatch(c -> c.id().equals(nombre))) errores.put(nombre, List.of("Campo no reconocido."));
        }
        var valores = new LinkedHashMap<String, String>();
        for (var campo : campos) {
            String valor = recibidos.getOrDefault(campo.id(), "");
            try {
                if (valor.isBlank() && !"CAMPO29".equals(campo.id())) throw new IllegalArgumentException("Este campo es obligatorio.");
                if (!valor.isBlank()) valores.put(campo.id(), validar(campo, valor));
            } catch (IllegalArgumentException error) {
                errores.put(campo.id(), List.of(error.getMessage()));
            }
        }
        var ids = campos.stream().filter(c -> "lista".equals(c.tipo()) && valores.containsKey(c.id())).map(Campo::id).toList();
        if (errores.isEmpty()) repositorio.listas(id, cert, ids, valores).forEach((campo, opciones) -> {
            if (opciones.stream().noneMatch(o -> valores.get(campo).equals(o.codigo()))) {
                errores.put(campo, List.of("Elige una opción de la lista."));
            }
        });
        if (!errores.isEmpty()) throw new CrearCotizacion.Rechazo(errores);
        var cadena = new StringBuilder(";");
        new TreeMap<>(valores).forEach((k, v) -> cadena.append(k).append('|').append(v).append(';'));
        if (!repositorio.guardar(id, cert, cadena.toString())) {
            throw new CrearCotizacion.Rechazo(422, "Oracle no pudo guardar los datos particulares.");
        }
        return formulario(id, cert, true);
    }

    private static Map<String, String> limpiar(Map<String, String> entrada) {
        if (entrada == null) return Map.of();
        if (entrada.size() > 200) throw new IllegalArgumentException("Valores no válidos.");
        var valores = new LinkedHashMap<String, String>();
        entrada.forEach((id, valor) -> {
            var nombre = id.toUpperCase(Locale.ROOT);
            String limpio = valor == null ? "" : valor.trim();
            if (!campoValido(nombre) || limpio.length() > 300) {
                throw new IllegalArgumentException("Valores no válidos.");
            }
            valores.put(nombre, limpio);
        });
        return valores;
    }

    private static String validar(Campo campo, String valor) {
        if (valor.indexOf(';') >= 0 || valor.indexOf('|') >= 0 || valor.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Contiene caracteres no permitidos.");
        }
        return switch (campo.tipo()) {
            case "fecha" -> {
                try {
                    if (!valor.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException("Fecha no válida.");
                    var fecha = LocalDate.parse(valor);
                    if (fecha.getYear() < 1900) throw new IllegalArgumentException("Fecha no válida.");
                    yield fecha.format(DateTimeFormatter.ofPattern("dd/MM/uuuu"));
                } catch (java.time.format.DateTimeParseException error) {
                    throw new IllegalArgumentException("Fecha no válida.");
                }
            }
            case "numero" -> {
                if (!valor.matches("[+-]?[0-9]+(?:\\.[0-9]+)?")) throw new IllegalArgumentException("Número no válido.");
                var partes = valor.replaceFirst("^[+-]", "").split("\\.");
                if (partes[0].length() > Math.max(1, campo.longitud()) ||
                    (partes.length > 1 && partes[1].length() > campo.decimales())) {
                    throw new IllegalArgumentException("Número fuera del formato permitido.");
                }
                yield valor.replaceFirst("^\\+", "");
            }
            case "lista" -> {
                if (valor.length() > 200) throw new IllegalArgumentException("Valor no válido.");
                yield valor;
            }
            default -> {
                if (valor.length() > Math.max(1, campo.longitud())) {
                    throw new IllegalArgumentException("Texto demasiado largo.");
                }
                yield valor.toUpperCase(Locale.ROOT);
            }
        };
    }
}
