package hn.ficohsa.artemisa.publico.aplicacion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

public record CotizarPublico(Configuracion fuente) {
    public interface Configuracion { Datos leer(); }
    public record Datos(Catalogo catalogo, List<Plan> planes) {}
    public record Catalogo(List<Campo> campos, List<Lista> listas, List<Agrupador> agrupadores) {}
    public record Campo(String codigo, String etiqueta, String tipoDato, String lista, BigDecimal valorMinimo,
                        BigDecimal valorMaximo, Boolean activo) {}
    public record Lista(String codigo, String nombre, Boolean activo, List<Item> items) {}
    public record Item(String codigo, String etiqueta, int orden, Boolean activo) {}
    public record Agrupador(String codigo, String nombre) {}
    public record Plan(String codigo, String nombre, String descripcion, Boolean activo, String agrupador,
                       String moneda, List<PlanCampo> campos, List<Tarifa> tarifas) {}
    public record PlanCampo(String campo, Boolean visible, boolean requerido, boolean usaTarificacion, int orden) {}
    public record Tarifa(int numero, String estado, String vigenciaDesde, String vigenciaHasta, List<Paso> pasos,
                         String creadaEn, String creadaPor, String publicadaEn, String publicadaPor) {
        public Tarifa(int numero, String estado, String desde, String hasta, List<Paso> pasos) {
            this(numero, estado, desde, hasta, pasos, null, null, null, null);
        }
    }
    public record Paso(int orden, String tipoPaso, String descripcion, String campoLookup, String campoBase,
                       String operador, String valorComparacion, String accion, BigDecimal monto,
                       String aplicaSobre, List<Fila> tabla) {}
    public record Fila(String clave, BigDecimal rangoDesde, BigDecimal rangoHasta, BigDecimal tasa) {}
    public record Resumen(String codigo, String nombre, String descripcion, String moneda, String agrupador) {}
    public record Opcion(String codigo, String etiqueta) {}
    public record Entrada(String codigo, String etiqueta, String tipoDato, boolean requerido, int orden,
                          BigDecimal valorMinimo, BigDecimal valorMaximo, List<Opcion> opciones) {}
    public record Formulario(String plan, String planNombre, String moneda, List<Entrada> campos) {}
    public record Solicitud(String plan, Map<String, String> valores) {}
    public record Linea(int orden, String descripcion, BigDecimal monto) {}
    public record Oferta(String plan, String planNombre, int version, BigDecimal primaNeta, BigDecimal impuesto,
                         BigDecimal gastos, BigDecimal total, List<Linea> desglose) {}
    public record Mostrado(String campo, String etiqueta, String valor) {}
    public record Resultado(String moneda, LocalDateTime fecha, Oferta oferta, String agrupador,
                            List<Oferta> alternativas, List<Mostrado> datos) {}

    public static final class NoDisponible extends RuntimeException {
        public NoDisponible() { super("Ese plan no está disponible para cotizar."); }
    }

    public static final class ValoresInvalidos extends IllegalArgumentException {
        private final Map<String, List<String>> campos;

        ValoresInvalidos(Map<String, List<String>> campos) {
            super("Hay datos por corregir.");
            this.campos = Map.copyOf(campos);
        }

        public Map<String, List<String>> campos() { return campos; }
    }

    public List<Resumen> planes() {
        var datos = fuente.leer();
        var hoy = hoy();
        return datos.planes().stream().filter(p -> disponible(p, hoy))
            .sorted(Comparator.comparing(Plan::nombre))
            .map(p -> new Resumen(p.codigo(), p.nombre(), p.descripcion(), p.moneda(), agrupador(datos.catalogo(), p)))
            .toList();
    }

    public Formulario formulario(String codigo) {
        var datos = fuente.leer();
        var plan = plan(datos, codigo, hoy());
        return formulario(plan, datos.catalogo());
    }

    public static Formulario formulario(Plan plan, Catalogo catalogo) {
        return new Formulario(plan.codigo(), plan.nombre(), plan.moneda(), entradas(plan, catalogo, false));
    }

