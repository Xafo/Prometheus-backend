package hn.ficohsa.artemisa.emisor.aplicacion;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

public record EmitirPoliza(Repositorio repositorio, CatalogosCotizador catalogos) {
    public record Titular(String codigo, boolean activo, boolean juridico) {}
    public record Contexto(String usuario, String intermediario) {}
    public record Plan(long idEmiWeb, String producto, String descProducto, String plan, String revision, String descPlan) {}
    public record Solicitud(long idEmiWeb, String oficinaEmision, String oficinaSuscripcion, String moneda,
                            LocalDate inicioVigencia, int direccionCobro) {}
    public record Poliza(long idepol, String numero, int certificado) {}
    public record Expediente(Poliza poliza, String cliente, Plan plan, String moneda, boolean colectiva, Long gestion) {}
    public record FormaPago(String codigo, String nombre, int giros) {}
    public record Prima(boolean calculada, String moneda, BigDecimal neta, BigDecimal gastos, BigDecimal recargos,
                        BigDecimal impuesto, BigDecimal total, String formaPago, BigDecimal primeraCuota,
                        int cuotasRestantes, BigDecimal montoCuota) {
        public static Prima vacia(String moneda) {
            var cero = BigDecimal.ZERO;
            return new Prima(false, moneda, cero, cero, cero, cero, cero, "", cero, 0, cero);
        }

        public Prima enForma(String forma) {
            return new Prima(calculada, moneda, neta, gastos, recargos, impuesto, total, forma, primeraCuota, cuotasRestantes, montoCuota);
        }
    }

    public record Tarifa(String formaPago, Prima prima) {}
    public record Direccion(int numero, String direccion) {}
    public record Beneficiario(String codigo, String descripcion, BigDecimal monto) {}
    public record Beneficiarios(List<CatalogosCotizador.Opcion> opciones, Beneficiario guardado) {}
    public record Emision(boolean exito, String numero, int certificado, Long operacion, Boolean gestionCerrada, String mensaje) {}

    public interface Repositorio {
        List<Plan> planes(Contexto contexto);
        List<Direccion> direcciones(String cliente);
        Poliza crear(String cliente, Solicitud solicitud, boolean colectiva);
        List<FormaPago> formas(long idepol);
        Prima tarificar(Expediente expediente, String plan, String modalidad);
        Prima prima(Expediente expediente);
        Emision emitir(Expediente expediente, String plan, String modalidad);
        Beneficiarios beneficiarios(long idepol);
        void guardarBeneficiario(long idepol, String codigo, BigDecimal monto);
    }

    public static final class Rechazo extends RuntimeException {
        private final int estado;
        private final String codigo;
        private final String campo;

        public Rechazo(int estado, String codigo, String campo, String mensaje) {
            super(mensaje);
            this.estado = estado;
            this.codigo = codigo;
            this.campo = campo;
        }

        public int estado() { return estado; }
        public String codigo() { return codigo; }
        public String campo() { return campo; }
    }

    public Expediente crear(Contexto contexto, Titular ficha, Solicitud s, boolean colectiva) {
        if (!ficha.activo()) throw new Rechazo(409, "CLIENTE_NO_ACTIVO", null, "Activa al cliente antes de crear la póliza.");
        var plan = repositorio.planes(contexto).stream().filter(p -> p.idEmiWeb() == s.idEmiWeb()).findFirst()
            .orElseThrow(() -> invalido("idEmiWeb", "Elige un plan de la lista."));
        var oficinas = catalogos.sucursales();
        if (oficinas.stream().noneMatch(o -> Objects.equals(o.codigo(), s.oficinaEmision())))
            throw invalido("oficinaEmision", "Elige una oficina de emisión de la lista.");
        if (oficinas.stream().noneMatch(o -> Objects.equals(o.codigo(), s.oficinaSuscripcion())))
            throw invalido("oficinaSuscripcion", "Elige una oficina de suscripción de la lista.");
        if (catalogos.monedas(plan.producto()).stream().noneMatch(m -> Objects.equals(m.codigo(), s.moneda())))
            throw invalido("moneda", "Elige una moneda de la lista.");
        var hoy = LocalDate.now(ZoneId.of("America/Tegucigalpa"));
        if (s.inicioVigencia() == null || s.inicioVigencia().isBefore(hoy.minusDays(5)))
            throw invalido("inicioVigencia", "El inicio de vigencia puede ser, como mucho, de hace 5 días.");
        if (repositorio.direcciones(ficha.codigo()).stream().noneMatch(d -> d.numero() == s.direccionCobro()))
            throw invalido("direccionCobro", "Elige una dirección de cobro de la lista.");
        return new Expediente(repositorio.crear(ficha.codigo(), s, colectiva), ficha.codigo(), plan, s.moneda(), colectiva, null);
    }

    public Tarifa tarificar(Expediente e, String codigo) {
        var forma = forma(e, codigo);
        var partes = forma.codigo().split("-");
        var prima = repositorio.tarificar(e, partes[0], partes[1]);
        return new Tarifa(codigo, prima.calculada() ? prima.enForma(forma.nombre()) : null);
    }

    public Emision emitir(Expediente e, String codigo) {
        var forma = forma(e, codigo);
        var partes = forma.codigo().split("-");
        return repositorio.emitir(e, partes[0], partes[1]);
    }

    public Beneficiarios beneficiarios(Expediente e) {
        if (e.colectiva()) throw new Rechazo(409, "BENEFICIARIO_COLECTIVA", null, "El endoso financiero corresponde a la póliza colectiva.");
        return repositorio.beneficiarios(e.poliza().idepol());
    }

    public Beneficiarios guardarBeneficiario(Expediente e, String codigo, BigDecimal monto) {
        var actual = beneficiarios(e);
        if (monto == null || monto.signum() < 0 || monto.compareTo(new BigDecimal("999999999.99")) > 0
            || monto.stripTrailingZeros().scale() > 2) throw invalido("monto", "Elige un monto válido con hasta dos decimales.");
        if (actual.opciones().stream().noneMatch(o -> Objects.equals(o.codigo(), codigo))) {
            throw invalido("codigo", "Elige un beneficiario de la lista.");
        }
        repositorio.guardarBeneficiario(e.poliza().idepol(), codigo, monto);
        return repositorio.beneficiarios(e.poliza().idepol());
    }

    private FormaPago forma(Expediente e, String codigo) {
        var formas = repositorio.formas(e.poliza().idepol());
        if (formas.isEmpty()) throw new Rechazo(409, "DATOS_INCOMPLETOS", null, "Completa y guarda los datos particulares.");
        return formas.stream().filter(f -> Objects.equals(f.codigo(), codigo) && f.codigo() != null
            && f.codigo().matches("[A-Za-z0-9]{1,20}-[A-Za-z0-9]{1,20}")).findFirst()
            .orElseThrow(() -> invalido("formaPago", "Elige una forma de pago de la lista."));
    }

    public static Rechazo invalido(String campo, String mensaje) { return new Rechazo(400, null, campo, mensaje); }
}
