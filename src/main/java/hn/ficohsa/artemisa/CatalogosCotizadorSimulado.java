package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.ClavePlan;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("simulado")
final class CatalogosCotizadorSimulado implements CatalogosCotizador {
    @Override public List<Opcion> areas() { return List.of(new Opcion("0001", "Generales")); }

    @Override
    public List<PlanAsignado> planes(String area, String usuario) {
        return "0001".equals(area) ? List.of(new PlanAsignado("AU01-001-001", "Autos", usuario),
            new PlanAsignado("RTEC-001-001", "Riesgo técnico", usuario)) : List.of();
    }

    @Override public List<Opcion> monedas(String producto) { return List.of(new Opcion("L", "Lempiras"), new Opcion("US", "Dólares")); }
    @Override public List<Opcion> sucursales() { return List.of(new Opcion("001", "Tegucigalpa"), new Opcion("002", "San Pedro Sula"), new Opcion("003", "Prueba de rechazo")); }
    @Override public List<Opcion> puntosServicio(String intermediario) { return List.of(new Opcion("100", "Punto de prueba")); }
    @Override public Boolean vigente(ClavePlan plan) { return true; }
    @Override public List<Opcion> departamentos(String pais) { return List.of(new Opcion("08", "Francisco Morazán")); }
    @Override public List<Opcion> ciudades(String pais, String depto) { return List.of(new Opcion("01", "Distrito Central")); }
    @Override public List<Opcion> municipios(String pais, String depto, String ciudad) { return List.of(new Opcion("01", "Distrito Central")); }
    @Override public List<Opcion> zonas(String pais, String depto, String ciudad, String municipio) { return List.of(new Opcion("01", "Centro")); }
    @Override public List<Opcion> zonasSismicas(String pais, String depto, String ciudad) { return List.of(new Opcion("1", "Zona 1")); }
    @Override public List<Opcion> tiposInventario(ClavePlan plan) { return List.of(new Opcion("1", "Inventario general")); }
    @Override public List<Opcion> tiposEquipo() { return List.of(new Opcion("1", "Equipo electrónico")); }
}
