package hn.ficohsa.artemisa.emisor.aplicacion;

import static hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza.invalido;

import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador;
import hn.ficohsa.artemisa.cotizador.aplicacion.CatalogosCotizador.Opcion;
import hn.ficohsa.artemisa.emisor.aplicacion.ClientesEmision.Cumplimiento;
import hn.ficohsa.artemisa.emisor.aplicacion.EmitirPoliza.Rechazo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

public record CompletarCliente(Repositorio repo, ClientesEmision busqueda, CatalogosCotizador geografia) {
    public record Catalogo(List<Opcion> estadosCiviles, List<Opcion> profesiones, List<Opcion> actividades,
                           List<Opcion> profesionesApnfd, List<Opcion> paises) {}
    public record CatalogoJuridico(List<Opcion> tiposPersona, List<Opcion> tiposPropiedad,
                                  List<Opcion> tiposControl, List<Opcion> paises) {}
    public record Persona(String tipo, String primerNombre, String segundoNombre, String primerApellido, String segundoApellido,
                          String sexo, String paisNacimiento, String tipoDocumento, String documento, String rtn,
                          String carneResidencia, LocalDate fechaNacimiento, LocalDate vencimientoDocumento, String estadoCivil,
                          String conyuge, String profesion, String actividad, String origenRecursos, String lugarNacimiento,
                          String empresa, String departamentoLabora, String puestoLabora, Integer tiempoLaborar, Otros cumplimiento) {}
    public record Empresa(String tipoPersona, String razonSocial, String rtn, String actividadEconomica, BigDecimal ventasAnuales,
                          BigDecimal totalActivos, LocalDate fechaConstitucion, String paisConstitucion, Otros cumplimiento) {}
    public record Otros(boolean apnfd, String profesionApnfd, String calificacionRiesgo, String debidaDiligencia,
                        boolean contratistaEstado, boolean ong) {}
    public record Direccion(String tipo, String pais, String departamento, String ciudad, String municipio,
                            String colonia, String calle, String edificio) {}
    public record DireccionGuardada(String tipo, String direccion) {}
    public record Telefono(String numero, boolean principal) {}
    public record Correo(String correo, boolean principal, boolean documentosPago, boolean documentosPoliza) {}
    public record Contacto(List<DireccionGuardada> direcciones, List<Telefono> telefonos, List<Correo> correos) {}
    public record Representante(String codigo, String nombre) {}
    public record Miembro(String tipo, String nombre, String identificacion, String nacionalidad, String nivel,
                          boolean pep, boolean cotizaBolsa, BigDecimal porcentaje) {}
    public record MiembroSolicitud(String tipo, String nombre, String identificacion, String nacionalidad, Integer nivel,
                                   boolean pep, boolean cotizaBolsa, BigDecimal porcentaje) {}
    public record Referencia(String tipo, String nombre, String telefono) {}
    public record Proveedor(String nombre, String telefono) {}
    public record PaisOpera(String pais, String departamento) {}
    public record Juridico(List<Representante> representantes, List<Miembro> propiedad, List<Miembro> control,
                           List<Referencia> referencias, List<Proveedor> proveedores, List<PaisOpera> paisesOpera) {}
    public record Alta(BuscarClienteEmision.Cliente cliente, String aviso) {}

    public interface Repositorio {
        Catalogo catalogo();
        CatalogoJuridico catalogoJuridico();
        Cumplimiento cumplimientoNombre(String nombre);
        String crearPersona(Persona persona, String usuario, boolean colectiva);
        String crearJuridico(Empresa empresa);
        Contacto contacto(String codigo);
        Juridico juridico(String codigo);
        void guardarDireccion(String codigo, Direccion direccion);
        void guardarTelefono(String codigo, Telefono telefono);
        void guardarCorreo(String codigo, Correo correo);
        void guardarOtros(String codigo, Otros otros);
        List<String> activar(String codigo);
        void guardarRepresentante(String codigo, String representante);
        void guardarMiembro(String codigo, Miembro miembro, boolean propiedad);
        void guardarReferencia(String codigo, Referencia referencia);
        void guardarProveedor(String codigo, Proveedor proveedor);
        void guardarPais(String codigo, PaisOpera pais);
    }

