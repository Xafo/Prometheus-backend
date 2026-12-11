# Prometheus API

Backend Spring Boot 3.5 y Java 17 para el frontend React de SegurosOnlineRe. El [contrato HTTP](contratos.md) registra las 108 rutas equivalentes de Artemisa. Las credenciales de Oracle y la configuración por ambiente se cargan desde variables de entorno. Se usan los objetos y permisos Oracle existentes.

## Arranque en Windows

Abre PowerShell en la carpeta `Prometheus-backend` que contiene `pom.xml`.

```powershell
mvn -B clean verify
if ($LASTEXITCODE -ne 0) { throw 'La compilación o las pruebas de Prometheus fallaron.' }
java -jar .\target\artemisa-api-0.1.0-SNAPSHOT.jar --spring.profiles.active=simulado
```

El perfil simulado escucha en `http://127.0.0.1:8080` sin conectar a Oracle. Desde la carpeta del frontend, abre otra terminal y ejecuta `npm install` y `npm run dev`. Vite envía `/api` al puerto 8080. Abre `http://localhost:5173`.

### Datos simulados

| Escenario | Valor |
|---|---|
| Intermediario y administrador del Cotizador Público | `inter.demo` / `Demo1234` |
| Variante colectiva | `omer.demo` / `Demo1234` |
| Mi Status | Gestión `410001` o solicitud `510001` |
| Natural activo | `0801199012345` |
| En VAL | `0801199500003` |
| PEP | `0801198800001` |
| Bloqueado | `0801197700002` |
| Jurídico activo | `08019001234567` |
| Extranjero activo | `A1234567` |

La dirección y el teléfono permiten activar a un natural en VAL. El documento de prueba extranjero se busca con tipo «Extranjero». Para practicar un alta usa un documento nuevo. En el Cotizador, «Riesgo técnico» habilita ubicación, inventario y equipos. En el Cotizador Público, la configuración inicial incluye Autos y Fico Plus. El perfil simulado mantiene clientes, pólizas y cotizaciones en memoria. El mantenimiento persiste sus cambios en `datos/cotizador-publico-simulado`. El envío simulado de correo no entrega mensajes.

Para verificar el aviso de OMERHSA, arranca el perfil simulado con `--ARTEMISA_EMISOR_OMERHSA_HABILITADO=false`.

## Prueba en INTEDESA

Reutiliza las variables que ya funcionaron para login y Mi Status. El alias TNS de tu instalación anterior equivale a la URL JDBC configurada para esa misma base.

| Variable | Valor |
|---|---|
| `ARTEMISA_ORACLE_URL` | La URL JDBC de INTEDESA que funciona en tu laptop |
| `ARTEMISA_ORACLE_USUARIO`, `ARTEMISA_ORACLE_CLAVE` | Credenciales DEV |
| `ARTEMISA_CIFRADO_LLAVE`, `ARTEMISA_CIFRADO_PREFIJO` | Valores del ambiente |
| `ARTEMISA_COTIZADOR_PUBLICO_ADMINISTRADORES` | Usuarios autorizados separados por comas |
| `ARTEMISA_COTIZADOR_PUBLICO_CARPETA` | Carpeta local con la configuración de este ambiente |
| `ARTEMISA_COOKIE_SEGURA` | Deja `true` en HTTPS. Usa `false` si la prueba local entra por HTTP |
| `ARTEMISA_PDF_EJECUTABLE` | Ruta absoluta a Microsoft Edge o Chromium, para el PDF de la bandeja |
| `ARTEMISA_EMISOR_OMERHSA_HABILITADO` | `true` solo para probar la colectiva en DEV después de comprobar el acceso de lectura a `FICOHSA.CERTIFICADO` |

Ejemplo para tu sesión local, después de cargar las variables Oracle y de cifrado.

```powershell
$env:ARTEMISA_COOKIE_SEGURA = 'false'
$env:ARTEMISA_COTIZADOR_PUBLICO_ADMINISTRADORES = 'userventa'
$env:ARTEMISA_PDF_EJECUTABLE = 'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
java -jar .\target\artemisa-api-0.1.0-SNAPSHOT.jar
```