    public Resultado cotizar(Solicitud solicitud) {
        var hoy = hoy();
        var datos = fuente.leer();
        var catalogo = datos.catalogo();
        var plan = plan(datos, solicitud.plan(), hoy);
        var valores = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
        if (solicitud.valores() != null) solicitud.valores().forEach((k, v) -> valores.put(k.trim(), v == null ? "" : v.trim()));
        if (valores.size() > 100) throw new ValoresInvalidos(Map.of("general", List.of("Se enviaron demasiados datos.")));
        var entradas = entradas(plan, catalogo, false);
        validar(entradas, valores);
        var oferta = evaluar(plan, Objects.requireNonNull(tarifa(plan, hoy)), valores);
        var alternativas = new ArrayList<Oferta>();
        for (var otro : datos.planes()) {
            if (otro == plan || plan.agrupador() == null || !igual(plan.agrupador(), otro.agrupador()) ||
                !Objects.equals(plan.moneda(), otro.moneda()) || !disponible(otro, hoy)) continue;
            try {
                validar(entradas(otro, catalogo, true), valores);
                alternativas.add(evaluar(otro, Objects.requireNonNull(tarifa(otro, hoy)), valores));
            } catch (IllegalArgumentException omitida) {
                // La alternativa no cubre los datos suministrados.
            }
        }
        alternativas.sort(Comparator.comparing(Oferta::total));
        var mostrados = entradas.stream().filter(c -> !valores.getOrDefault(c.codigo(), "").isBlank())
            .map(c -> new Mostrado(c.codigo(), c.etiqueta(), mostrar(c, valores.get(c.codigo())))).toList();
        return new Resultado(plan.moneda(), hoy.atStartOfDay(), oferta, agrupador(catalogo, plan), alternativas, mostrados);
    }

    private static Plan plan(Datos datos, String codigo, LocalDate hoy) {
        if (codigo == null || codigo.isBlank()) throw new IllegalArgumentException("Elige un plan.");
        return datos.planes().stream().filter(p -> igual(p.codigo(), codigo) && disponible(p, hoy))
            .findFirst().orElseThrow(NoDisponible::new);
    }

    static LocalDate hoy() { return LocalDate.now(ZoneId.of("America/Tegucigalpa")); }
    private static boolean activo(Boolean valor) { return !Boolean.FALSE.equals(valor); }
    private static boolean igual(String a, String b) { return a != null && a.equalsIgnoreCase(b); }
    private static boolean disponible(Plan p, LocalDate hoy) { return activo(p.activo()) && tarifa(p, hoy) != null; }
    static Tarifa tarifa(Plan p, LocalDate hoy) {
        return objetos(p.tarifas()).stream().filter(t -> igual(t.estado(), "Publicada"))
            .filter(t -> t.vigenciaDesde() == null || !hoy.isBefore(LocalDate.parse(t.vigenciaDesde().substring(0, 10))))
            .filter(t -> t.vigenciaHasta() == null || !hoy.isAfter(LocalDate.parse(t.vigenciaHasta().substring(0, 10))))
            .max(Comparator.comparingInt(Tarifa::numero)).orElse(null);
    }

    private static <T> List<T> objetos(List<T> lista) { return lista == null ? List.of() : lista; }

    private static String agrupador(Catalogo catalogo, Plan p) {
        return objetos(catalogo.agrupadores()).stream().filter(a -> igual(a.codigo(), p.agrupador()))
            .map(Agrupador::nombre).findFirst().orElse(null);
    }