    public Alta crearPersona(Persona s, String usuario, boolean colectiva) {
        var k = repo.catalogo();
        var tipo = texto(s.tipo()).toLowerCase(Locale.ROOT);
        exigir(Set.of("natural", "extranjero").contains(tipo), "tipo", "Elige el tipo de persona.");
        boolean natural = tipo.equals("natural");
        var documento = documento(s.documento());
        var carne = documento(s.carneResidencia());
        var rtn = documento(s.rtn());
        var tipoDoc = texto(s.tipoDocumento());
        var pais = mayus(s.paisNacimiento());
        if (natural) {
            exigir("1".equals(tipoDoc), "tipoDocumento", "Elige cédula de identidad.");
            exigir(documento.matches("[0-9]{13}"), "documento", "La identidad tiene 13 dígitos.");
            exigir(rtn.isEmpty() || rtn.matches("[0-9]{14}"), "rtn", "El RTN tiene 14 dígitos.");
            exigir(carne.isEmpty(), "carneResidencia", "El carné de residencia es solo para extranjeros.");
            exigir("340".equals(pais), "paisNacimiento", "Elige Honduras.");
            exigir(s.vencimientoDocumento() == null, "vencimientoDocumento", "Solo se pide para extranjeros.");
        } else {
            exigir(Set.of("21", "4", "20").contains(tipoDoc), "tipoDocumento", "Elige un tipo de documento extranjero.");
            exigir(!documento.isEmpty() || !carne.isEmpty(), "documento", "Escribe el pasaporte o el carné.");
            exigir(documento.isEmpty() || extranjero(documento), "documento", "El pasaporte tiene de 5 a 20 letras o números.");
            exigir(carne.isEmpty() || extranjero(carne), "carneResidencia", "El carné tiene de 5 a 20 letras o números.");
            exigir(rtn.isEmpty(), "rtn", "El RTN de un extranjero no se registra aquí.");
            exigir(s.vencimientoDocumento() == null || !s.vencimientoDocumento().isBefore(hoy()),
                "vencimientoDocumento", "El documento está vencido.");
        }
        fechaPasada(s.fechaNacimiento(), 1900, "fechaNacimiento");
        opcion(k.paises(), pais, "paisNacimiento");
        var sexo = mayus(s.sexo());
        exigir(Set.of("F", "M").contains(sexo), "sexo", "Elige el sexo.");
        var estado = mayus(s.estadoCivil());
        var profesion = mayus(s.profesion());
        var actividad = mayus(s.actividad());
        opcion(k.estadosCiviles(), estado, "estadoCivil");
        opcion(k.profesiones(), profesion, "profesion");
        opcion(k.actividades(), actividad, "actividad");
        var conyuge = nombre(s.conyuge(), "conyuge", false, 80);
        exigir(conyuge.isEmpty() || !Set.of("D", "U", "S").contains(estado), "conyuge", "No escribas cónyuge con ese estado civil.");
        exigir(s.tiempoLaborar() == null || (s.tiempoLaborar() >= 0 && s.tiempoLaborar() <= 80),
            "tiempoLaborar", "Escribe los años de trabajo entre 0 y 80.");
        var p = new Persona(tipo, nombre(s.primerNombre(), "primerNombre", true, 50),
            nombre(s.segundoNombre(), "segundoNombre", false, 50), nombre(s.primerApellido(), "primerApellido", true, 50),
            nombre(s.segundoApellido(), "segundoApellido", false, 50), sexo, pais, tipoDoc, documento, rtn, carne, s.fechaNacimiento(),
            s.vencimientoDocumento(), estado, conyuge, profesion, actividad, campo(s.origenRecursos(), "origenRecursos", true, 200),
            campo(s.lugarNacimiento(), "lugarNacimiento", false, 100), campo(s.empresa(), "empresa", false, 100),
            campo(s.departamentoLabora(), "departamentoLabora", false, 100), campo(s.puestoLabora(), "puestoLabora", false, 100),
            s.tiempoLaborar(), validarOtros(s.cumplimiento(), k));
        var completo = Stream.of(p.primerNombre(), p.segundoNombre(), p.primerApellido(), p.segundoApellido())
            .filter(n -> !n.isEmpty()).reduce((a, b) -> a + " " + b).orElseThrow();
        verificarAlta(completo, Stream.of(documento, carne).filter(d -> !d.isEmpty()).distinct().toList());
        var codigo = repo.crearPersona(p, usuario, colectiva);
        return alta(codigo, completo, documento.isEmpty() ? carne : documento, tipo, p.cumplimiento());
    }

