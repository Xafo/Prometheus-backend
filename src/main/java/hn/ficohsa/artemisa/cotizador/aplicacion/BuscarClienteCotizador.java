package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.util.Optional;

public record BuscarClienteCotizador(ClientesCotizador clientes) {
    public Optional<ClientesCotizador.Cliente> ejecutar(String identidad) {
        String limpia = identidad == null ? "" : identidad.trim();
        if (!limpia.matches("[0-9]{13}")) {
            throw new IllegalArgumentException("La identidad debe tener exactamente 13 dígitos.");
        }
        int departamento = Integer.parseInt(limpia.substring(0, 2));
        if (departamento < 1 || departamento > 18) {
            throw new IllegalArgumentException("Los dos primeros dígitos de la identidad deben estar entre 01 y 18.");
        }
        if (limpia.chars().allMatch(digito -> digito == limpia.charAt(0))) {
            throw new IllegalArgumentException("La identidad no puede tener todos los dígitos iguales.");
        }
        return clientes.buscar(limpia);
    }
}