    private static List<Entrada> entradas(Plan p, Catalogo catalogo, boolean soloTarifa) {
        var entradas = new ArrayList<Entrada>();
        for (var ref : objetos(p.campos()).stream().filter(c -> activo(c.visible()) && (!soloTarifa || c.usaTarificacion()))
                .sorted(Comparator.comparingInt(PlanCampo::orden)).toList()) {
            var campo = objetos(catalogo.campos()).stream().filter(c -> igual(c.codigo(), ref.campo()) && activo(c.activo()))
                .findFirst().orElse(null);
            if (campo == null) continue;
            var tipo = campo.tipoDato().toUpperCase(Locale.ROOT);
            List<Opcion> opciones = "LISTA".equals(tipo) ? objetos(catalogo.listas()).stream()
                .filter(l -> igual(l.codigo(), campo.lista()) && activo(l.activo())).findFirst().stream().flatMap(l -> objetos(l.items()).stream())
                .filter(i -> activo(i.activo())).sorted(Comparator.comparingInt(Item::orden))
                .map(i -> new Opcion(i.codigo(), i.etiqueta())).toList() : null;
            entradas.add(new Entrada(campo.codigo(), campo.etiqueta(), tipo, ref.requerido(), ref.orden(),
                campo.valorMinimo(), campo.valorMaximo(), opciones));
        }
        return entradas;
    }

    private static void validar(List<Entrada> entradas, Map<String, String> valores) {
        var errores = new LinkedHashMap<String, List<String>>();
        for (var campo : entradas) {
            var valor = valores.getOrDefault(campo.codigo(), "");
            try {
                validarValor(campo, valor);
            } catch (IllegalArgumentException error) {
                errores.put(campo.codigo(), List.of(error.getMessage()));
            }
        }
        if (!errores.isEmpty()) throw new ValoresInvalidos(errores);
    }

    private static void validarValor(Entrada campo, String valor) {
        if (valor.isBlank()) {
            if (campo.requerido()) throw new IllegalArgumentException("Completa «" + campo.etiqueta() + "».");
            return;
        }
        if (valor.length() > 300) throw new IllegalArgumentException("Valor demasiado largo.");
        switch (campo.tipoDato()) {
            case "NUMERO" -> {
                var n = numero(valor);
                if (!enRango(n, campo.valorMinimo(), campo.valorMaximo()))
                    throw new IllegalArgumentException("Valor fuera del rango de «" + campo.etiqueta() + "».");
            }
            case "FECHA" -> {
                try { LocalDate.parse(valor); }
                catch (java.time.format.DateTimeParseException e) { throw new IllegalArgumentException("Fecha no válida."); }
            }
            case "LISTA" -> {
                if (campo.opciones().stream().noneMatch(o -> igual(o.codigo(), valor)))
                    throw new IllegalArgumentException("Elige una opción válida en «" + campo.etiqueta() + "».");
            }
            case "BOOLEANO" -> {
                if (!valor.matches("(?i)true|false|0|1")) throw new IllegalArgumentException("Elige sí o no.");
            }
            default -> {}
        }
    }

    private static String mostrar(Entrada campo, String valor) {
        if (campo.opciones() != null) return campo.opciones().stream().filter(o -> igual(o.codigo(), valor))
            .map(Opcion::etiqueta).findFirst().orElse(valor);
        if ("BOOLEANO".equals(campo.tipoDato())) return "1".equals(valor) || igual(valor, "true") ? "Sí" : "No";
        return valor;
    }

