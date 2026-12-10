package hn.ficohsa.artemisa.publico.aplicacion;

import static hn.ficohsa.artemisa.publico.aplicacion.CotizarPublico.*;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;

public record MantenerCotizadorPublico(Almacen almacen) {
    public interface Almacen extends Configuracion {
        <T> T modificar(Function<Datos, T> cambio);
    }

    public record SolicitudPlan(String codigo, String nombre, String descripcion, Boolean activo,
                                String agrupador, String moneda) {}
    public record ResumenAdmin(String codigo, String nombre, String descripcion, Boolean activo,
                              String agrupador, String moneda, Integer versionVigente, Integer borrador, int versiones) {}
    public record Publicacion(String vigenciaDesde, String vigenciaHasta) {}
    public record Simulacion(BigDecimal primaNeta, BigDecimal impuesto, BigDecimal gastos, BigDecimal total,
                             List<Linea> desglose) {}
    public record Paquete(Plan plan, List<Campo> campos, List<Lista> listas, Agrupador agrupador) {}

    public static final class Rechazo extends RuntimeException {
        private final int estado;
        private final String campo;

        Rechazo(int estado, String campo, String mensaje) {
            super(mensaje);
            this.estado = estado;
            this.campo = campo;
        }

        public int estado() { return estado; }
        public String campo() { return campo; }
    }

    public Catalogo catalogo() { return almacen.leer().catalogo(); }

    public Campo crearCampo(Campo solicitud) {
        return almacen.modificar(d -> {
            String codigo = codigo(solicitud.codigo(), "codigo");
            String etiqueta = obligatorio(solicitud.etiqueta(), "etiqueta");
            String tipo = solicitud.tipoDato();
            validar(Set.of("Texto", "Numero", "Fecha", "Lista", "Booleano").contains(Objects.toString(tipo, "")),
                "tipoDato", "Elige un tipo de campo.");
            String lista = "Lista".equals(tipo) ? codigo(solicitud.lista(), "lista") : null;
            validar(buscar(d.catalogo().campos(), Campo::codigo, codigo) == null, "codigo", "Ya existe ese campo.");
            validar(lista == null || buscar(d.catalogo().listas(), Lista::codigo, lista) != null, "lista", "Elige una lista del catálogo.");
            var minimo = solicitud.valorMinimo();
            var maximo = solicitud.valorMaximo();
            validar(minimo == null || maximo == null || minimo.compareTo(maximo) <= 0, "valorMaximo", "El máximo debe ser mayor que el mínimo.");
            var campo = new Campo(codigo, etiqueta, tipo, lista, minimo, maximo, true);
            d.catalogo().campos().add(campo);
            return campo;
        });
    }

    public Lista crearLista(Lista solicitud) {
        return almacen.modificar(d -> {
            String codigo = codigo(solicitud.codigo(), "codigo");
            validar(buscar(d.catalogo().listas(), Lista::codigo, codigo) == null, "codigo", "Ya existe esa lista.");
            var items = new ArrayList<Item>();
            var codigos = new HashSet<String>();
            for (var item : elementos(solicitud.items())) {
                if (texto(item.etiqueta()).isEmpty()) continue;
                var clave = normalizar(texto(item.codigo()).isEmpty() ? item.etiqueta() : item.codigo());
                validar(!clave.isEmpty() && codigos.add(clave), "items", "Hay opciones inválidas o repetidas.");
                items.add(new Item(clave, texto(item.etiqueta()), items.size() + 1, true));
            }
            validar(!items.isEmpty(), "items", "Agrega al menos una opción.");
            var lista = new Lista(codigo, obligatorio(solicitud.nombre(), "nombre"), true, items);
            d.catalogo().listas().add(lista);
            return lista;
        });
    }

    public Agrupador crearAgrupador(Agrupador solicitud) {
        return almacen.modificar(d -> {
            String codigo = codigo(solicitud.codigo(), "codigo");
            validar(buscar(d.catalogo().agrupadores(), Agrupador::codigo, codigo) == null, "codigo", "Ya existe ese agrupador.");
            var agrupador = new Agrupador(codigo, obligatorio(solicitud.nombre(), "nombre"));
            d.catalogo().agrupadores().add(agrupador);
            return agrupador;
        });
    }

