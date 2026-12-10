package hn.ficohsa.artemisa.emisor.aplicacion;

import java.util.Optional;

public interface ClientesEmision {
    enum Cumplimiento { LIBRE, PEP, BLOQUEADO }
    record Cliente(String codigo, String nombre, String identidad, String tipoPersona) {}

    Cumplimiento verificarCumplimiento(String documento);
    Optional<Cliente> buscar(String documento);
    Optional<String> estado(String codigo);
}
