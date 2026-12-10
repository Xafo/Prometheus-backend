package hn.ficohsa.artemisa;

import static hn.ficohsa.artemisa.emisor.aplicacion.CompletarCliente.*;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import hn.ficohsa.artemisa.emisor.aplicacion.ClientesEmision.Cumplimiento;
import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza.Rechazo;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

@Repository
@org.springframework.context.annotation.Profile("!simulado")
public class AltaClientesEmisorOracle implements Repositorio {
    private static final Logger LOG = LoggerFactory.getLogger(AltaClientesEmisorOracle.class);
    private static final String J = "WSSO.PKG_CLIENTE_JURIDICO.";
    private static final String B = "WSSO.PKG_BPM.";
    private static final String E = "FICOHSA.PR_INT_EMISOR.";
    private static final String GENERICO = "Oracle no pudo completar la operación. Comunícate con soporte.";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final ProcedimientosOracle.Nulo NUMERO_NULO = new ProcedimientosOracle.Nulo(Types.NUMERIC);
    private static final ProcedimientosOracle.Nulo FECHA_NULA = new ProcedimientosOracle.Nulo(Types.DATE);
    private final ProcedimientosOracle oracle;

    AltaClientesEmisorOracle(ProcedimientosOracle oracle) { this.oracle = oracle; }

    @Override
    public Catalogo catalogo() {
        return new Catalogo(opciones(B + "sp_obtiene_estado_Civil"), opciones(B + "sp_obtiene_profesion"),
            opciones(B + "sp_obtiene_nai"), opciones(J + "sp_consultar_Profesioncli"), paises(B + "sp_obtiene_pais_ext"));
    }

    @Override
    public CatalogoJuridico catalogoJuridico() {
        return new CatalogoJuridico(opciones(J + "sp_obtiene_tip_per_ju"), opciones(J + "sp_consultar_TIPO_ACC"),
            opciones(J + "sp_consultar_TIPO_ACC_EP"), paises(J + "sp_obtiene_pais"));
    }

    private List<Opcion> opciones(String proc) {
        return oracle.cursor(proc, (r, n) -> new Opcion(texto(r, "CODLVAL"), texto(r, "DESCRIP")));
    }

    private List<Opcion> paises(String proc) {
        return oracle.cursor(proc, (r, n) -> new Opcion(texto(r, "CODPAIS"), texto(r, "DESCPAIS")));
    }

    @Override
    public Cumplimiento cumplimientoNombre(String nombre) {
        return switch (Objects.toString(oracle.texto(J + "CONSULTA_CLIENTE_NOMBRE", nombre), "").trim()) {
            case "0" -> Cumplimiento.LIBRE;
            case "2" -> Cumplimiento.PEP;
            default -> Cumplimiento.BLOQUEADO;
        };
    }

    @Override
    public String crearPersona(Persona p, String usuario, boolean colectiva) {
        boolean natural = "natural".equals(p.tipo());
        var nit = nulo(natural ? p.rtn() : p.carneResidencia());
        try {
            String salida;
            if (colectiva) {
                salida = oracle.texto(E + "CREAR_CLIENTE_WEB_ASEG", natural ? "L" : "E", p.primerNombre(), nulo(p.segundoNombre()),
                    p.primerApellido(), nulo(p.segundoApellido()), p.sexo(), p.paisNacimiento(), nit, p.tipoDocumento(),
                    nulo(p.documento()), fecha(p.fechaNacimiento()), fecha(p.vencimientoDocumento()), p.estadoCivil(),
                    p.profesion(), p.actividad(), p.origenRecursos(), nulo(p.lugarNacimiento()), nulo(p.conyuge()), nulo(p.empresa()),
                    nulo(p.departamentoLabora()), nulo(p.puestoLabora()), p.tiempoLaborar() == null ? NUMERO_NULO : p.tiempoLaborar(), null, usuario);
            } else if (natural) {
                salida = oracle.texto(E + "CREAR_CLIENTE_WEB", "L", p.primerNombre(), nulo(p.segundoNombre()), p.primerApellido(),
                    nulo(p.segundoApellido()), p.sexo(), p.paisNacimiento(), nit, p.tipoDocumento(), p.documento(), fecha(p.fechaNacimiento()),
                    p.estadoCivil(), p.profesion(), null, p.actividad(), p.origenRecursos(), nulo(p.lugarNacimiento()), nulo(p.conyuge()),
                    nulo(p.empresa()), nulo(p.departamentoLabora()), nulo(p.puestoLabora()),
                    p.tiempoLaborar() == null ? NUMERO_NULO : p.tiempoLaborar(), null, usuario);
            } else {
                salida = oracle.texto(E + "CREAR_CLIENTE_WEB_EXTRANJERO", "E", p.primerNombre(), nulo(p.segundoNombre()), p.primerApellido(),
                    nulo(p.segundoApellido()), p.sexo(), p.paisNacimiento(), nit, Integer.parseInt(p.tipoDocumento()),
                    nulo(p.documento()), Date.valueOf(p.fechaNacimiento()), p.vencimientoDocumento() == null ? FECHA_NULA : Date.valueOf(p.vencimientoDocumento()),
                    p.estadoCivil(), p.profesion(), p.actividad(), p.origenRecursos(), nulo(p.lugarNacimiento()), nulo(p.conyuge()),
                    nulo(p.empresa()), nulo(p.departamentoLabora()), nulo(p.puestoLabora()), Objects.toString(p.tiempoLaborar(), null));
            }
            return codigo(salida);
        } catch (DataAccessException e) {
            throw error("alta de persona", e);
        }
    }

