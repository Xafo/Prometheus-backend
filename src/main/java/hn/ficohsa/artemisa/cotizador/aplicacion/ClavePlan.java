package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.util.Locale;
import java.util.Optional;

public record ClavePlan(String producto, String plan, String revision, String moneda) {
    public static Optional<ClavePlan> leer(String valor) {
        if (valor == null) return Optional.empty();
        String[] partes = valor.trim().split("-", -1);
        if (partes.length < 3 || partes.length > 4) return Optional.empty();
        for (String parte : partes) {
            if (!parte.matches("[\\p{L}\\p{N}]{1,20}")) return Optional.empty();
        }
        return Optional.of(new ClavePlan(partes[0].toUpperCase(Locale.ROOT), partes[1], partes[2],
            partes.length == 4 ? partes[3].toUpperCase(Locale.ROOT) : null));
    }

    public String texto() {
        String base = String.join("-", producto, plan, revision);
        return moneda == null ? base : base + "-" + moneda;
    }
}