    static Oferta evaluar(Plan plan, Tarifa tarifa, Map<String, String> valores) {
        BigDecimal prima = BigDecimal.ZERO, impuesto = BigDecimal.ZERO, gastos = BigDecimal.ZERO;
        var lineas = new ArrayList<Linea>();
        for (var paso : objetos(tarifa.pasos()).stream().sorted(Comparator.comparingInt(Paso::orden)).toList()) {
            BigDecimal efecto;
            switch (paso.tipoPaso()) {
                case "TablaTasas", "Rangos" -> {
                    String llave = requerido(valores, paso.campoLookup());
                    boolean rango = "Rangos".equals(paso.tipoPaso());
                    var monto = numero(requerido(valores, rango && paso.campoBase() == null ? paso.campoLookup() : paso.campoBase()));
                    var fila = objetos(paso.tabla()).stream().filter(t -> rango
                        ? enRango(numero(llave), t.rangoDesde(), t.rangoHasta()) : igual(t.clave(), llave))
                        .findFirst().orElseThrow(() -> new IllegalArgumentException("No hay tasa aplicable."));
                    efecto = redondear(monto.multiply(fila.tasa()));
                    prima = prima.add(efecto);
                }
                case "Condicion", "Recargo" -> {
                    if ("Condicion".equals(paso.tipoPaso()) && !cumple(paso, valores)) continue;
                    if (paso.accion() == null || paso.monto() == null) throw new IllegalArgumentException("Tarifa incompleta.");
                    var base = "PrimaNeta".equals(paso.aplicaSobre()) ? prima : prima.add(impuesto).add(gastos);
                    switch (paso.accion()) {
                        case "Porcentaje" -> {
                            efecto = redondear(base.multiply(paso.monto()).movePointLeft(2));
                            impuesto = impuesto.add(efecto);
                        }
                        case "Sumar", "Restar" -> {
                            efecto = redondear("Restar".equals(paso.accion()) ? paso.monto().negate() : paso.monto());
                            gastos = gastos.add(efecto);
                        }
                        case "Multiplicar" -> {
                            efecto = redondear(prima.multiply(paso.monto()).subtract(prima));
                            prima = prima.add(efecto);
                        }
                        default -> throw new IllegalArgumentException("Acción de tarifa no admitida.");
                    }
                }
                default -> throw new IllegalArgumentException("Tipo de paso de tarifa no admitido.");
            }
            lineas.add(new Linea(lineas.size() + 1, paso.descripcion(), efecto));
        }
        return new Oferta(plan.codigo(), plan.nombre(), tarifa.numero(), redondear(prima), redondear(impuesto),
            redondear(gastos), redondear(prima.add(impuesto).add(gastos)), lineas);
    }

    private static boolean cumple(Paso paso, Map<String, String> valores) {
        if (paso.campoLookup() == null || paso.valorComparacion() == null || paso.operador() == null)
            throw new IllegalArgumentException("Condición de tarifa incompleta.");
        var actual = valores.getOrDefault(paso.campoLookup(), "");
        if (actual.isBlank()) return false;
        var esperado = paso.valorComparacion().trim();
        if (actual.matches("(?i)true|false") || esperado.matches("(?i)true|false")) {
            actual = booleano(actual);
            esperado = booleano(esperado);
        }
        int comparar;
        try { comparar = numero(actual).compareTo(numero(esperado)); }
        catch (NumberFormatException e) { comparar = actual.compareToIgnoreCase(esperado); }
        return switch (paso.operador()) {
            case "Igual" -> comparar == 0;
            case "Distinto" -> comparar != 0;
            case "Mayor" -> comparar > 0;
            case "Menor" -> comparar < 0;
            case "MayorIgual" -> comparar >= 0;
            case "MenorIgual" -> comparar <= 0;
            default -> throw new IllegalArgumentException("Operador de tarifa no admitido.");
        };
    }

    private static String booleano(String valor) {
        return switch (valor) { case "1" -> "true"; case "0" -> "false"; default -> valor; };
    }

    private static String requerido(Map<String, String> valores, String campo) {
        String valor = campo == null ? "" : valores.getOrDefault(campo, "");
        if (valor.isBlank()) throw new IllegalArgumentException("Faltan datos requeridos para tarificar.");
        return valor;
    }

    private static BigDecimal numero(String valor) {
        if (!valor.matches("[+-]?(?:[0-9]+(?:,[0-9]+)*(?:\\.[0-9]*)?|\\.[0-9]+)")) throw new NumberFormatException("Número no válido.");
        return new BigDecimal(valor.replace(",", ""));
    }

    private static boolean enRango(BigDecimal n, BigDecimal desde, BigDecimal hasta) {
        return (desde == null || n.compareTo(desde) >= 0) && (hasta == null || n.compareTo(hasta) <= 0);
    }

    private static BigDecimal redondear(BigDecimal monto) { return monto.setScale(2, RoundingMode.HALF_UP); }
}