    @Override
    public String crearJuridico(Empresa e) {
        try {
            return codigo(oracle.texto(J + "CREAR_CLIENTE_JURIDICO", e.tipoPersona(), e.razonSocial(), e.rtn(), 5, e.rtn(),
                e.actividadEconomica(), e.ventasAnuales().toPlainString(), e.totalActivos().toPlainString(),
                fecha(e.fechaConstitucion()), e.paisConstitucion()));
        } catch (DataAccessException error) {
            throw error("alta de persona jurídica", error);
        }
    }

    @Override
    public Contacto contacto(String id) {
        var direcciones = oracle.cursor(J + "SP_CONSULTA_DIRECCION_CLIENTE",
            (r, n) -> new DireccionGuardada(texto(r, "TIPODIR"), texto(r, "DIREC")), id);
        var telefonos = oracle.cursor(J + "SP_CONSULTA_TELEFONO_CLIENTE",
            (r, n) -> new Telefono(texto(r, "NUMTLF"), si(r, "INDPRINCIPAL")), id);
        var correos = oracle.cursor(J + "SP_CONSULTA_EMAIL_CLIENTE",
            (r, n) -> new Correo(texto(r, "EMAIL"), si(r, "INDPRINCIPAL"), si(r, "DP"), si(r, "PD")), id);
        return new Contacto(direcciones, telefonos, correos);
    }

    @Override
    public void guardarDireccion(String id, Direccion d) {
        try {
            String salida = oracle.texto(J + "CREAR_DIRECCION", id, d.tipo(), NUMERO_NULO, d.pais(), d.departamento(), d.ciudad(),
                d.municipio(), d.calle(), nulo(d.colonia()), d.edificio(), null);
            String resultado = Objects.toString(salida, "").trim();
            if (!"OK".equalsIgnoreCase(resultado)) throw rechazo("NO_GUARDADO", "No se pudo guardar la dirección.");
        } catch (DataAccessException e) {
            throw error("guardar dirección", e);
        }
    }

    @Override
    public void guardarTelefono(String id, Telefono p) {
        ejecutar("SP_INSERTA_TELEFONO", id, p.numero(), p.principal() ? 1 : 2);
    }

    @Override
    public void guardarCorreo(String id, Correo c) {
        ejecutar("SP_INSERTA_EMAIL_CLIENTE", id, c.correo(), c.principal() ? 1 : 2,
            c.documentosPago() ? 1 : 2, c.documentosPoliza() ? 1 : 2);
    }

    @Override
    public void guardarOtros(String id, Otros c) {
        ejecutar("SP_ACTUALIZA_CAMPOS_OTROS_CLIENTE", id, sn(c.apnfd()), c.calificacionRiesgo(), c.debidaDiligencia(),
            nulo(c.profesionApnfd()), sn(c.contratistaEstado()), sn(c.ong()));
    }

    @Override
    public List<String> activar(String id) {
        String salida = Objects.toString(oracle.texto(J + "SP_ACTIVA_CLIENTE", id), "").trim();
        if (!salida.isEmpty() && id.trim().equals(salida)) return List.of();
        var motivos = salida.replaceFirst("^-1\\s*\\|?", "").trim();
        if (motivos.isEmpty() || motivos.contains("ORA-") || motivos.startsWith("ERROR ACTIVANDO")) return List.of(GENERICO);
        return Arrays.stream(motivos.split("[\\r\\n;|]")).map(String::trim).filter(s -> !s.isEmpty()).distinct().limit(20).toList();
    }

