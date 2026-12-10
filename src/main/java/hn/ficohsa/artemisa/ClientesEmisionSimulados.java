package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.emisor.aplicacion.CompletarCliente.*;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import hn.ficohsa.artemisa.emisor.aplicacion.ClientesEmision;
import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("simulado")
final class ClientesEmisionSimulados implements ClientesEmision, Repositorio {
    private static final List<Opcion> PAISES = List.of(new Opcion("340", "Honduras"), new Opcion("840", "Estados Unidos"));
    private final AtomicLong secuencia = new AtomicLong(100);
    private final Map<String, Datos> codigos = new ConcurrentHashMap<>();
    private final Map<String, Datos> documentos = new ConcurrentHashMap<>();

    private static final class Datos {
        final Cliente cliente;
        volatile String estado;
        final List<DireccionGuardada> direcciones = new ArrayList<>();
        final List<Telefono> telefonos = new ArrayList<>();
        final List<Correo> correos = new ArrayList<>();
        final List<Representante> representantes = new ArrayList<>();
        final List<Miembro> propiedad = new ArrayList<>();
        final List<Miembro> control = new ArrayList<>();
        final List<Referencia> referencias = new ArrayList<>();
        final List<Proveedor> proveedores = new ArrayList<>();
        final List<PaisOpera> paises = new ArrayList<>();

        Datos(Cliente cliente, String estado) { this.cliente = cliente; this.estado = estado; }
    }

    ClientesEmisionSimulados() {
        semilla("0801199012345", "Cliente natural de prueba", "L", "ACT");
        semilla("08019001234567", "Empresa de prueba", "J", "ACT");
        semilla("A1234567", "Cliente extranjero de prueba", "E", "ACT");
        semilla("0801199500003", "Cliente pendiente de activar", "L", "VAL");
    }

    private void semilla(String doc, String nombre, String tipo, String estado) {
        var c = alta(doc, nombre, tipo, estado);
        if ("ACT".equals(estado)) c.direcciones.add(new DireccionGuardada("C", "Dirección de prueba"));
    }

    private Datos alta(String doc, String nombre, String tipo, String estado) {
        var codigo = Long.toString(secuencia.incrementAndGet());
        var dato = new Datos(new Cliente(codigo, nombre, doc, tipo), estado);
        if (documentos.putIfAbsent(doc, dato) != null)
            throw new EmitirPoliza.Rechazo(409, "CLIENTE_EXISTE", null, "Ya existe un cliente con ese documento.");
        codigos.put(codigo, dato);
        return dato;
    }

    @Override
    public Cumplimiento verificarCumplimiento(String doc) {
        return switch (doc) {
            case "0801198800001" -> Cumplimiento.PEP;
            case "0801197700002" -> Cumplimiento.BLOQUEADO;
            default -> Cumplimiento.LIBRE;
        };
    }

    @Override
    public Optional<Cliente> buscar(String doc) { return Optional.ofNullable(documentos.get(doc)).map(c -> c.cliente); }
    @Override
    public Optional<String> estado(String codigo) { return Optional.ofNullable(codigos.get(codigo)).map(c -> c.estado); }
    @Override
    public Catalogo catalogo() {
        return new Catalogo(List.of(new Opcion("S", "Soltero"), new Opcion("C", "Casado")), List.of(new Opcion("001", "Profesional")),
            List.of(new Opcion("001", "Comercio")), List.of(new Opcion("001", "APNFD de prueba")), PAISES);
    }

    @Override
    public CatalogoJuridico catalogoJuridico() {
        return new CatalogoJuridico(List.of(new Opcion("J", "Sociedad")), List.of(new Opcion("AC", "Accionista")),
            List.of(new Opcion("GD", "Gerencia")), PAISES);
    }

