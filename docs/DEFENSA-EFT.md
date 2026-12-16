# Defensa individual · Pedidos360 EFT
**Bryan Torres y Ángel Estay** · Desarrollo Cloud Native I (DSY1107)

## Guion de 8 minutos, orientado a demostración

Este guion debe adaptarse al estado real de la nube: si todavía no se ha desplegado, decirlo de manera explícita y demostrar localmente lo verificable. No afirmar que Cognito, RDS, API Gateway o Amplify funcionan hasta haberlos probado.

| Tiempo | Qué mostrar | Explicación breve |
|---|---|---|
| 0:00–0:45 | Diagrama | "Pedidos360 permite crear, editar y aprobar o rechazar pedidos, generando notificaciones, reportería y auditoría. Separamos las responsabilidades por microservicios." |
| 0:45–2:00 | Cognito y frontend | "Cognito almacena identidades y grupos. Angular usa Authorization Code con PKCE y OIDC. El access token contiene los permisos y se envía como Bearer." Iniciar sesión con solicitante; crear pedido. |
| 2:00–3:20 | API Gateway | Mostrar stage, rutas, integración, VPC Link y JWT authorizer; enseñar en Network que se llama a Gateway. Probar 401 sin token y 403 con rol insuficiente. |
| 3:20–4:05 | AWS y persistencia | Mostrar Amplify, RDS privado y los contenedores activos en EC2. "JPA persiste pedidos y outbox en una misma transacción; el publicador reintenta entregas pendientes." |
| 4:05–5:35 | RabbitMQ | Mostrar dos nodos, exchanges Direct/Topic, las tres colas y las tres DLQ. Aprobar/rechazar un pedido. Provocar ERROR de prueba y mostrar DLQ y log. |
| 5:35–7:15 | Kafka UI | Mostrar tres brokers, dos tópicos, tres particiones y factor de réplica 3. Abrir grupos reporting y audit; verificar métricas y auditoría en Angular. |
| 7:15–8:00 | Cierre | "RabbitMQ maneja notificaciones y colas de trabajo; Kafka conserva eventos para múltiples consumidores. La configuración reduce pérdidas, pero nuestro laboratorio usa un solo host y no es alta disponibilidad física." |

## Preguntas que debes poder responder sin leer

**¿Cuál es la diferencia entre API Gateway y Cognito?** Cognito autentica al usuario y emite tokens. API Gateway es la entrada HTTP y valida los tokens antes de enrutar a los servicios. Spring verifica también el token y comprueba roles.

**¿Qué valida un JWT?** Se verifica firma, emisor, vigencia y audiencia/cliente. En este caso el backend exige `token_use=access` y transforma los grupos de Cognito en roles. Un JWT no está cifrado por defecto.

**¿Qué diferencia hay entre un access token y un ID token?** El access token autoriza llamadas a APIs. El ID token identifica al usuario ante la aplicación cliente. No usar el ID token para invocar la API.

**¿Qué aportan OAuth 2.0, OpenID Connect y PKCE?** OAuth autoriza acceso; OIDC añade autenticación e identidad; PKCE vincula el código de autorización al cliente que lo solicitó con un verifier y su challenge SHA-256. State permite rechazar respuestas no asociadas con la solicitud.

**¿Qué significa 401 y 403?** 401, no existe autenticación válida; 403, existe autenticación pero falta autorización para la operación.

**¿Qué hace un exchange Direct?** Entrega a las colas con routing key coincidente exactamente. En nuestro proyecto los eventos generales usan pedidos.event.

**¿Qué hace un exchange Topic?** Entrega según patrones de routing keys. Aprobar y rechazar usan pedidos.decision.aprobado y pedidos.decision.rechazado, ligados a patrones pedidos.*.aprobado y pedidos.*.rechazado. Un asterisco sustituye una palabra de la clave.

**¿Qué ocurre si falla una notificación?** El consumidor intenta tres veces; después NACK sin requeue. RabbitMQ la envía al DLX según las propiedades de cada cola, y termina en la DLQ correspondiente. El administrador permite inspeccionarla y registrarla sin eliminarla.

**¿Qué son ACK y NACK?** ACK confirma que el procesamiento terminó; NACK indica fallo. Con requeue=false y una DLX correctamente enlazada, la entrega pasa a su cola de cartas muertas.

**¿Qué diferencia hay entre RabbitMQ y Kafka?** RabbitMQ enruta trabajos y suele eliminar mensajes cuando se confirman. Kafka mantiene un log retenido y guarda offsets por grupo, de modo que varios grupos pueden leer el mismo evento.

**¿Qué es una partición? ¿Y una réplica?** Una partición es una subdivisión del tópico y permite distribución del consumo; la réplica es una copia de una partición en otro broker. Tener tres particiones con factor 3 da nueve copias de partición contando líderes y seguidores.

**¿Qué hace ZooKeeper aquí?** Coordina metadatos y elección de líderes en el modo ZooKeeper de Kafka utilizado por la pauta. Los mensajes Kafka están en los brokers, no en ZooKeeper. Nuestro ensemble tiene tres nodos y necesita mayoría de dos.

**¿Qué significa ISR y min.insync.replicas?** ISR es el conjunto de réplicas sincronizadas. min.insync.replicas exige al menos cierta cantidad de réplicas en ISR cuando el productor usa acks=all. Con factor 3 y mínimo 2, se tolera un broker fuera de servicio para escritura si las otras dos réplicas siguen sincronizadas.

**¿Qué es un consumer group?** Consumidores del grupo se reparten particiones. Reporting y Audit poseen grupos independientes; cada grupo mantiene sus offsets. Lag indica cuántos registros quedan detrás del último offset.

**¿Cómo se evita perder eventos al guardar un pedido?** Guardamos el pedido y sus entregas pendientes en la tabla outbox en la misma transacción. Luego se publican los eventos a RabbitMQ y Kafka; si falla la entrega, se reintenta. Como puede haber duplicados, los consumidores Kafka deduplican por eventId. No es garantía universal de exactamente una vez.

**¿Dónde está la base de datos?** MySQL local para la prueba sin nube. En cloud se ha preparado RDS MySQL privado accesible desde la EC2 de aplicación. No presentar RDS como operativo si aún no se desplegó.

**¿Para qué sirven los administradores?** Rabbit Admin crea y elimina exchanges, colas y bindings e inspecciona DLQ. Kafka Admin utiliza AdminClient para crear/eliminar tópicos, cambiar configuración, aumentar particiones y consultar grupos. No borrar recursos de negocio en la demo: usar nombres temporales.

**¿Qué mejoras harías en producción?** Separar brokers y servicios en hosts/AZ, diseñar tolerancia a fallos del host, cuentas de DB por servicio, TLS interno, observabilidad y secretos administrados. Dos contenedores en un host no equivalen a tolerancia ante pérdida del host.

## Checklist antes de iniciar
- Credenciales y sesión válidas; no mostrar passwords o JWT.
- Tener abiertos Angular, API Gateway, Cognito, terminal Compose, RabbitMQ y Kafka UI.
- Confirmar que el entorno corresponde a la rama EFT.
- Probar primero la solicitud del solicitante y la aprobación del aprobador.
- Capturar errores reales y solucionar antes de la presentación.
- Practicar con preguntas desordenadas y explicar cada decisión en palabras propias.