Verifica la ruta al ejecutable con `Test-Path $env:ARTEMISA_PDF_EJECUTABLE`. Usa el mismo usuario autorizado en la variable de administradores para que la sesión muestre «Cotizador Público › Mantenimiento». Consulta [pruebas-dev.md](pruebas-dev.md) para recorrer todos los módulos.

### Conservación de las tarifas existentes

Si ya tienes configuración del portal .NET, apunta `ARTEMISA_COTIZADOR_PUBLICO_CARPETA` a **una copia** de su carpeta `datos/cotizador-publico` con `catalogo.json` y `planes/*.json`. Prometheus lee la copia y guarda cambios en `configuracion-prometheus.json` con reemplazo atómico. Usa el mantenimiento para exportar un plan entre ambientes. Si la carpeta no tiene configuración, se cargan los planes iniciales desde el JAR.

## IIS

Publica el build de React como contenido estático en IIS. Arranca el JAR como servicio de Windows bajo la cuenta que tiene la configuración DEV. El servicio escucha solo en `127.0.0.1:8080`. IIS termina TLS y ARR reenvía el prefijo público `/Prometheus/api/` a `http://127.0.0.1:8080/api/`. Compila el frontend con `VITE_BASE=/Prometheus/` y configura `ARTEMISA_RUTA_COOKIE=/Prometheus/` en el servicio. Configura `ARTEMISA_PROXY_ESTRATEGIA=native` si IIS establece `X-Forwarded-For` en el proxy de loopback y controla el encabezado recibido. La cuenta del servicio necesita escribir en la carpeta del Cotizador Público y en su directorio temporal para PDF.

## Arquitectura

Los paquetes `bandeja/aplicacion`, `cotizador/aplicacion`, `emisor/aplicacion`, `gestiones/aplicacion` y `publico/aplicacion` contienen casos de uso y puertos en Java. Los controladores resuelven identidad, validan acceso y traducen el contrato HTTP. Los adaptadores usan Oracle, JSON o el modo simulado. La ficha y el expediente son referencias opacas ligadas a la sesión y al intermediario. Vencen a las ocho horas, al perder la sesión o al reiniciar el proceso. La instalación descrita usa una instancia de la API.

## Verificación

`mvn -B clean verify` incluye el arranque con adaptadores Oracle sin conectarse a la base y recorridos HTTP en modo simulado. La validación de firmas, columnas y permisos contra INTEDESA requiere acceso desde el ambiente DEV. La impresión de la póliza emitida depende del reporte del portal anterior descrito en el handshake de Artemisa.

## Repositorios de Prometheus