    public List<ResumenAdmin> planes() {
        LocalDate hoy = hoy();
        return almacen.leer().planes().stream().sorted(Comparator.comparing(Plan::nombre)).map(p -> {
            var vigente = tarifa(p, hoy);
            var borrador = elementos(p.tarifas()).stream().filter(t -> "Borrador".equals(t.estado())).findFirst().orElse(null);
            return new ResumenAdmin(p.codigo(), p.nombre(), p.descripcion(), !Boolean.FALSE.equals(p.activo()),
                p.agrupador(), p.moneda(), vigente == null ? null : vigente.numero(),
                borrador == null ? null : borrador.numero(), elementos(p.tarifas()).size());
        }).toList();
    }

    public Plan plan(String codigo) { return plan(almacen.leer(), codigo); }

    public Formulario formulario(String codigo) {
        var datos = almacen.leer();
        return CotizarPublico.formulario(plan(datos, codigo), datos.catalogo());
    }

    public Plan guardarPlan(String clave, SolicitudPlan solicitud) {
        return almacen.modificar(d -> {
            Plan actual = clave == null ? null : plan(d, clave);
            String codigo = actual == null ? codigo(solicitud.codigo(), "codigo") : actual.codigo();
            validar(actual != null || buscar(d.planes(), Plan::codigo, codigo) == null, "codigo", "Ya existe ese plan.");
            String nombre = obligatorio(solicitud.nombre(), "nombre");
            String agrupador = opcional(solicitud.agrupador());
            if (agrupador != null) {
                agrupador = normalizar(agrupador);
                validar(buscar(d.catalogo().agrupadores(), Agrupador::codigo, agrupador) != null,
                    "agrupador", "Ese agrupador no existe.");
            }
            var nuevo = new Plan(codigo, nombre, opcional(solicitud.descripcion()),
                solicitud.activo() != null ? solicitud.activo() : actual == null || !Boolean.FALSE.equals(actual.activo()),
                agrupador, "US".equals(solicitud.moneda()) ? "US" : "L",
                actual == null ? List.of() : actual.campos(), actual == null ? List.of() : actual.tarifas());
            reemplazar(d, actual, nuevo);
            return nuevo;
        });
    }

    public Plan guardarCampos(String codigo, List<PlanCampo> solicitud) {
        return almacen.modificar(d -> {
            var actual = plan(d, codigo);
            var campos = new ArrayList<PlanCampo>();
            var usados = new HashSet<String>();
            for (var ref : elementos(solicitud).stream().sorted(Comparator.comparingInt(PlanCampo::orden)).toList()) {
                String clave = normalizar(ref.campo());
                validar(buscar(d.catalogo().campos(), Campo::codigo, clave) != null, "campos", "No existe el campo " + clave + ".");
                validar(usados.add(clave), "campos", "Hay campos repetidos.");
                boolean visible = !Boolean.FALSE.equals(ref.visible());
                validar(!ref.usaTarificacion() || (ref.requerido() && visible), "campos", "Los campos de tarifa deben ser visibles y obligatorios.");
                campos.add(new PlanCampo(clave, visible, ref.requerido(), ref.usaTarificacion(), campos.size() + 1));
            }
            var nuevo = copiar(actual, campos, actual.tarifas());
            elementos(actual.tarifas()).stream().filter(t -> "Publicada".equals(t.estado()))
                .forEach(t -> revisarReferencias(nuevo, t.pasos(), "campos"));
            reemplazar(d, actual, nuevo);
            return nuevo;
        });
    }

    public Tarifa crearBorrador(String codigo, Integer desde, String usuario) {
        return almacen.modificar(d -> {
            var p = plan(d, codigo);
            var tarifas = new ArrayList<>(elementos(p.tarifas()));
            if (tarifas.stream().anyMatch(t -> "Borrador".equals(t.estado()))) throw conflicto("Ya hay un borrador para este plan.");
            var origen = desde != null ? version(p, desde) : tarifas.stream().filter(t -> "Publicada".equals(t.estado()))
                .max(Comparator.comparingInt(Tarifa::numero)).orElse(null);
            int numero = tarifas.stream().mapToInt(Tarifa::numero).max().orElse(0) + 1;
            var t = new Tarifa(numero, "Borrador", null, null, origen == null ? List.of() : origen.pasos(),
                Instant.now().toString(), usuario, null, null);
            tarifas.add(t);
            reemplazar(d, p, copiar(p, p.campos(), tarifas));
            return t;
        });
    }

