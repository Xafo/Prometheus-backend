package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.util.Optional;

public interface ClientesCotizador {
    String CODIGO_GENERICO = "00000001323193";

    record Cliente(String codCli, String nombre, String telefono, String celular, String email,
                   String direccion, boolean bloqueado, boolean esGenerico) {}

    Optional<Cliente> buscar(String identidad);
}
