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
