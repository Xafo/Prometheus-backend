package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza.*;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza;
import hn.ficohsa.artemisa.emisor.aplicacion.MejorasEmision;
import hn.ficohsa.artemisa.emisor.aplicacion.MejorasEmision.Pendiente;
import hn.ficohsa.artemisa.emisor.aplicacion.MejorasEmision.Referencia;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("simulado")
final class PolizasEmisorSimuladas implements EmitirPoliza.Repositorio, MejorasEmision.Repositorio {
    private static final long COLECTIVA = 900000;
    private final Map<Poliza, Registro> polizas = new LinkedHashMap<>();
    private final Map<Long, Mejora> pendientes = new LinkedHashMap<>();
    private final ClientesEmisionSimulados clientes;
    private final CotizacionesSimuladas datos;
    private long ids = 910000;
    private long gestiones = 410000;
    private int ultimoCertificado;

    private static final class Registro {
        final String cliente;
        final Solicitud solicitud;
        Prima prima;
        Beneficiario beneficiario;
        boolean emitida;

        Registro(String cliente, Solicitud solicitud) {
            this.cliente = cliente;
            this.solicitud = solicitud;
            prima = Prima.vacia(solicitud.moneda());
        }
    }

    private record Mejora(String usuario, Poliza poliza, Pendiente pendiente) {}

    PolizasEmisorSimuladas(ClientesEmisionSimulados clientes, CotizacionesSimuladas datos) {
        this.clientes = clientes;
        this.datos = datos;
    }

    @Override
    public List<Plan> planes(Contexto c) {
        return switch (c.intermediario()) {
            case "000101" -> List.of(new Plan(101, "AU01", "Autos", "001", "001", "Plan Autos"),
                new Plan(102, "RTEC", "Riesgo técnico", "001", "001", "Plan Equipo"));
            case "000102" -> List.of(new Plan(201, "AU01", "Autos", "001", "001", "Plan Autos"));
            case "000268" -> List.of(new Plan(268, "AU01", "Autos", "001", "001", "Colectiva OMERHSA"));
            default -> List.of();
        };
    }

    @Override
    public List<Direccion> direcciones(String cliente) {
        var filas = clientes.contacto(cliente).direcciones();
        return java.util.stream.IntStream.range(0, filas.size())
            .mapToObj(i -> new Direccion(i + 1, filas.get(i).direccion())).toList();
    }

    @Override
    public synchronized Poliza crear(String cliente, Solicitud solicitud, boolean colectiva) {
        if ("003".equals(solicitud.oficinaEmision())) {
            throw new Rechazo(422, "REGLA_NEGOCIO", null, "La oficina de prueba rechazó la emisión.");
        }
        if (colectiva && !YearMonth.from(solicitud.inicioVigencia()).equals(YearMonth.now(ZoneId.of("America/Tegucigalpa")))) {
            throw new Rechazo(422, "SIN_COLECTIVA", null, "No hay póliza colectiva abierta para este mes.");
        }
        long id = colectiva ? COLECTIVA : ++ids;
        var p = new Poliza(id, "SIM-" + id, colectiva ? ++ultimoCertificado : 1);
        polizas.put(p, new Registro(cliente, solicitud));
        return p;
    }

    @Override
    public List<FormaPago> formas(long id) {
        return datos.formas(id).stream().map(f -> new FormaPago(f.codigo(), f.nombre(), f.giros())).toList();
    }

    @Override
    public synchronized Prima tarificar(Expediente e, String plan, String modalidad) {
        verificar(e);
        var p = e.poliza();
        var neta = datos.suma(p.idepol(), p.certificado()).multiply(new BigDecimal("0.02")).setScale(2, RoundingMode.HALF_UP);
        var iva = neta.multiply(new BigDecimal("0.15")).setScale(2, RoundingMode.HALF_UP);
        var total = neta.add(iva);
        int giros = "000002".equals(plan) ? 12 : 1;
        var giro = total.divide(BigDecimal.valueOf(giros), 2, RoundingMode.HALF_UP);
        return polizas.get(p).prima = new Prima(true, e.moneda(), neta, BigDecimal.ZERO, BigDecimal.ZERO, iva, total,
            plan + "-" + modalidad, giro, giros - 1, giro);
    }