    public Alta crearJuridico(Empresa s) {
        var k = repo.catalogoJuridico();
        var tipo = mayus(s.tipoPersona());
        var pais = mayus(s.paisConstitucion());
        opcion(k.tiposPersona(), tipo, "tipoPersona");
        opcion(k.paises(), pais, "paisConstitucion");
        String rtn = documento(s.rtn());
        exigir(rtn.matches("[0-9]{14}"), "rtn", "El RTN tiene 14 dígitos.");
        fechaPasada(s.fechaConstitucion(), 1800, "fechaConstitucion");
        var razon = campo(s.razonSocial(), "razonSocial", true, 150);
        var empresa = new Empresa(tipo, razon, rtn, campo(s.actividadEconomica(), "actividadEconomica", true, 100),
            monto(s.ventasAnuales(), "ventasAnuales"), monto(s.totalActivos(), "totalActivos"), s.fechaConstitucion(),
            pais, validarOtros(s.cumplimiento(), repo.catalogo()));
        verificarAlta(razon, List.of(rtn));
        return alta(repo.crearJuridico(empresa), razon, rtn, "juridico", empresa.cumplimiento());
    }

    private Alta alta(String codigo, String nombre, String documento, String tipo, Otros otros) {
        String aviso = null;
        try {
            repo.guardarOtros(codigo, otros);
        } catch (Rechazo e) {
            aviso = "El cliente se creó. Intenta guardar los datos de cumplimiento de nuevo antes de activarlo.";
        }
        return new Alta(new BuscarClienteEmision.Cliente(codigo, nombre, documento, tipo, "VAL"), aviso);
    }

    private void verificarAlta(String nombre, List<String> docs) {
        docs.forEach(d -> libre(busqueda.verificarCumplimiento(d)));
        libre(repo.cumplimientoNombre(nombre));
        if (docs.stream().anyMatch(d -> busqueda.buscar(d).isPresent()))
            throw new Rechazo(409, "CLIENTE_EXISTE", null, "Ya existe un cliente con ese documento. Búscalo para continuar.");
    }

    public List<Opcion> geografia(String pais, String depto, String ciudad, String municipio) {
        var valores = new String[]{pais, depto, ciudad, municipio};
        int niveles = 0;
        while (niveles < valores.length && !texto(valores[niveles]).isEmpty()) {
            exigir(valores[niveles].matches("[A-Za-z0-9-]{1,12}"), "geografia", "Indica los códigos de la dirección.");
            niveles++;
        }
        exigir(niveles > 0, "pais", "Indica el país.");
        for (int i = niveles; i < valores.length; i++) {
            exigir(texto(valores[i]).isEmpty(), "geografia", "Indica país, departamento, ciudad y municipio en orden.");
        }
        return switch (niveles) {
            case 1 -> geografia.departamentos(pais);
            case 2 -> geografia.ciudades(pais, depto);
            case 3 -> geografia.municipios(pais, depto, ciudad);
            default -> geografia.zonas(pais, depto, ciudad, municipio);
        };
    }

    public Contacto direccion(String codigo, Direccion s) {
        var tipo = mayus(s.tipo());
        var pais = mayus(s.pais());
        var depto = mayus(s.departamento());
        var ciudad = mayus(s.ciudad());
        var municipio = mayus(s.municipio());
        var colonia = mayus(s.colonia());
        exigir(Set.of("C", "R", "T").contains(tipo), "tipo", "Elige el tipo de dirección.");
        opcion(repo.catalogo().paises(), pais, "pais");
        opcion(geografia(pais, null, null, null), depto, "departamento");
        opcion(geografia(pais, depto, null, null), ciudad, "ciudad");
        opcion(geografia(pais, depto, ciudad, null), municipio, "municipio");
        if (!colonia.isEmpty()) opcion(geografia(pais, depto, ciudad, municipio), colonia, "colonia");
        repo.guardarDireccion(codigo, new Direccion(tipo, pais, depto, ciudad, municipio, colonia,
            campo(s.calle(), "calle", true, 150), campo(s.edificio(), "edificio", true, 150)));
        return repo.contacto(codigo);
    }

    public Contacto telefono(String codigo, Telefono s) {
        var n = telefono(s.numero(), "numero", true);
        long antes = repo.contacto(codigo).telefonos().stream().filter(t -> n.equals(t.numero())).count();
        repo.guardarTelefono(codigo, new Telefono(n, s.principal()));
        var c = repo.contacto(codigo);
        if (c.telefonos().stream().filter(t -> n.equals(t.numero())).count() <= antes) throw noGuardado("teléfono");
        return c;
    }

    public Contacto correo(String codigo, Correo s) {
        var email = texto(s.correo()).toLowerCase(Locale.ROOT);
        exigir(email.length() <= 100 && email.matches("[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}"),
            "correo", "Escribe un correo válido.");
        long antes = repo.contacto(codigo).correos().stream().filter(c -> email.equalsIgnoreCase(c.correo())).count();
        repo.guardarCorreo(codigo, new Correo(email, s.principal(), s.documentosPago(), s.documentosPoliza()));
        var c = repo.contacto(codigo);
        if (c.correos().stream().filter(r -> email.equalsIgnoreCase(r.correo())).count() <= antes) throw noGuardado("correo");
        return c;
    }