    @Override
    public Cumplimiento cumplimientoNombre(String n) {
        if (n.contains("LISTADO")) return Cumplimiento.BLOQUEADO;
        return n.contains("EXPUESTO") ? Cumplimiento.PEP : Cumplimiento.LIBRE;
    }

    @Override
    public synchronized String crearPersona(Persona p, String usuario, boolean colectiva) {
        var doc = p.documento().isEmpty() ? p.carneResidencia() : p.documento();
        if (!p.carneResidencia().isEmpty() && documentos.containsKey(p.carneResidencia()))
            throw new EmitirPoliza.Rechazo(409, "CLIENTE_EXISTE", null, "Ya existe un cliente con ese documento.");
        var c = alta(doc, p.primerNombre() + " " + p.primerApellido(), "natural".equals(p.tipo()) ? "L" : "E", "VAL");
        if (!p.carneResidencia().isEmpty()) documentos.put(p.carneResidencia(), c);
        return c.cliente.codigo();
    }

    @Override
    public synchronized String crearJuridico(Empresa e) { return alta(e.rtn(), e.razonSocial(), e.tipoPersona(), "VAL").cliente.codigo(); }

    @Override
    public synchronized Contacto contacto(String id) {
        var c = obtener(id);
        return new Contacto(List.copyOf(c.direcciones), List.copyOf(c.telefonos), List.copyOf(c.correos));
    }

    @Override
    public synchronized Juridico juridico(String id) {
        var c = obtener(id);
        return new Juridico(List.copyOf(c.representantes), List.copyOf(c.propiedad), List.copyOf(c.control),
            List.copyOf(c.referencias), List.copyOf(c.proveedores), List.copyOf(c.paises));
    }

    @Override
    public synchronized void guardarDireccion(String id, Direccion d) {
        obtener(id).direcciones.add(new DireccionGuardada(d.tipo(), d.calle() + ", " + d.edificio()));
    }

    @Override
    public synchronized void guardarTelefono(String id, Telefono t) {
        if (!"00000000".equals(t.numero())) obtener(id).telefonos.add(t);
    }

    @Override
    public synchronized void guardarCorreo(String id, Correo c) {
        if (!c.correo().endsWith("@falla.hn")) obtener(id).correos.add(c);
    }

    @Override
    public void guardarOtros(String id, Otros c) { obtener(id); }

    @Override
    public synchronized List<String> activar(String id) {
        var c = obtener(id);
        var motivos = new ArrayList<String>();
        if (c.direcciones.isEmpty()) motivos.add("Agrega una dirección.");
        if (c.telefonos.isEmpty()) motivos.add("Agrega un teléfono.");
        if (motivos.isEmpty()) c.estado = "ACT";
        return motivos;
    }

    @Override
    public synchronized void guardarRepresentante(String id, String rep) {
        var r = obtener(rep).cliente;
        obtener(id).representantes.add(new Representante(r.codigo(), r.nombre()));
    }

    @Override
    public synchronized void guardarMiembro(String id, Miembro m, boolean propiedad) {
        var c = obtener(id);
        var lista = propiedad ? c.propiedad : c.control;
        if (propiedad && lista.stream().map(Miembro::porcentaje).reduce(m.porcentaje(), BigDecimal::add).compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new EmitirPoliza.Rechazo(422, "REGLA_NEGOCIO", null, "La participación total excede el 100 %.");
        }
        lista.add(m);
    }

    @Override public synchronized void guardarReferencia(String id, Referencia r) { obtener(id).referencias.add(r); }
    @Override public synchronized void guardarProveedor(String id, Proveedor p) { obtener(id).proveedores.add(p); }
    @Override public synchronized void guardarPais(String id, PaisOpera p) { obtener(id).paises.add(p); }

    private Datos obtener(String id) {
        var cliente = codigos.get(id);
        if (cliente == null) throw new EmitirPoliza.Rechazo(404, "CLIENTE_NO_VALIDO", null, "No encontramos el cliente.");
        return cliente;
    }
}