    public Tarifa guardarPasos(String codigo, int numero, List<Paso> solicitud) {
        return almacen.modificar(d -> {
            var p = plan(d, codigo);
            var t = borrador(p, numero);
            var pasos = new ArrayList<Paso>();
            for (var paso : elementos(solicitud)) {
                int orden = pasos.size() + 1;
                String lookup = referencia(d, paso.campoLookup(), orden);
                String base = referencia(d, paso.campoBase(), orden);
                pasos.add(new Paso(orden, paso.tipoPaso(), texto(paso.descripcion()).isEmpty() ? "Paso " + orden : texto(paso.descripcion()),
                    lookup, base, paso.operador(), paso.valorComparacion(), paso.accion(), paso.monto(),
                    paso.aplicaSobre(), elementos(paso.tabla())));
            }
            var nuevo = new Tarifa(numero, t.estado(), null, null, pasos, t.creadaEn(), t.creadaPor(), null, null);
            cambiarTarifa(d, p, t, nuevo);
            return nuevo;
        });
    }

    public void descartar(String codigo, int numero) {
        almacen.modificar(d -> {
            var p = plan(d, codigo);
            var tarifas = new ArrayList<>(p.tarifas());
            tarifas.remove(borrador(p, numero));
            reemplazar(d, p, copiar(p, p.campos(), tarifas));
            return null;
        });
    }

    public Simulacion simular(String codigo, int numero, Map<String, String> solicitud) {
        var p = plan(codigo);
        var valores = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
        if (solicitud != null) solicitud.forEach((k, v) -> valores.put(texto(k), texto(v)));
        try {
            var oferta = evaluar(p, version(p, numero), valores);
            return new Simulacion(oferta.primaNeta(), oferta.impuesto(), oferta.gastos(), oferta.total(), oferta.desglose());
        } catch (IllegalArgumentException e) {
            throw new Rechazo(422, null, e.getMessage());
        }
    }

    public Tarifa publicar(String codigo, int numero, Publicacion solicitud, String usuario) {
        return almacen.modificar(d -> {
            var p = plan(d, codigo);
            var t = borrador(p, numero);
            revisarPasos(p, t);
            LocalDate hoy = hoy();
            LocalDate inicio = fecha(solicitud.vigenciaDesde(), "vigenciaDesde");
            LocalDate hasta = fecha(solicitud.vigenciaHasta(), "vigenciaHasta");
            LocalDate desde = inicio == null ? hoy : inicio;
            validar(hasta == null || !hasta.isBefore(desde), "vigenciaHasta", "La vigencia final no puede ser antes de la inicial.");
            var nuevo = new Tarifa(numero, "Publicada", desde.toString(), hasta == null ? null : hasta.toString(), t.pasos(),
                t.creadaEn(), t.creadaPor(), Instant.now().toString(), usuario);
            var tarifas = new ArrayList<Tarifa>();
            for (var anterior : p.tarifas()) {
                if (anterior.numero() == numero) {
                    tarifas.add(nuevo);
                } else if ("Publicada".equals(anterior.estado())) {
                    var fin = fecha(anterior.vigenciaHasta(), "vigenciaHasta");
                    var principio = fecha(anterior.vigenciaDesde(), "vigenciaDesde");
                    var limite = desde.minusDays(1);
                    if (fin == null || fin.isAfter(limite)) fin = limite;
                    boolean historica = !desde.isAfter(hoy) || (principio != null && fin.isBefore(principio));
                    tarifas.add(new Tarifa(anterior.numero(), historica ? "Historica" : "Publicada", anterior.vigenciaDesde(),
                        fin.toString(), anterior.pasos(), anterior.creadaEn(), anterior.creadaPor(), anterior.publicadaEn(), anterior.publicadaPor()));
                } else {
                    tarifas.add(anterior);
                }
            }
            reemplazar(d, p, copiar(p, p.campos(), tarifas));
            return nuevo;
        });
    }

    public Paquete exportar(String codigo) {
        var d = almacen.leer();
        var p = plan(d, codigo);
        var campos = elementos(p.campos()).stream().map(ref -> buscar(d.catalogo().campos(), Campo::codigo, ref.campo()))
            .filter(Objects::nonNull).toList();
        var listas = campos.stream().map(c -> buscar(d.catalogo().listas(), Lista::codigo, c.lista()))
            .filter(Objects::nonNull).distinct().toList();
        return new Paquete(p, campos, listas, buscar(d.catalogo().agrupadores(), Agrupador::codigo, p.agrupador()));
    }