    @Override
    public Juridico juridico(String id) {
        var representantes = oracle.cursor(J + "SP_CONSULTA_REPRE_LEGAL_CLIENTE",
            (r, n) -> new Representante(texto(r, "CODACCIONISTA"), texto(r, "ACCIONISTA")), id);
        var referencias = oracle.cursor(J + "SP_CONSULTA_REFERENCIA",
            (r, n) -> new Referencia(texto(r, "TIPO_REF"), texto(r, "TEXTO"), texto(r, "TELEFONOCONTACTO")), id);
        var proveedores = oracle.cursor(J + "SP_CONSULTA_PROVEEDOR",
            (r, n) -> new Proveedor(texto(r, "TEXTO"), texto(r, "TELEFONO")), id);
        var paises = oracle.cursor(J + "SP_CONSULTA_PAIS_OPERA",
            (r, n) -> new PaisOpera(texto(r, "CODPAIS"), texto(r, "CODESTADO")), id);
        return new Juridico(representantes, miembros(id, true), miembros(id, false), referencias, proveedores, paises);
    }

    private List<Miembro> miembros(String id, boolean propiedad) {
        return oracle.cursor(J + "sp_consultar_accionistaEP", (r, n) -> new Miembro(texto(r, "TIPOACCIONISTA"),
            texto(r, "NOMMIEMBRO"), texto(r, "IDENTMIEMBRO"), texto(r, "NACMIEMBRO"), texto(r, "NIVEL"),
            "S".equals(texto(r, "PEPMIEMBRO")), "S".equals(texto(r, "COTIZABOLSA")), propiedad ? decimal(texto(r, "PORCPART")) : null),
            id, propiedad ? "P" : "C");
    }

    @Override
    public void guardarRepresentante(String id, String representante) {
        ejecutar("SP_INSERTA_ACCIONISTA_RL", id, representante, null, FECHA_NULA);
    }

    @Override
    public void guardarMiembro(String id, Miembro m, boolean propiedad) {
        ejecutar("SP_INSERTA_ACCIONISTA_ESTRUCTURA", id, m.tipo(), m.nombre(), m.identificacion(), m.nacionalidad(),
            m.nivel(), sn(m.pep()), propiedad ? sn(m.cotizaBolsa()) : null, null,
            m.porcentaje() == null ? null : m.porcentaje().toPlainString());
    }

    @Override
    public void guardarReferencia(String id, Referencia r) {
        ejecutar("SP_INSERTA_REFERENCIA", id, r.tipo(), r.nombre(), nulo(r.telefono()));
    }

    @Override
    public void guardarProveedor(String id, Proveedor p) {
        ejecutar("SP_INSERTA_PROVEEDOR", id, p.nombre(), nulo(p.telefono()));
    }

    @Override
    public void guardarPais(String id, PaisOpera p) { ejecutar("SP_INSERTA_PAIS_OPERA", id, p.pais(), nulo(p.departamento())); }

    private void ejecutar(String procedimiento, Object... parametros) {
        try {
            oracle.llamar(J + procedimiento, parametros);
        } catch (DataAccessException e) {
            throw error(procedimiento, e);
        }
    }

    private static String codigo(String valor) {
        String limpio = Objects.toString(valor, "").trim();
        if (!limpio.matches("[0-9]{1,14}")) throw rechazo("NO_GUARDADO", "No se pudo crear el cliente.");
        return limpio;
    }

    private static Rechazo error(String operacion, DataAccessException e) {
        Throwable causa = e.getMostSpecificCause();
        LOG.warn("Falló {} durante el alta de cliente. Código Oracle {}.", operacion,
            causa instanceof SQLException sql ? sql.getErrorCode() : null);
        return rechazo("REGLA_NEGOCIO", GENERICO);
    }

    private static Rechazo rechazo(String codigo, String mensaje) { return new Rechazo(422, codigo, null, mensaje); }
    private static boolean si(ResultSet fila, String col) throws SQLException { return "SI".equalsIgnoreCase(texto(fila, col)); }
    private static String texto(ResultSet fila, String col) throws SQLException { return Objects.toString(fila.getString(col), "").trim(); }
    private static String nulo(String v) { return v == null || v.isBlank() ? null : v; }
    private static String sn(boolean v) { return v ? "S" : "N"; }
    private static String fecha(LocalDate fecha) { return fecha == null ? null : FECHA.format(fecha); }

    private static BigDecimal decimal(String v) {
        try { return new BigDecimal(v.replace(",", "")); }
        catch (NumberFormatException e) { return null; }
    }
}