    public void otros(String codigo, Otros otros) { repo.guardarOtros(codigo, validarOtros(otros, repo.catalogo())); }

    public List<String> activar(String codigo, boolean juridico) {
        if (juridico) {
            var j = repo.juridico(codigo);
            if (j.propiedad().isEmpty() && j.control().isEmpty()) {
                return List.of("Agrega al menos un accionista o un miembro de la estructura de control.");
            }
        }
        return repo.activar(codigo);
    }

    public Juridico representante(String codigo, String tipo, String documento) {
        exigir("identidad".equals(tipo) || "extranjero".equals(tipo), "tipo", "El representante legal debe ser una persona.");
        var doc = DocumentoEmisor.normalizar(tipo, documento).orElseThrow(() -> invalido("documento", "Escribe un documento válido."));
        if (busqueda.verificarCumplimiento(doc) == Cumplimiento.BLOQUEADO) throw restringido();
        var r = busqueda.buscar(doc).orElseThrow(() -> new Rechazo(422, "REPRESENTANTE_NO_EXISTE", null,
            "No encontramos un cliente con ese documento. Créalo primero."));
        var representante = r.codigo();
        if (sinCeros(codigo).equals(sinCeros(representante)) || !Set.of("L", "M", "E").contains(mayus(r.tipoPersona()))) {
            throw new Rechazo(422, "REPRESENTANTE_NO_VALIDO", null, "El representante legal debe ser una persona distinta del cliente.");
        }
        if (repo.juridico(codigo).representantes().stream().anyMatch(f -> sinCeros(f.codigo()).equals(sinCeros(representante)))) {
            throw new Rechazo(409, "YA_AGREGADO", null, "Ese representante legal ya está agregado.");
        }
        repo.guardarRepresentante(codigo, representante);
        return repo.juridico(codigo);
    }

    public Juridico miembro(String codigo, MiembroSolicitud s, boolean propiedad) {
        var k = repo.catalogoJuridico();
        var tipo = mayus(s.tipo());
        var nombre = campo(s.nombre(), "nombre", true, 100);
        var documento = documento(s.identificacion());
        var pais = mayus(s.nacionalidad());
        opcion(propiedad ? k.tiposPropiedad() : k.tiposControl(), tipo, "tipo");
        opcion(k.paises(), pais, "nacionalidad");
        exigir(extranjero(documento), "identificacion", "La identificación tiene de 5 a 20 letras o números.");
        if (propiedad) {
            exigir(s.nivel() != null && s.nivel() >= 1 && s.nivel() <= 10, "nivel", "Escribe el nivel entre 1 y 10.");
            var p = s.porcentaje();
            exigir(p != null && p.signum() > 0 && p.compareTo(BigDecimal.valueOf(100)) <= 0 && p.stripTrailingZeros().scale() <= 2,
                "porcentaje", "Indica un porcentaje mayor que 0 y hasta 100, con dos decimales.");
        }
        var porDocumento = busqueda.verificarCumplimiento(documento);
        var porNombre = repo.cumplimientoNombre(nombre);
        if (porDocumento == Cumplimiento.BLOQUEADO || porNombre == Cumplimiento.BLOQUEADO) throw restringido();
        repo.guardarMiembro(codigo, new Miembro(tipo, nombre, documento, pais, propiedad ? s.nivel().toString() : null,
            s.pep() || porDocumento == Cumplimiento.PEP || porNombre == Cumplimiento.PEP, s.cotizaBolsa(),
            propiedad ? s.porcentaje() : null), propiedad);
        return repo.juridico(codigo);
    }

    public Juridico referencia(String codigo, Referencia s) {
        exigir("001".equals(s.tipo()) || "002".equals(s.tipo()), "tipo", "Elige el tipo de referencia.");
        repo.guardarReferencia(codigo, new Referencia(s.tipo(), campo(s.nombre(), "nombre", true, 100),
            telefono(s.telefono(), "telefono", false)));
        return repo.juridico(codigo);
    }

    public Juridico proveedor(String codigo, Proveedor s) {
        repo.guardarProveedor(codigo, new Proveedor(campo(s.nombre(), "nombre", true, 100), telefono(s.telefono(), "telefono", false)));
        return repo.juridico(codigo);
    }

