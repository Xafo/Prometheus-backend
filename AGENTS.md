# Prometheus backend
Lee README.md, contratos.md, pruebas-dev.md y docs/02-decisiones.md y docs/bitacora.md.
Conserva los casos de uso/puertos en */aplicacion y los adaptadores/controladores fuera del núcleo.
Java 17 y Spring Boot 3.5.16 según pom.xml; no actualizar el framework como tarea ajena.
Respeta contrato HTTP, variables ARTEMISA_* y referencias opacas ligadas a sesión/intermediario.
No cambiar objetos/grants de Oracle ni concatenar entradas SQL. Sin datos reales o secretos en código/logs.
El agente verifica con simulado; Oracle real lo prueba el usuario en DEV.
Validación: mvn -B clean verify. Reportar evidencia real. Sin despliegues ni publicaciones extra sin solicitud.
