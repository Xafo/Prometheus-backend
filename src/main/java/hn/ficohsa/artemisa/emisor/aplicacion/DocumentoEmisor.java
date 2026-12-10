package hn.ficohsa.artemisa.emisor.aplicacion;

import java.util.Locale;
import java.util.Optional;

final class DocumentoEmisor {
    private DocumentoEmisor() {}

    static Optional<String> normalizar(String tipo, String valor) {
        String limpio = (valor == null ? "" : valor).replaceAll("(?U)[\\s-]", "").toUpperCase(Locale.ROOT);
        String patron = switch (tipo == null ? "" : tipo.toLowerCase(Locale.ROOT)) {
            case "identidad" -> "[0-9]{13}";
            case "rtn" -> "[0-9]{14}";
            case "extranjero" -> "[A-Z0-9]{5,20}";
            default -> "(?!)";
        };
        return limpio.matches(patron) ? Optional.of(limpio) : Optional.empty();
    }
}
