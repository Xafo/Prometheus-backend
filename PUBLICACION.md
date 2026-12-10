# Publicación del backend · 2026-12-10

Código de la migración existente, commit local origen 02fbc8c2f40c81d142a31cc266eca70315290576, rama feat/migrar-spring.
Se publica una copia del árbol actual, sin arrastrar el historial completo del repositorio anterior.
Java 17 / Spring Boot 3.5.16 según pom.xml. La plantilla DEV Java 27/Spring Boot 4.2 es un entregable diferente.

Comprobado en una copia byte a byte del código: mvn -B clean verify, correcto, 8 pruebas JUnit, 0 fallos/errores.
Herramientas de la revisión: JDK 27.0.1.1 y Maven 3.9.16; el objetivo de compilación del POM sigue siendo Java 17.
El workflow comprueba Java 17. No se incluyen binarios generados, secretos, datos locales ni ZIP.

Oracle DEV y la aceptación de los flujos de guardado, tarificación, Bandeja, mantenimiento, emisión BPM/OMERHSA
requieren validación integral del responsable. El modo simulado permite desarrollo sin Oracle.
Sin conexión a Oracle ni despliegue a servidores como parte de esta publicación.
