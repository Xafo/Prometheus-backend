package hn.ficohsa.artemisa.cotizador.aplicacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Year;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record RiesgosCotizacion(Repositorio repositorio, CatalogosCotizador catalogos) {
    private static final BigDecimal MAXIMO = new BigDecimal("999999999999");

    public record Cobertura(int certificado, String codigo, String descripcion, String moneda, BigDecimal sumaAsegurada,
                           BigDecimal tasa, BigDecimal prima, String porcDeducible, String porcCoaseguro,
                           BigDecimal deducible, BigDecimal deducibleMinimo, BigDecimal deducibleMaximo) {}

    public record Ubicacion(long id, String pais, String departamento, String ciudad, String municipio,
                           String zonaSismica, String colonia, String calle, String edificio, String numero,
                           String apartamento, String sector, String manzana, String lote, String complemento,
                           BigDecimal porcSumaAsegurada) {}

    public record Coordenadas(BigDecimal latitud, BigDecimal longitud) {}
    public record Grados(String hemisferio, int grados, int minutos, BigDecimal segundos) {
        public static Grados convertir(BigDecimal valor, String positivo, String negativo) {
            if (valor == null) return new Grados("", 0, 0, BigDecimal.ZERO);
            var segundos = valor.abs().multiply(BigDecimal.valueOf(3600)).setScale(2, RoundingMode.HALF_EVEN);
            int grados = segundos.divideToIntegralValue(BigDecimal.valueOf(3600)).intValueExact();
            segundos = segundos.remainder(BigDecimal.valueOf(3600));
            int minutos = segundos.divideToIntegralValue(BigDecimal.valueOf(60)).intValueExact();
            return new Grados(valor.signum() >= 0 ? positivo : negativo, grados, minutos, segundos.remainder(BigDecimal.valueOf(60)));
        }
    }

    public record NuevaUbicacion(String pais, String departamento, String ciudad, String municipio, String zonaSismica,
                                 String colonia, String calle, String edificio, String numero, String apartamento,
                                 String sector, String manzana, String lote, String complemento, Coordenadas coordenadas) {}

    public record Item(long id, String tipo, String nombre, String descripcion, BigDecimal valor) {}
    public record NuevoItem(String grupo, String nombre, BigDecimal valor) {}
    public record Equipo(long id, String marca, String modelo, String anio, String serie, String sumaAsegurada, String tipo) {}
    public record NuevoEquipo(String marca, String modelo, String anio, String serie, BigDecimal sumaAsegurada, String tipo) {}

    public interface Repositorio {
        List<Integer> certificados(long idepol);
        void copiarCertificado(long idepol, int cert);
        List<Cobertura> coberturas(long idepol, int cert);
        List<Ubicacion> ubicaciones(long idepol, int cert);
        void guardarUbicacion(long idepol, int cert, NuevaUbicacion riesgo, Grados latitud, Grados longitud);
        void borrarUbicaciones(long idepol, int cert);
        List<Item> inventario(long idepol, int cert);
        void guardarItem(long idepol, int cert, NuevoItem item, String descripcion);
        void borrarItem(long idepol, int cert, Item item);
        List<Equipo> equipos(long idepol, int cert);
        void guardarEquipo(long idepol, int cert, NuevoEquipo equipo);
        void borrarEquipo(long idepol, int cert, long id);
    }

    public List<Ubicacion> guardarUbicacion(long id, int cert, NuevaUbicacion s) {
        var errores = new LinkedHashMap<String, List<String>>();
        if (s.pais() == null || !s.pais().matches("[A-Za-z0-9]{1,20}")) error(errores, "pais", "Elige el país.");
        obligatorio(errores, "departamento", s.departamento(), 10);
        maximo(errores, "ciudad", s.ciudad(), 20);
        maximo(errores, "municipio", s.municipio(), 20);
        maximo(errores, "zonaSismica", s.zonaSismica(), 20);
        maximo(errores, "colonia", s.colonia(), 20);
        maximo(errores, "calle", s.calle(), 100);
        maximo(errores, "edificio", s.edificio(), 100);
        maximo(errores, "numero", s.numero(), 100);
        maximo(errores, "apartamento", s.apartamento(), 100);
        maximo(errores, "sector", s.sector(), 100);
        maximo(errores, "manzana", s.manzana(), 100);
        maximo(errores, "lote", s.lote(), 100);
        maximo(errores, "complemento", s.complemento(), 100);
        var coord = s.coordenadas();
        if (coord != null && (!magnitud(coord.latitud(), 90) || !magnitud(coord.longitud(), 180))) {
            error(errores, "coordenadas", "Latitud entre -90 y 90, longitud entre -180 y 180.");
        }
        validar(errores);
        repositorio.guardarUbicacion(id, cert, s, Grados.convertir(coord == null ? null : coord.latitud(), "N", "S"),
            Grados.convertir(coord == null ? null : coord.longitud(), "E", "W"));
        return repositorio.ubicaciones(id, cert);
    }

    public List<Item> guardarItem(long id, int cert, ClavePlan plan, NuevoItem s) {
        var errores = new LinkedHashMap<String, List<String>>();
        obligatorio(errores, "nombre", s.nombre(), 100);
        importe(errores, "valor", s.valor());
        var grupo = catalogos.tiposInventario(plan).stream().filter(c -> Objects.equals(c.codigo(), s.grupo())).findFirst();
        if (grupo.isEmpty()) error(errores, "grupo", "Elige un grupo de la lista.");
        validar(errores);
        repositorio.guardarItem(id, cert, s, grupo.orElseThrow().descripcion());
        return repositorio.inventario(id, cert);
    }

    public List<Item> borrarItem(long id, int cert, long item) {
        var fila = repositorio.inventario(id, cert).stream().filter(r -> r.id() == item).findFirst()
            .orElseThrow(() -> new CrearCotizacion.Rechazo(404, "No se encontró el artículo."));
        repositorio.borrarItem(id, cert, fila);
        return repositorio.inventario(id, cert);
    }

    public List<Equipo> guardarEquipo(long id, int cert, NuevoEquipo s) {
        var errores = new LinkedHashMap<String, List<String>>();
        obligatorio(errores, "marca", s.marca(), 50);
        obligatorio(errores, "modelo", s.modelo(), 50);
        obligatorio(errores, "serie", s.serie(), 50);
        importe(errores, "sumaAsegurada", s.sumaAsegurada());
        var anio = Objects.toString(s.anio(), "").trim();
        if (!anio.matches("[0-9]{4}") || Integer.parseInt(anio) < 1900 ||
            Integer.parseInt(anio) > Year.now(ZoneId.of("America/Tegucigalpa")).getValue() + 1) {
            error(errores, "anio", "Año no válido.");
        }
        if (catalogos.tiposEquipo().stream().noneMatch(c -> Objects.equals(c.codigo(), s.tipo()))) {
            error(errores, "tipo", "Elige un tipo de equipo de la lista.");
        }
        validar(errores);
        repositorio.guardarEquipo(id, cert,
            new NuevoEquipo(s.marca().trim(), s.modelo().trim(), anio, s.serie().trim(), s.sumaAsegurada(), s.tipo()));
        return repositorio.equipos(id, cert);
    }

    public List<Equipo> borrarEquipo(long id, int cert, long equipo) {
        if (repositorio.equipos(id, cert).stream().noneMatch(e -> e.id() == equipo)) {
            throw new CrearCotizacion.Rechazo(404, "No se encontró el equipo.");
        }
        repositorio.borrarEquipo(id, cert, equipo);
        return repositorio.equipos(id, cert);
    }

    private static boolean magnitud(BigDecimal v, long maximo) {
        return v != null && v.abs().compareTo(BigDecimal.valueOf(maximo)) <= 0;
    }

    private static void importe(Map<String, List<String>> errores, String campo, BigDecimal valor) {
        if (valor == null || valor.signum() <= 0 || valor.compareTo(MAXIMO) > 0) error(errores, campo, "Indica un importe válido.");
    }

    private static void obligatorio(Map<String, List<String>> errores, String campo, String texto, int limite) {
        if (texto == null || texto.isBlank() || texto.length() > limite) error(errores, campo, "Completa este campo.");
    }

    private static void maximo(Map<String, List<String>> errores, String campo, String texto, int limite) {
        if (texto != null && texto.length() > limite) error(errores, campo, "Máximo " + limite + " caracteres.");
    }

    private static void error(Map<String, List<String>> errores, String campo, String mensaje) {
        errores.put(campo, List.of(mensaje));
    }

    private static void validar(Map<String, List<String>> errores) {
        if (!errores.isEmpty()) throw new CrearCotizacion.Rechazo(errores);
    }
}
