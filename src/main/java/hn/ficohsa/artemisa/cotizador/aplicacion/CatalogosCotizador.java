package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.util.List;

public interface CatalogosCotizador {
    record Opcion(String codigo, String descripcion) {}
    record PlanAsignado(String clave, String descripcion, String usuario) {}

    List<Opcion> areas();
    List<PlanAsignado> planes(String area, String usuario);
    List<Opcion> monedas(String producto);
    List<Opcion> sucursales();
    List<Opcion> puntosServicio(String intermediario);
    Boolean vigente(ClavePlan plan);
    List<Opcion> departamentos(String pais);
    List<Opcion> ciudades(String pais, String departamento);
    List<Opcion> municipios(String pais, String departamento, String ciudad);
    List<Opcion> zonas(String pais, String departamento, String ciudad, String municipio);
    List<Opcion> zonasSismicas(String pais, String departamento, String ciudad);
    List<Opcion> tiposInventario(ClavePlan plan);
    List<Opcion> tiposEquipo();
}