    public Plan importar(Paquete paquete, boolean sustituir) {
        return almacen.modificar(d -> {
            validar(paquete != null && paquete.plan() != null, "archivo", "El archivo no tiene un plan.");
            var p = paquete.plan();
            var codigo = codigo(p.codigo(), "archivo");
            var anterior = buscar(d.planes(), Plan::codigo, codigo);
            if (anterior != null && !sustituir) throw conflicto("Ya existe ese plan. Marca «Reemplazar» para sobrescribirlo.");
            incorporar(d.catalogo().listas(), paquete.listas(), Lista::codigo);
            incorporar(d.catalogo().campos(), paquete.campos(), Campo::codigo);
            if (paquete.agrupador() != null && buscar(d.catalogo().agrupadores(), Agrupador::codigo, paquete.agrupador().codigo()) == null)
                d.catalogo().agrupadores().add(paquete.agrupador());
            for (var c : elementos(p.campos())) {
                var campo = buscar(d.catalogo().campos(), Campo::codigo, c.campo());
                validar(campo != null, "archivo", "A un campo del plan le falta su definición.");
                validar(campo.lista() == null || buscar(d.catalogo().listas(), Lista::codigo, campo.lista()) != null,
                    "archivo", "A un campo del plan le falta su lista.");
            }
            var nuevo = new Plan(codigo, obligatorio(p.nombre(), "archivo"), p.descripcion(), p.activo(), p.agrupador(),
                "US".equals(p.moneda()) ? "US" : "L", elementos(p.campos()), elementos(p.tarifas()));
            for (var t : nuevo.tarifas()) {
                if (!"Publicada".equals(t.estado())) continue;
                revisarPasos(nuevo, t);
                var inicio = fecha(t.vigenciaDesde(), "archivo");
                var fin = fecha(t.vigenciaHasta(), "archivo");
                validar(inicio != null && (fin == null || !fin.isBefore(inicio)), "archivo", "Una tarifa tiene una vigencia inválida.");
            }
            reemplazar(d, anterior, nuevo);
            return nuevo;
        });
    }

    private static <T> void incorporar(List<T> actuales, List<T> importados, Function<T, String> codigo) {
        for (var item : elementos(importados)) {
            var existente = buscar(actuales, codigo, codigo.apply(item));
            if (existente == null) actuales.add(item);
            else validar(existente.equals(item), "archivo", "La definición de " + codigo.apply(item) + " difiere del catálogo local.");
        }
    }

    private static void revisarPasos(Plan p, Tarifa t) {
        var pasos = elementos(t.pasos());
        validar(pasos.stream().anyMatch(MantenerCotizadorPublico::calcula), "pasos", "Agrega un paso que calcule la prima.");
        revisarReferencias(p, pasos, "pasos");
        for (var paso : pasos) {
            String campo = "pasos[" + (paso.orden() - 1) + "]";
            switch (Objects.toString(paso.tipoPaso(), "")) {
                case "TablaTasas" -> validar(paso.campoLookup() != null && paso.campoBase() != null && !elementos(paso.tabla()).isEmpty()
                    && paso.tabla().stream().allMatch(f -> !texto(f.clave()).isEmpty() && f.tasa() != null),
                    campo, "Completa los campos y filas de la tabla de tasas.");
                case "Rangos" -> validar(paso.campoLookup() != null && !elementos(paso.tabla()).isEmpty()
                    && paso.tabla().stream().allMatch(f -> f.tasa() != null && (f.rangoDesde() == null || f.rangoHasta() == null
                        || f.rangoDesde().compareTo(f.rangoHasta()) <= 0)), campo, "Completa los datos de los rangos.");
                case "Condicion", "Recargo" -> {
                    validar(Set.of("Sumar", "Restar", "Multiplicar", "Porcentaje").contains(Objects.toString(paso.accion(), ""))
                        && paso.monto() != null, campo, "Indica qué hacer y el monto.");
                    if ("Condicion".equals(paso.tipoPaso())) validar(paso.campoLookup() != null
                        && Set.of("Igual", "Distinto", "Mayor", "Menor", "MayorIgual", "MenorIgual").contains(Objects.toString(paso.operador(), ""))
                        && !texto(paso.valorComparacion()).isEmpty(), campo, "Completa la condición.");
                }
                default -> validar(false, campo, "Elige el tipo de paso.");
            }
        }
    }