    public Juridico pais(String codigo, PaisOpera s) {
        var pais = mayus(s.pais());
        var depto = mayus(s.departamento());
        opcion(repo.catalogoJuridico().paises(), pais, "pais");
        if (!depto.isEmpty()) opcion(geografia(pais, null, null, null), depto, "departamento");
        repo.guardarPais(codigo, new PaisOpera(pais, depto));
        return repo.juridico(codigo);
    }

    private static Otros validarOtros(Otros s, Catalogo k) {
        exigir(s != null, "cumplimiento", "Completa los datos de cumplimiento.");
        String profesion = mayus(s.profesionApnfd());
        if (s.apnfd()) opcion(k.profesionesApnfd(), profesion, "cumplimiento.profesionApnfd");
        else exigir(profesion.isEmpty(), "cumplimiento.profesionApnfd", "La profesión APNFD es solo para clientes APNFD.");
        var riesgo = s.calificacionRiesgo() == null ? (s.apnfd() ? "ALTA" : "BAJA") : mayus(s.calificacionRiesgo());
        var diligencia = s.debidaDiligencia() == null ? (s.apnfd() ? "I" : "N") : mayus(s.debidaDiligencia());
        exigir(Set.of("ALTA", "BAJA").contains(riesgo), "cumplimiento.calificacionRiesgo", "Indica una calificación de riesgo válida.");
        exigir(Set.of("N", "I").contains(diligencia), "cumplimiento.debidaDiligencia", "Indica la debida diligencia.");
        return new Otros(s.apnfd(), profesion, riesgo, diligencia, s.contratistaEstado(), s.ong());
    }

    private static void libre(Cumplimiento resultado) {
        if (resultado == Cumplimiento.BLOQUEADO) throw restringido();
        if (resultado == Cumplimiento.PEP) throw new Rechazo(422, "PEP", null,
            "Cliente PEP: necesita el visto bueno del oficial de negocios antes de crearlo.");
    }

    private static Rechazo restringido() { return new Rechazo(422, "CUMPLIMIENTO", null, "La persona tiene una restricción de cumplimiento."); }
    private static Rechazo noGuardado(String tipo) { return new Rechazo(422, "NO_GUARDADO", null, "No se pudo guardar el " + tipo + "."); }

    private static BigDecimal monto(BigDecimal monto, String campo) {
        exigir(monto != null && monto.signum() >= 0 && monto.compareTo(new BigDecimal("1000000000000")) < 0 &&
            monto.stripTrailingZeros().scale() <= 2, campo, "Escribe un monto válido con hasta dos decimales.");
        return monto;
    }

    private static void fechaPasada(LocalDate fecha, int minimo, String campo) {
        exigir(fecha != null && !fecha.isBefore(LocalDate.of(minimo, 1, 1)) && !fecha.isAfter(hoy()), campo, "Escribe una fecha válida.");
    }

    private static void opcion(List<Opcion> opciones, String codigo, String campo) {
        exigir(!codigo.isEmpty() && opciones.stream().anyMatch(o -> codigo.equals(o.codigo())), campo, "Elige una opción de la lista.");
    }

    private static String nombre(String valor, String campo, boolean requerido, int limite) {
        var resultado = campo(valor, campo, requerido, limite);
        exigir(resultado.isEmpty() || resultado.matches("[\\p{L}\\p{M} .’'-]+"), campo, "Escribe un nombre válido.");
        return resultado;
    }

    private static String campo(String valor, String campo, boolean requerido, int limite) {
        var v = mayus(valor);
        exigir((!requerido || !v.isEmpty()) && v.length() <= limite && v.chars().noneMatch(Character::isISOControl),
            campo, "Escribe un valor de hasta " + limite + " caracteres.");
        return v;
    }

    private static String telefono(String valor, String campo, boolean requerido) {
        var v = documento(valor);
        exigir((!requerido && v.isEmpty()) || v.matches("[0-9]{8,15}"), campo, "Escribe de 8 a 15 dígitos.");
        return v;
    }

    private static LocalDate hoy() { return LocalDate.now(ZoneId.of("America/Tegucigalpa")); }
    private static String sinCeros(String v) { return texto(v).replaceFirst("^0+", ""); }
    private static String texto(String v) { return Objects.toString(v, "").trim(); }
    private static String mayus(String v) { return texto(v).toUpperCase(Locale.ROOT); }
    private static String documento(String v) { return mayus(v).replaceAll("(?U)[\\s-]", ""); }
    private static boolean extranjero(String v) { return v.matches("[A-Z0-9]{5,20}"); }

    private static void exigir(boolean condicion, String campo, String mensaje) {
        if (!condicion) throw invalido(campo, mensaje);
    }
}
