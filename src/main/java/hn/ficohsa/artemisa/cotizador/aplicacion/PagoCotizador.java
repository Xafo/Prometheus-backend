package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.util.List;

public interface PagoCotizador {
    record Forma(String codigo, String nombre, int giros) {}

    List<Forma> formas(long idepol);
    void tarificar(long idepol, String codigo);
}
