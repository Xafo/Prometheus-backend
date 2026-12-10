package hn.ficohsa.artemisa.bandeja.aplicacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public record ConsultarBandeja(Repositorio repositorio) {
    public enum Orden { FECHAINGRESO, IDEPOL, CLIENTE, PRIMATOTAL, PLAN }

    public record Cotizacion(long idepol, LocalDateTime fechaIngreso, String codProd, String codPlan,
        String revPlan, String plan, String cliente, String documento, String moneda, String codMoneda,
        BigDecimal primaNeta, BigDecimal gastosEmision, BigDecimal recargos, BigDecimal impuesto,
        BigDecimal primaTotal, String etapa, long gestion, String agente, String codInter, String sucursal,
        String puntoServicio, String descPuntoServicio, String telefono, String celular, String email,
        String direccion, String usuarioCreador, String usuarioMod, LocalDateTime fechaMod, String area,
        String formaPago, BigDecimal primeraCuota, int cuotasRestantes, BigDecimal montoCuota) {}
    public record Rango(LocalDate desde, LocalDate hasta) {}
    public record Filtros(Rango rango, String codProd, String codPlan, String puntoServicio, String texto,
                          int pagina, int tamano, Orden orden, boolean descendente) {}
    public record Pagina(List<Cotizacion> elementos, long total, int pagina, int tamano) {}
    public record Plan(String codProd, String codPlan, String plan) {}
    public record Punto(String codigo, String descripcion) {}
    public record Opciones(List<Plan> planes, List<Punto> puntosServicio) {}

    public interface Repositorio {
        Pagina listar(String usuario, Filtros filtros);
        Opciones opciones(String usuario, Rango rango);
        Optional<Cotizacion> obtener(String usuario, long idepol);
    }

    public List<Cotizacion> exportar(String usuario, Filtros f) {
        final int limite = 5000;
        var pagina = listar(usuario, new Filtros(f.rango(), f.codProd(), f.codPlan(), f.puntoServicio(),
            f.texto(), 1, limite, f.orden(), f.descendente()));
        if (pagina.total() > limite) throw new IllegalArgumentException("Hay " + pagina.total()
            + " cotizaciones. Reduce el rango o agrega filtros para exportar hasta " + limite + ".");
        return pagina.elementos();
    }

    public Pagina listar(String usuario, Filtros filtros) {
        return repositorio.listar(usuario, filtros);
    }

    public Opciones opciones(String usuario, Rango rango) {
        return repositorio.opciones(usuario, rango);
    }

    public Optional<Cotizacion> obtener(String usuario, long idepol) {
        return repositorio.obtener(usuario, idepol);
    }

    public Rango rango(LocalDate desde, LocalDate hasta) {
        LocalDate fin = hasta == null ? LocalDate.now(ZoneId.of("America/Tegucigalpa")) : hasta;
        LocalDate inicio = desde == null ? fin.minusDays(29) : desde;
        if (inicio.isAfter(fin)) throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final.");
        if (ChronoUnit.DAYS.between(inicio, fin) > 366) throw new IllegalArgumentException("El rango máximo es de 12 meses.");
        return new Rango(inicio, fin);
    }

    public Filtros filtros(Rango rango, String producto, String plan, String punto, String texto,
                            int pagina, int tamano, String orden, String dir) {
        if (pagina < 1 || !List.of(10, 25, 50, 100).contains(tamano)) {
            throw new IllegalArgumentException("Paginación no válida.");
        }
        Orden campo;
        try { campo = Orden.valueOf(orden.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Orden no válido."); }
        return new Filtros(rango, acotar(producto, 20), acotar(plan, 20), acotar(punto, 20),
            acotar(texto, 100), pagina, tamano, campo, !"asc".equalsIgnoreCase(dir));
    }

    private static String acotar(String valor, int maximo) {
        if (valor == null || valor.isBlank()) return null;
        String limpio = valor.trim();
        if (limpio.length() > maximo) throw new IllegalArgumentException("Filtro demasiado largo.");
        return limpio;
    }
}