    private static void revisarReferencias(Plan p, List<Paso> pasos, String campo) {
        for (var paso : elementos(pasos)) {
            for (String clave : new String[]{paso.campoLookup(), paso.campoBase()}) {
                if (clave == null) continue;
                var ref = buscar(elementos(p.campos()), PlanCampo::campo, clave);
                validar(ref != null && (!calcula(paso) || (ref.requerido() && !Boolean.FALSE.equals(ref.visible()))),
                    campo, "La tarifa necesita el campo " + clave + " en el formulario con sus requisitos.");
            }
        }
    }

    private static boolean calcula(Paso p) { return "TablaTasas".equals(p.tipoPaso()) || "Rangos".equals(p.tipoPaso()); }

    private static String referencia(Datos d, String valor, int orden) {
        if (texto(valor).isEmpty()) return null;
        String clave = normalizar(valor);
        validar(buscar(d.catalogo().campos(), Campo::codigo, clave) != null, "pasos[" + (orden - 1) + "]",
            "No existe el campo " + clave + ".");
        return clave;
    }

    private static void cambiarTarifa(Datos d, Plan p, Tarifa anterior, Tarifa nuevo) {
        var tarifas = new ArrayList<>(p.tarifas());
        tarifas.set(tarifas.indexOf(anterior), nuevo);
        reemplazar(d, p, copiar(p, p.campos(), tarifas));
    }

    private static Tarifa borrador(Plan p, int numero) {
        var t = version(p, numero);
        if (!"Borrador".equals(t.estado())) throw conflicto("Solo se puede cambiar una versión en borrador.");
        return t;
    }

    private static Tarifa version(Plan p, int numero) {
        return elementos(p.tarifas()).stream().filter(t -> t.numero() == numero).findFirst()
            .orElseThrow(() -> new Rechazo(404, null, "No existe la versión " + numero + "."));
    }

    private static Plan plan(Datos d, String codigo) {
        var p = buscar(d.planes(), Plan::codigo, codigo);
        if (p == null) throw new Rechazo(404, null, "No existe ese plan.");
        return p;
    }

    private static Plan copiar(Plan p, List<PlanCampo> campos, List<Tarifa> tarifas) {
        return new Plan(p.codigo(), p.nombre(), p.descripcion(), p.activo(), p.agrupador(), p.moneda(), campos, tarifas);
    }

    private static void reemplazar(Datos d, Plan previo, Plan nuevo) {
        if (previo != null) d.planes().set(d.planes().indexOf(previo), nuevo);
        else d.planes().add(nuevo);
    }

    private static <T> T buscar(List<T> filas, Function<T, String> codigo, String valor) {
        return valor == null ? null : filas.stream().filter(f -> valor.equalsIgnoreCase(codigo.apply(f))).findFirst().orElse(null);
    }

    private static LocalDate fecha(String valor, String campo) {
        if (texto(valor).isEmpty()) return null;
        try {
            return valor.length() > 10 ? java.time.LocalDateTime.parse(valor.replaceFirst("Z$", "")).toLocalDate() : LocalDate.parse(valor);
        } catch (java.time.DateTimeException e) {
            throw new Rechazo(400, campo, "Indica una fecha válida.");
        }
    }

    private static String codigo(String valor, String campo) {
        String normalizado = normalizar(valor);
        validar(normalizado.matches("[A-Z][A-Z0-9_]{0,39}"), campo, "Usa letras, números o guiones bajos y empieza con una letra.");
        return normalizado;
    }

    private static String normalizar(String valor) {
        return Normalizer.normalize(texto(valor).toUpperCase(Locale.ROOT), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").replaceAll("[^A-Z0-9_]+", "_").replaceAll("^_+|_+$", "");
    }

    private static String obligatorio(String valor, String campo) {
        String limpio = texto(valor);
        validar(!limpio.isEmpty(), campo, "Completa este dato.");
        return limpio;
    }

    private static String opcional(String v) { return texto(v).isEmpty() ? null : texto(v); }
    private static String texto(String v) { return Objects.toString(v, "").trim(); }
    private static <T> List<T> elementos(List<T> lista) { return lista == null ? List.of() : lista; }
    private static Rechazo conflicto(String mensaje) { return new Rechazo(409, null, mensaje); }

    private static void validar(boolean condicion, String campo, String mensaje) {
        if (!condicion) throw new Rechazo(400, campo, mensaje);
    }
}
