package hn.ficohsa.artemisa;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@ActiveProfiles("simulado")
@SpringBootTest
@AutoConfigureMockMvc
class ApiSimuladaTest {
    private static final String EMISOR = "/api/intermediario/emisor";
    private static final String POLIZAS = EMISOR + "/polizas";
    private static final String CLIENTES = EMISOR + "/clientes";
    private static final String COTIZACIONES = "/api/intermediario/cotizaciones";
    private static final String COTIZADOR = COTIZACIONES + "/cotizador/cotizaciones";
    private static final String ADMIN = "/api/cotizador-publico/admin";
    private static final String VALORES = """
        {"valores":{"CAMPO1":"Prueba","CAMPO2":"100000","CAMPO3":"2026-12-04","CAMPO4":"P","CAMPO5":"A"}}
        """;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) throws Exception {
        var carpeta = Files.createTempDirectory("prometheus-pruebas-");
        registro.add("ARTEMISA_COTIZADOR_PUBLICO_CARPETA", carpeta::toString);
    }

    @Test
    void cotizaTarificaYExportaPorLaBandeja() throws Exception {
        var sesion = entrar("inter.demo", "127.0.0.2");
        var creada = solicitud(post(COTIZADOR).session(sesion), """
            {"plan":"RTEC-001-001","moneda":"L","sucursal":"001","puntoServicio":"100",
             "identidad":"0801199012345","nombre":"Cliente de prueba"}
            """).andExpect(status().isCreated());
        var id = leer(creada).get("idepol").asLong();
        var ruta = COTIZADOR + "/" + id;
        mvc.perform(get(ruta + "/datos-particulares").session(sesion)).andExpect(status().isOk())
            .andExpect(jsonPath("$.certificado").value(1));
        solicitud(put(ruta + "/certificados/1/datos-particulares").session(sesion), VALORES)
            .andExpect(status().isOk()).andExpect(jsonPath("$.existe").value(true));
        solicitud(post(ruta + "/certificados/1/inventario").session(sesion), """
            {"grupo":"1","nombre":"Servidor de prueba","valor":12000}
            """).andExpect(status().isOk()).andExpect(jsonPath("$[0].descripcion").value("Inventario general"));
        mvc.perform(get(ruta + "/formas-pago").session(sesion)).andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)));
        solicitud(post(ruta + "/tarificar").session(sesion), "{\"formaPago\":\"000001-0\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2300));
        mvc.perform(get(COTIZACIONES + "/bandeja/exportar").session(sesion)).andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        solicitud(post(COTIZACIONES + "/cotizaciones/" + id + "/correo").session(sesion), "{\"correo\":\"demo@example.com\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.enviado").value(true));
        var otro = entrar("omer.demo", "127.0.0.3");
        mvc.perform(get(ruta).session(otro)).andExpect(status().isNotFound());
    }

    @Test
    void terminaEmisionYVerificaCumplimientoYPropiedad() throws Exception {
        var sesion = entrar("inter.demo", "127.0.0.4");
        buscar(sesion, "0801198800001").andExpect(jsonPath("$.estado").value("pep"));
        buscar(sesion, "0801197700002").andExpect(jsonPath("$.estado").value("bloqueado"));
        buscar(sesion, "123").andExpect(status().isBadRequest());
        var cliente = leer(buscar(sesion, "0801199500003").andExpect(jsonPath("$.cliente.estado").value("VAL")));
        String ficha = cliente.get("ficha").asText();
        solicitud(post(CLIENTES + "/activar").session(sesion).header("X-Cliente-Emision", ficha), "{}")
            .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.motivos", hasSize(2)));
        solicitud(post(CLIENTES + "/direcciones").session(sesion).header("X-Cliente-Emision", ficha), """
            {"tipo":"C","pais":"340","departamento":"08","ciudad":"01","municipio":"01","calle":"Calle de prueba","edificio":"Casa"}
            """).andExpect(status().isOk());
        solicitud(post(CLIENTES + "/telefonos").session(sesion).header("X-Cliente-Emision", ficha), "{\"numero\":\"22220001\"}")
            .andExpect(status().isOk());
        ficha = leer(solicitud(post(CLIENTES + "/activar").session(sesion).header("X-Cliente-Emision", ficha), "{}")
            .andExpect(status().isOk())).get("ficha").asText();
        String expediente = crearPoliza(sesion, ficha, 101);
        guardarDatos(sesion, expediente);
        pagar(sesion, expediente);
        var solicitudMejora = solicitud(post(POLIZAS + "/mejoras").session(sesion).header("X-Expediente-Emision", expediente),
            "{\"observacion\":\"Solicito una mejora de prueba\"}").andExpect(status().isOk());
        long gestion = leer(solicitudMejora).get("gestion").asLong();
        solicitud(post(POLIZAS + "/emitir").session(sesion).header("X-Expediente-Emision", expediente), "{\"formaPago\":\"000001-0\"}")
            .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("GESTION_PENDIENTE"));
        var retomada = leer(solicitud(post(EMISOR + "/mejoras/" + gestion + "/retomar").session(sesion), "{}")
            .andExpect(status().isOk()));
        var retomar = retomada.get("expediente").asText();
        pagar(sesion, retomar);
        solicitud(post(POLIZAS + "/emitir").session(sesion).header("X-Expediente-Emision", retomar), "{\"formaPago\":\"000001-0\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.gestionCerrada").value(true));
        solicitud(post("/api/sesion/intermediario").session(sesion), "{\"codigo\":\"000102\"}").andExpect(status().isOk());
        mvc.perform(get(POLIZAS + "/prima").session(sesion).header("X-Expediente-Emision", retomar))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("EXPEDIENTE_NO_VALIDO"));
    }

    @Test
    void protegeElCertificadoColectivoDesplazado() throws Exception {
        var sesion = entrar("omer.demo", "127.0.0.5");
        mvc.perform(get(EMISOR + "/estado").session(sesion)).andExpect(status().isOk())
            .andExpect(jsonPath("$.colectiva").value(true));
        String ficha = leer(buscar(sesion, "0801199012345")).get("ficha").asText();
        String primero = crearPoliza(sesion, ficha, 268);
        guardarDatos(sesion, primero);
        String segundo = crearPoliza(sesion, ficha, 268);
        guardarDatos(sesion, segundo);
        solicitud(post(POLIZAS + "/tarificar").session(sesion).header("X-Expediente-Emision", primero),
            "{\"formaPago\":\"000001-0\"}").andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CERTIFICADO_DESPLAZADO"));
        pagar(sesion, segundo);
        solicitud(post(POLIZAS + "/emitir").session(sesion).header("X-Expediente-Emision", segundo), "{\"formaPago\":\"000001-0\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.operacion").isNumber());
    }

    @Test
    void autorizaMantenimientoYPublicaUnaVersion() throws Exception {
        mvc.perform(get("/api/publico/cotizador/planes")).andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)));
        var otro = entrar("omer.demo", "127.0.0.6");
        mvc.perform(get(ADMIN + "/catalogo").session(otro)).andExpect(status().isForbidden());
        var admin = entrar("inter.demo", "127.0.0.7");
        mvc.perform(get("/api/sesion").session(admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.permisos[0]").value("cotizador-publico.administrar"));
        var borrador = ADMIN + "/planes/FICO_PLUS/tarifas";
        solicitud(post(borrador).session(admin), "{}").andExpect(status().isOk())
            .andExpect(jsonPath("$.numero").value(2));
        solicitud(post(borrador + "/2/simular").session(admin), """
            {"valores":{"TIPO_VEHICULO":"TURISMO","SUMA_ASEGURADA":"100000"}}
            """).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(3800));
        solicitud(post(borrador + "/2/publicar").session(admin), "{}").andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("Publicada"));
        mvc.perform(get(ADMIN + "/planes/FICO_PLUS/exportar").session(admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.plan.tarifas[1].numero").value(2));
    }

    private String crearPoliza(MockHttpSession sesion, String ficha, int plan) throws Exception {
        String hoy = LocalDate.now(ZoneId.of("America/Tegucigalpa")).toString();
        var creada = solicitud(post(POLIZAS).session(sesion).header("X-Cliente-Emision", ficha), """
            {"idEmiWeb":%d,"oficinaEmision":"001","oficinaSuscripcion":"001","moneda":"L",
             "inicioVigencia":"%s","direccionCobro":1}
            """.formatted(plan, hoy)).andExpect(status().isCreated());
        return leer(creada).get("expediente").asText();
    }

    private void guardarDatos(MockHttpSession sesion, String expediente) throws Exception {
        solicitud(put(POLIZAS + "/datos-particulares").session(sesion).header("X-Expediente-Emision", expediente), VALORES)
            .andExpect(status().isOk());
    }

    private void pagar(MockHttpSession sesion, String expediente) throws Exception {
        solicitud(post(POLIZAS + "/tarificar").session(sesion).header("X-Expediente-Emision", expediente), "{\"formaPago\":\"000001-0\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.prima.calculada").value(true));
    }

    private ResultActions buscar(MockHttpSession sesion, String documento) throws Exception {
        return solicitud(post(CLIENTES + "/buscar").session(sesion), json.writeValueAsString(Map.of("tipo", "identidad", "documento", documento)));
    }

    private ResultActions solicitud(MockHttpServletRequestBuilder p, String cuerpo) throws Exception {
        return mvc.perform(p.header("X-Solicitud", "1").contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private JsonNode leer(ResultActions respuesta) throws Exception {
        return json.readTree(respuesta.andReturn().getResponse().getContentAsByteArray());
    }

    private MockHttpSession entrar(String usuario, String ip) throws Exception {
        var llave = leer(mvc.perform(get("/api/auth/llave-publica")).andExpect(status().isOk())).get("llavePublica").asText();
        var cuerpo = json.writeValueAsString(Map.of("usuario", cifrar(llave, usuario), "clave", cifrar(llave, "Demo1234")));
        return (MockHttpSession) solicitud(post("/api/auth/login").with(p -> {
            p.setRemoteAddr(ip);
            return p;
        }), cuerpo).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Exitoso"))
            .andReturn().getRequest().getSession(false);
    }

    private static String cifrar(String llave, String texto) throws Exception {
        var publica = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(llave)));
        var cifrado = Cipher.getInstance("RSA/ECB/OAEPPadding");
        cifrado.init(Cipher.ENCRYPT_MODE, publica, new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
        return Base64.getEncoder().encodeToString(cifrado.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
    }
}