- [Backend Java / Spring Boot](https://github.com/Xafo/Prometheus-backend)
- [Frontend React](https://github.com/Xafo/Prometheus-front)

Clonar este repositorio (privado):

```powershell
git clone https://github.com/Xafo/Prometheus-backend.git
Set-Location Prometheus-backend
```

La verificación local y la procedencia están en [PUBLICACION.md](PUBLICACION.md).

%% Generated by https://gitdiagram.com/xafo/prometheus-backend
flowchart TD

subgraph group_acceso_sesion["Access and Session"]
  node_controlador_sesion["Session Controller"]
  node_seguridad_portal["Portal Security"]
  node_limite_solicitudes["Request Limiting"]
end

subgraph group_cotizador["Cotizador Quoting"]
  node_controlador_clientes_cotizador["Quotation Clients Controller"]
  node_controlador_planes["Plans Controller"]
  node_buscar_cliente_cotizador["Find Quotation Client"]
  node_clientes_cotizador["Quotation Clients Port"]
  node_crear_cotizacion["Create Quotation"]
  node_consulta_planes_cotizador["Consult Quotation Plans"]
  node_catalogos_cotizador["Quotation Catalogs Port"]
  node_clave_plan["Plan Key<br/>[ClavePlan.java]"]
  node_datos_particulares["Particular Data"]
  node_riesgos_cotizacion["Quotation Risks"]
end

subgraph group_emision["Policy Emission"]
  node_controlador_clientes_emisor["Emission Clients Controller"]
  node_controlador_alta_clientes["Client Registration Controller"]
  node_buscar_cliente_emision["Find Emission Client"]
  node_clientes_emision["Emission Clients Port"]
  node_documento_emisor["Emission Document"]
  node_completar_cliente["Complete Client"]
  node_emitir_poliza["Issue Policy<br/>[EmitirPoliza.java]"]
  node_controlador_polizas_emisor["Emission Policies Controller"]
end

subgraph group_bandeja_gestiones["Bandeja and Gestiones"]
  node_consultar_bandeja["Consult Bandeja"]
  node_excel_cotizaciones["Quotation Excel Export"]
  node_papeleria_cotizacion["Quotation Stationery"]
  node_consultar_gestiones["Consult Gestiones"]
end

subgraph group_cotizador_publico["Public Cotizador"]
  node_controlador_cotizador_publico["Public Cotizador Controller"]
  node_cotizar_publico["Quote Publicly"]
  node_mantener_cotizador_publico["Maintain Public Cotizador"]
end

subgraph group_infraestructura_oracle["Oracle Infrastructure"]
  node_procedimientos_oracle["Oracle Procedures"]
  node_oracle_db[("Oracle Database")]
end

node_intermediario(("Intermediary User"))
node_frontend_react(("React Frontend"))

node_intermediario -->|"authenticates session"| node_controlador_sesion
node_frontend_react -->|"calls HTTP API"| node_controlador_sesion
node_controlador_sesion -->|"checks permissions"| node_seguridad_portal
node_controlador_sesion -->|"records login attempts"| node_limite_solicitudes
node_controlador_clientes_cotizador -->|"looks up client"| node_buscar_cliente_cotizador
node_controlador_clientes_cotizador -->|"enforces access"| node_seguridad_portal
node_buscar_cliente_cotizador -->|"queries port"| node_clientes_cotizador
node_crear_cotizacion -->|"validates catalogs"| node_catalogos_cotizador
node_crear_cotizacion -->|"checks permitted plans"| node_consulta_planes_cotizador
node_crear_cotizacion -->|"resolves client"| node_buscar_cliente_cotizador
node_crear_cotizacion -->|"parses plan key"| node_clave_plan
node_consulta_planes_cotizador -->|"reads assigned plans"| node_catalogos_cotizador
node_consulta_planes_cotizador -->|"builds plan keys"| node_clave_plan
node_datos_particulares -->|"validates options"| node_catalogos_cotizador
node_riesgos_cotizacion -->|"validates risk options"| node_catalogos_cotizador
node_controlador_planes -.->|"delegates plan queries"| node_consulta_planes_cotizador
node_controlador_clientes_emisor -->|"searches client"| node_buscar_cliente_emision
node_controlador_clientes_emisor -->|"issues policy"| node_emitir_poliza
node_controlador_clientes_emisor -->|"loads currencies"| node_catalogos_cotizador
node_controlador_alta_clientes -->|"creates client"| node_completar_cliente
node_controlador_alta_clientes -->|"checks client"| node_buscar_cliente_emision
node_buscar_cliente_emision -->|"verifies compliance"| node_clientes_emision
node_buscar_cliente_emision -->|"normalizes document"| node_documento_emisor
node_completar_cliente -->|"verifies representative"| node_buscar_cliente_emision
node_completar_cliente -->|"checks compliance"| node_clientes_emision
node_completar_cliente -->|"reads catalogs"| node_catalogos_cotizador
node_emitir_poliza -->|"validates offices"| node_catalogos_cotizador
node_controlador_polizas_emisor -.->|"delegates issuance"| node_emitir_poliza
node_excel_cotizaciones -->|"exports quotations"| node_consultar_bandeja
node_papeleria_cotizacion -->|"loads quotation"| node_consultar_bandeja
node_controlador_cotizador_publico -.->|"delegates public quote"| node_cotizar_publico
node_mantener_cotizador_publico -->|"maintains configuration"| node_cotizar_publico
node_procedimientos_oracle -.->|"calls procedures"| node_oracle_db

click node_controlador_sesion "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/ControladorSesion.java"
click node_seguridad_portal "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/SeguridadPortal.java"
click node_limite_solicitudes "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/LimiteSolicitudes.java"
click node_procedimientos_oracle "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/ProcedimientosOracle.java"
click node_controlador_clientes_cotizador "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/ControladorClientesCotizador.java"
click node_controlador_planes "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/ControladorPlanes.java"
click node_buscar_cliente_cotizador "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/cotizador/aplicacion/BuscarClienteCotizador.java"
click node_clientes_cotizador "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/cotizador/aplicacion/ClientesCotizador.java"
click node_crear_cotizacion "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/cotizador/aplicacion/CrearCotizacion.java"
click node_consulta_planes_cotizador "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/cotizador/aplicacion/ConsultarPlanesCotizador.java"
click node_catalogos_cotizador "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/cotizador/aplicacion/CatalogosCotizador.java"
click node_clave_plan "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/cotizador/aplicacion/ClavePlan.java"
click node_datos_particulares "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/cotizador/aplicacion/DatosParticulares.java"
click node_riesgos_cotizacion "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/cotizador/aplicacion/RiesgosCotizacion.java"
click node_controlador_clientes_emisor "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/ControladorClientesEmisor.java"
click node_controlador_alta_clientes "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/ControladorAltaClientes.java"
click node_buscar_cliente_emision "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/emisor/aplicacion/BuscarClienteEmision.java"
click node_clientes_emision "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/emisor/aplicacion/ClientesEmision.java"
click node_documento_emisor "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/emisor/aplicacion/DocumentoEmisor.java"
click node_completar_cliente "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/emisor/aplicacion/CompletarCliente.java"
click node_emitir_poliza "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/emisor/aplicacion/EmitirPoliza.java"
click node_controlador_polizas_emisor "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/ControladorPolizasEmisor.java"
click node_consultar_bandeja "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/bandeja/aplicacion/ConsultarBandeja.java"
click node_excel_cotizaciones "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/bandeja/aplicacion/ExcelCotizaciones.java"
click node_papeleria_cotizacion "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/bandeja/aplicacion/PapeleriaCotizacion.java"
click node_consultar_gestiones "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/gestiones/aplicacion/ConsultarGestiones.java"
click node_controlador_cotizador_publico "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/ControladorCotizadorPublico.java"
click node_cotizar_publico "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/publico/aplicacion/CotizarPublico.java"
click node_mantener_cotizador_publico "https://github.com/xafo/prometheus-backend/blob/main/src/main/java/hn/ficohsa/artemisa/publico/aplicacion/MantenerCotizadorPublico.java"

classDef toneNeutral fill:#f8fafc,stroke:#334155,stroke-width:1.5px,color:#0f172a
classDef toneBlue fill:#dbeafe,stroke:#2563eb,stroke-width:1.5px,color:#172554
classDef toneAmber fill:#fef3c7,stroke:#d97706,stroke-width:1.5px,color:#78350f
classDef toneMint fill:#dcfce7,stroke:#16a34a,stroke-width:1.5px,color:#14532d
classDef toneRose fill:#ffe4e6,stroke:#e11d48,stroke-width:1.5px,color:#881337
classDef toneIndigo fill:#e0e7ff,stroke:#4f46e5,stroke-width:1.5px,color:#312e81
classDef toneTeal fill:#ccfbf1,stroke:#0f766e,stroke-width:1.5px,color:#134e4a
class node_controlador_sesion,node_seguridad_portal,node_limite_solicitudes,node_intermediario,node_frontend_react toneBlue
class node_controlador_clientes_cotizador,node_controlador_planes,node_buscar_cliente_cotizador,node_clientes_cotizador,node_crear_cotizacion,node_consulta_planes_cotizador,node_catalogos_cotizador,node_clave_plan,node_datos_particulares,node_riesgos_cotizacion toneAmber
class node_controlador_clientes_emisor,node_controlador_alta_clientes,node_buscar_cliente_emision,node_clientes_emision,node_documento_emisor,node_completar_cliente,node_emitir_poliza,node_controlador_polizas_emisor toneMint
class node_consultar_bandeja,node_excel_cotizaciones,node_papeleria_cotizacion,node_consultar_gestiones toneRose
class node_controlador_cotizador_publico,node_cotizar_publico,node_mantener_cotizador_publico toneIndigo
class node_procedimientos_oracle,node_oracle_db toneTeal
