package hn.ficohsa.artemisa;

import hn.ficohsa.artemisa.bandeja.aplicacion.ConsultarBandeja.*;
import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import hn.ficohsa.artemisa.cotizador.aplicacion.CrearCotizacion;
import hn.ficohsa.artemisa.cotizador.aplicacion.DatosParticulares;
import hn.ficohsa.artemisa.cotizador.aplicacion.DatosParticulares.Campo;
import hn.ficohsa.artemisa.cotizador.aplicacion.PagoCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.RiesgosCotizacion;
import hn.ficohsa.artemisa.cotizador.aplicacion.RiesgosCotizacion.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("simulado")
final class CotizacionesSimuladas implements hn.ficohsa.artemisa.bandeja.aplicacion.ConsultarBandeja.Repositorio,
    CrearCotizacion.Escritura, DatosParticulares.Repositorio, DatosParticulares.Emision, RiesgosCotizacion.Repositorio, PagoCotizador {
    private static final ZoneId HONDURAS = ZoneId.of("America/Tegucigalpa");
    private final AtomicLong secuencia = new AtomicLong(270000);
    private final Map<Long, Cotizacion> cotizaciones = new HashMap<>();
    private final Map<Certificado, Riesgo> datos = new HashMap<>();

    private record Certificado(long idepol, int numero) {}

    private static final class Riesgo {
        final Map<String, String> campos = new HashMap<>();
        final List<Ubicacion> ubicaciones = new ArrayList<>();
        final List<Item> inventario = new ArrayList<>();
        final List<Equipo> equipos = new ArrayList<>();
    }

    @Override
    public synchronized long guardar(CrearCotizacion.Registro r) {
        long id = secuencia.incrementAndGet();
        var s = r.datos();
        var v = BigDecimal.ZERO;
        var plan = r.plan();
        cotizaciones.put(id, new Cotizacion(id, LocalDateTime.now(HONDURAS), plan.producto(), plan.plan(), plan.revision(),
            r.plan().producto().equals("AU01") ? "Autos" : "Riesgo técnico", s.nombre(), s.identidad(), s.moneda(), s.moneda(),
            v, v, v, v, v, "En trámite", 0, "Intermediario de prueba", r.intermediario(), s.sucursal(),
            s.puntoServicio(), "Punto de prueba", s.telefono(), s.celular(), s.email(), s.direccion(),
            r.usuario(), "", null, "0001", "", v, 0, v));
        return id;
    }

    @Override
    public synchronized Pagina listar(String usuario, Filtros f) {
        Predicate<Cotizacion> filtros = c -> coincide(f.codProd(), c.codProd()) && coincide(f.codPlan(), c.codPlan())
            && coincide(f.puntoServicio(), c.puntoServicio()) && contiene(f.texto(), c);
        Comparator<Cotizacion> orden = switch (f.orden()) {
            case FECHAINGRESO -> Comparator.comparing(Cotizacion::fechaIngreso);
            case IDEPOL -> Comparator.comparingLong(Cotizacion::idepol);
            case CLIENTE -> Comparator.comparing(Cotizacion::cliente, String.CASE_INSENSITIVE_ORDER);
            case PRIMATOTAL -> Comparator.comparing(Cotizacion::primaTotal);
            case PLAN -> Comparator.comparing(Cotizacion::codPlan);
        };
        var filas = enRango(usuario, f.rango()).stream().filter(filtros)
            .sorted((f.descendente() ? orden.reversed() : orden).thenComparingLong(c -> -c.idepol())).toList();
        var pagina = filas.stream().skip((f.pagina() - 1L) * f.tamano()).limit(f.tamano()).toList();
        return new Pagina(pagina, filas.size(), f.pagina(), f.tamano());
    }

    @Override
    public synchronized Opciones opciones(String usuario, Rango rango) {
        var filas = enRango(usuario, rango);
        return new Opciones(filas.stream().map(c -> new Plan(c.codProd(), c.codPlan(), c.plan())).distinct().toList(),
            filas.stream().map(c -> new Punto(c.puntoServicio(), c.descPuntoServicio())).distinct().toList());
    }

    @Override
    public synchronized Optional<Cotizacion> obtener(String usuario, long id) {
        return Optional.ofNullable(cotizaciones.get(id)).filter(c -> usuario.equals(c.usuarioCreador()));
    }

    private List<Cotizacion> enRango(String usuario, Rango rango) {
        return cotizaciones.values().stream().filter(c -> usuario.equals(c.usuarioCreador()))
            .filter(c -> !c.fechaIngreso().toLocalDate().isBefore(rango.desde()) && !c.fechaIngreso().toLocalDate().isAfter(rango.hasta())).toList();
    }

    private static boolean coincide(String filtro, String valor) { return filtro == null || filtro.equals(valor); }
    private static boolean contiene(String texto, Cotizacion c) {
        if (texto == null) return true;
        var t = texto.toUpperCase(Locale.ROOT);
        return c.cliente().toUpperCase(Locale.ROOT).contains(t) || c.documento().contains(t) || Long.toString(c.idepol()).contains(t);
    }

    @Override
    public DatosParticulares paraEmision(boolean colectiva) { return new DatosParticulares(this); }

    @Override
    public synchronized List<Campo> campos(long id, Integer cert) {
        var r = cert == null ? null : datos.get(new Certificado(id, cert));
        var valores = r == null ? Map.<String, String>of() : r.campos;
        var fecha = valores.get("CAMPO3");
        return List.of(new Campo("CAMPO1", "Descripción del riesgo", "texto", 60, 0, List.of(), valores.get("CAMPO1")),
            new Campo("CAMPO2", "Suma asegurada", "numero", 12, 2, List.of(), valores.get("CAMPO2")),
            new Campo("CAMPO3", "Fecha", "fecha", 10, 0, List.of(), fecha),
            new Campo("CAMPO4", "Uso", "lista", 20, 0, List.of("CAMPO5"), valores.get("CAMPO4")),
            new Campo("CAMPO5", "Categoría", "lista", 20, 0, List.of(), valores.get("CAMPO5")));
    }

    @Override
    public Map<String, List<Opcion>> listas(long id, int cert, List<String> campos, Map<String, String> valores) {
        var opciones = new LinkedHashMap<String, List<Opcion>>();
        for (var campo : campos) {
            opciones.put(campo, switch (campo) {
                case "CAMPO4" -> List.of(new Opcion("P", "Particular"), new Opcion("C", "Comercial"));
                case "CAMPO5" -> switch (valores.getOrDefault("CAMPO4", "")) {
                    case "P" -> List.of(new Opcion("A", "Categoría particular"));
                    case "C" -> List.of(new Opcion("B", "Categoría comercial"));
                    default -> List.of();
                };
                default -> throw new CrearCotizacion.Rechazo(404, "No encontramos la lista.");
            });
        }
        return opciones;
    }

    @Override
    public synchronized boolean guardar(long id, int cert, String serializado) {
        if (serializado.contains(";CAMPO1|EXCEDE;")) return false;
        var r = riesgo(id, cert);
        r.campos.clear();
        for (String par : serializado.split(";")) {
            var partes = par.split("\\|", 2);
            if (partes.length == 2) r.campos.put(partes[0], partes[1]);
        }
        return true;
    }

    @Override
    public synchronized List<Integer> certificados(long id) {
        return datos.keySet().stream().filter(c -> c.idepol() == id).map(Certificado::numero).sorted().toList();
    }

    @Override
    public synchronized void copiarCertificado(long id, int cert) {
        var origen = certificados(id).stream().findFirst().orElseThrow();
        riesgo(id, cert).campos.putAll(riesgo(id, origen).campos);
    }

    @Override
    public synchronized List<Cobertura> coberturas(long id, int cert) {
        var r = datos.get(new Certificado(id, cert));
        var c = cotizaciones.get(id);
        if (r == null || c == null) return List.of();
        var suma = new BigDecimal(r.campos.getOrDefault("CAMPO2", "0"));
        return List.of(new Cobertura(cert, "01", "Cobertura de prueba", c.codMoneda(), suma, new BigDecimal("0.02"),
            c.primaNeta(), "", "", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
    }

    @Override
    public synchronized List<Ubicacion> ubicaciones(long id, int cert) { return List.copyOf(riesgo(id, cert).ubicaciones); }

    @Override
    public synchronized void guardarUbicacion(long id, int cert, NuevaUbicacion u, Grados latitud, Grados longitud) {
        riesgo(id, cert).ubicaciones.add(new Ubicacion(secuencia.incrementAndGet(), u.pais(), u.departamento(), u.ciudad(), u.municipio(),
            u.zonaSismica(), u.colonia(), u.calle(), u.edificio(), u.numero(), u.apartamento(), u.sector(), u.manzana(), u.lote(),
            u.complemento(), BigDecimal.valueOf(100)));
    }

    @Override
    public synchronized void borrarUbicaciones(long id, int cert) { riesgo(id, cert).ubicaciones.clear(); }
    @Override
    public synchronized List<Item> inventario(long id, int cert) { return List.copyOf(riesgo(id, cert).inventario); }

    @Override
    public synchronized void guardarItem(long id, int cert, NuevoItem i, String descripcion) {
        riesgo(id, cert).inventario.add(new Item(secuencia.incrementAndGet(), i.grupo(), i.nombre(), descripcion, i.valor()));
    }

    @Override
    public synchronized void borrarItem(long id, int cert, Item i) { riesgo(id, cert).inventario.remove(i); }
    @Override
    public synchronized List<Equipo> equipos(long id, int cert) { return List.copyOf(riesgo(id, cert).equipos); }

    @Override
    public synchronized void guardarEquipo(long id, int cert, NuevoEquipo e) {
        riesgo(id, cert).equipos.add(new Equipo(secuencia.incrementAndGet(), e.marca(), e.modelo(), e.anio(), e.serie(),
            e.sumaAsegurada().toPlainString(), e.tipo()));
    }

    @Override
    public synchronized void borrarEquipo(long id, int cert, long equipo) { riesgo(id, cert).equipos.removeIf(e -> e.id() == equipo); }

    @Override
    public synchronized List<Forma> formas(long id) {
        return certificados(id).isEmpty() ? List.of() : List.of(new Forma("000001-0", "Contado", 1), new Forma("000002-0", "Mensual", 12));
    }

    @Override
    public synchronized void tarificar(long id, String codigo) {
        var c = cotizaciones.get(id);
        var neta = suma(id, 1).multiply(new BigDecimal("0.02")).setScale(2, java.math.RoundingMode.HALF_UP);
        var impuesto = neta.multiply(new BigDecimal("0.15")).setScale(2, java.math.RoundingMode.HALF_UP);
        var v = BigDecimal.ZERO;
        var total = neta.add(impuesto);
        int giros = "000002-0".equals(codigo) ? 12 : 1;
        var giro = total.divide(BigDecimal.valueOf(giros), 2, java.math.RoundingMode.HALF_UP);
        cotizaciones.put(id, new Cotizacion(id, c.fechaIngreso(), c.codProd(), c.codPlan(), c.revPlan(), c.plan(), c.cliente(),
            c.documento(), c.moneda(), c.codMoneda(), neta, v, v, impuesto, total, c.etapa(), c.gestion(), c.agente(),
            c.codInter(), c.sucursal(), c.puntoServicio(), c.descPuntoServicio(), c.telefono(), c.celular(), c.email(),
            c.direccion(), c.usuarioCreador(), c.usuarioCreador(), LocalDateTime.now(HONDURAS), c.area(), codigo, giro, giros - 1, giro));
    }

    synchronized BigDecimal suma(long id, int cert) {
        var r = datos.get(new Certificado(id, cert));
        return r == null ? BigDecimal.ZERO : new BigDecimal(r.campos.getOrDefault("CAMPO2", "0"));
    }

    private Riesgo riesgo(long id, int cert) { return datos.computeIfAbsent(new Certificado(id, cert), k -> new Riesgo()); }
}