    @Override
    public synchronized Prima prima(Expediente e) { return polizas.get(e.poliza()).prima; }

    @Override
    public synchronized Emision emitir(Expediente e, String plan, String modalidad) {
        verificar(e);
        var p = e.poliza();
        var r = polizas.get(p);
        if (!r.prima.calculada() || !r.prima.formaPago().equals(plan + "-" + modalidad))
            throw new Rechazo(409, "PRIMA_SIN_CALCULAR", null, "Calcula la prima antes de emitir.");
        r.emitida = true;
        return new Emision(true, p.numero(), p.certificado(), e.colectiva() ? ids + p.certificado() : null, null, null);
    }

    @Override
    public synchronized Beneficiarios beneficiarios(long id) {
        var r = registro(id);
        return new Beneficiarios(List.of(new Opcion("1001", "Banco de prueba")), r.beneficiario);
    }

    @Override
    public synchronized void guardarBeneficiario(long id, String codigo, BigDecimal monto) {
        registro(id).beneficiario = new Beneficiario(codigo, "Banco de prueba", monto.signum() == 0 ? datos.suma(id, 1) : monto);
    }

    private void verificar(Expediente e) {
        if (e.colectiva() && e.poliza().certificado() != ultimoCertificado)
            throw new Rechazo(409, "CERTIFICADO_DESPLAZADO", null, "Otra emisión está en curso en la póliza colectiva.");
        if (polizas.get(e.poliza()).emitida) throw new Rechazo(409, "POLIZA_EMITIDA", null, "Esta póliza ya se emitió.");
    }

    private Registro registro(long id) {
        return polizas.entrySet().stream().filter(r -> r.getKey().idepol() == id).map(Map.Entry::getValue).findFirst().orElseThrow();
    }

    @Override
    public synchronized List<Pendiente> listar(String usuario) {
        return pendientes.values().stream().filter(m -> m.usuario().equals(usuario)).map(Mejora::pendiente).toList();
    }

    @Override
    public synchronized Referencia poliza(long gestion, Contexto contexto) {
        var m = pendientes.get(gestion);
        if (m == null || !m.usuario().equals(contexto.usuario())) return null;
        var r = polizas.get(m.poliza());
        var p = planes(contexto).stream().filter(k -> k.idEmiWeb() == r.solicitud.idEmiWeb()).findFirst();
        if (p.isEmpty() || r.emitida) return null;
        return new Referencia(m.poliza().idepol(), m.poliza().numero(), r.cliente, p.get().producto(), p.get().plan(),
            p.get().revision(), r.solicitud.moneda());
    }

    @Override
    public synchronized Long vinculada(long idepol, String usuario) {
        return pendientes.values().stream().filter(m -> m.usuario().equals(usuario) && m.poliza().idepol() == idepol)
            .map(m -> m.pendiente().gestion()).findFirst().orElse(null);
    }

    @Override
    public synchronized Long crear(long idepol, String usuario, String observacion) {
        var p = polizas.keySet().stream().filter(pol -> pol.idepol() == idepol).findFirst();
        if (p.isEmpty() || polizas.get(p.get()).emitida) return null;
        long id = ++gestiones;
        pendientes.put(id, new Mejora(usuario, p.get(), new Pendiente(id,
            LocalDate.now(ZoneId.of("America/Tegucigalpa")).toString(), registro(idepol).cliente, 3)));
        return id;
    }

    @Override
    public synchronized boolean cerrar(long gestion, String usuario) {
        var m = pendientes.get(gestion);
        return m != null && m.usuario().equals(usuario) && pendientes.remove(gestion, m);
    }
}
