# Recorrido de Prometheus en DEV

Ejecuta primero `mvn -B clean verify` desde la carpeta que contiene `pom.xml`. El perfil simulado permite recorrer los mismos endpoints antes de conectar a INTEDESA. Las escrituras descritas en esta guía corresponden a clientes, cotizaciones, pólizas y gestiones de prueba en DEV.

| Flujo | Qué verificar |
|---|---|
| Sesión | Llave pública, login, menú, cambio entre intermediarios y cierre. Mantenimiento visible con un administrador autorizado y restringido con otro usuario. Usa una cuenta de prueba para el cambio de clave y el bloqueo por intentos. |
| Cotizador | Carga de áreas, planes, monedas, oficinas y puntos, búsqueda de identidad, guardar condiciones, listas dependientes, guardar datos, formas de pago y tarificar. En un plan que lo admita, agrega un certificado, ubicación, inventario y equipos. Comprueba coberturas y que una sesión ajena reciba 404. |
| Bandeja | Filtros y paginación, detalle y reapertura de la cotización. Descarga el Excel y el PDF. Para correo real usa un destinatario de pruebas autorizado. |
| Mi Status | Busca una gestión por número de gestión y de solicitud. Abre su historial. |
| Cotizador Público | Abre planes y formulario sin iniciar sesión y calcula una prima. Con un administrador, agrega catálogo, configura un plan, crea un borrador, modifícalo, simula, publica, exporta e importa. Vuelve a cotizar y comprueba que el plan publicado se usa. |
| Cliente del Emisor | Busca natural, extranjero, jurídico, PEP, bloqueado y VAL. Da de alta las tres clases de cliente, completa los datos, valida avisos y revisa motivos de activación. Prueba un representante legal, propiedad, control, referencias, proveedores y países cuando corresponda. |
| Emisión individual | Crea una póliza con plan habilitado, dirección de cobro, oficinas, inicio de vigencia y moneda. Guarda datos particulares, tarifica, registra beneficiario y emite. Comprueba número y certificado. Cambia de intermediario y verifica que la ficha y el expediente anterior se rechacen. |
| Mejora BPM | Desde una póliza tarificada solicita la mejora. Confirma que aparece en pendientes, retómala, tarifica, emite y verifica el cierre. Si BPM falla después de la emisión, comprueba que se informa de la gestión abierta en el resultado. |
| OMERHSA | Con el ambiente habilitado para esa variante, comprueba la colectiva del mes, el certificado, la tarifa y el número de operación. Prueba el aviso cuando está deshabilitada y que se rechace la tarificación si otra emisión desplazó el certificado. |

Si una llamada de Oracle falla, la API responde con una referencia de soporte y, cuando está disponible, un código ORA. Guarda la referencia, la ruta y el ambiente al reportar el resultado.
