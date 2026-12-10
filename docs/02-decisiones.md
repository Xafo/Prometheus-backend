# Decisiones de Prometheus

| Número | Decisión | Estado |
|---|---|---|
| D-33 | Mantener las rutas de Artemisa en una API Spring Boot separada del frontend. El mantenimiento público admite inicializarse desde los archivos .NET y guarda cambios de Prometheus en un archivo atómico. | Implementada |
| D-34 | Conservar las fichas y expedientes como referencias opacas en la instancia Spring Boot, ligados a la sesión y al intermediario. Cambiar de intermediario rota el identificador de sesión e invalida las referencias. | Implementada para una instancia |
