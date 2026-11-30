# Identificación y registro de acceso

## Contrato con presentación

Los métodos de `IdentificacionAccesoService` consultan los servicios existentes de personas y visitas. Los resultados ofrecen la persona, el método, la visita objetivo, la presencia registrada y un mensaje de estado. La interfaz solicita confirmación humana antes de registrar un movimiento.

| Operación | Contrato |
|---|---|
| Documento | `identificarPorDocumento(actor, documento)`. |
| Carné | `identificarPorCarne(actor, lectura)` acepta `SICACARNE:V1:<documento>` y la lectura manual compatible. Este formato identifica por documento y debe tratarse como dato personal. |
| Emitir QR | `emitirQrParaVisita(actor, visitaId)` exige los permisos de aprobación y consulta, titularidad del anfitrión, persona activa y visita aprobada. |
| Leer QR | `identificarPorQr(actor, token)` valida firma y expiración y obtiene la visita exacta. |
| Confirmar entrada QR | `registrarEntradaPorQr(actor, token)` repite la validación del token y delega en `VisitaService.registrarEntrada`. La interfaz debe conservar el token solo hasta confirmar o cancelar. |
| Entrada o salida manual | `registrarEntradaCentralizada` y `registrarSalidaCentralizada` reutilizan los servicios originales con el ID de visita. |
| Verificación visual | `confirmarVerificacionFacialAsistida` recibe consentimiento y decisión humana. No calcula una coincidencia biométrica. |

## Seguridad y coordinación

- El QR `SICAQR1` contiene un identificador de visita, la expiración y un valor aleatorio en Base64 URL con firma HMAC. La firma protege la integridad, mientras que Base64 permite leer el identificador. El formato excluye nombres, documentos y contraseñas.
- Las estaciones que necesitan compartir QR deben recibir la misma clave de firma mediante `SICA_QR_SECRET`, configurada localmente. Sin configuración se usa una clave efímera por proceso. Evita registrar el token en mensajes, auditoría y logs.
- La entrada usa la transición transaccional de Aprobado a Dentro y la restricción vigente. Una segunda confirmación de la misma visita no registra un segundo ingreso. La revocación individual de credenciales requeriría almacenamiento adicional autorizado. El estado vigente de la visita sigue invalidando su uso.
- Para la integración visual, conectar los botones QR a `emitirQrParaVisita` y `registrarEntradaPorQr`. Mostrar errores de formato, firma, expiración, estado o permisos como resultado de la operación y limpiar el token al salir. Los controles visuales compartidos quedan a cargo de la integración coordinada.

## Ampliaciones y pruebas

- **Móvil:** JavaFX es de escritorio. La alternativa mínima sería una página de llegada en red local con un servidor HTTP separado, HTTPS para uso real, validación de servidor, protección contra abuso y datos mínimos. La llegada se entregaría como aviso a portería y la autorización seguiría a cargo del anfitrión. Esta opción requiere aprobación de alcance y arquitectura.
- **Cámara:** la comparación automatizada 1:1 requiere definir finalidad, consentimiento, retención mínima, alternativa manual y referencia autorizada. La Ley 1581 de 2012 trata los datos biométricos como sensibles. [Ley 1581, artículos 5 y 6](https://sedeelectronica.sic.gov.co/sites/default/files/normatividad/Ley_1581_2012.pdf)
- Las pruebas unitarias comprueban firma, manipulación, expiración y reutilización del QR, restricciones y permisos. La lectura física con cámara o lector y la prueba entre dos estaciones quedan por verificar con el hardware correspondiente.
