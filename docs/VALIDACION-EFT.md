# Bitácora de validación · Pedidos360 EFT

Los enlaces remiten a ejecuciones reales de GitHub Actions; la infraestructura Docker se levantó temporalmente en runners. No son evidencias de despliegue en AWS. Las pruebas se ejecutan sin credenciales AWS.

## Resultados verificados al 16 de diciembre de 2026

| Evidencia | Resultado | Ejecución |
|---|---|---|
| Maven verify | Aprobado, 24 pruebas Java (incluye validadores JWT y HTTP 401/403, con decoder simulado en prueba MVC) | [Backend Compile](https://github.com/Bryan-t0/DSY1107-ET/actions/runs/49713819892) |
| Validación Terraform | Aprobado, init/validate sin credenciales ni apply | [EFT Cloud Validate](https://github.com/Bryan-t0/DSY1107-ET/actions/runs/49712594955) |
| Compose cloud sin MySQL local | Aprobado, sintaxis y perfiles | [EFT Cloud Validate](https://github.com/Bryan-t0/DSY1107-ET/actions/runs/49712594955) |
| Compose local, E2E, administradores y navegador con servicios reales | Aprobado; comprobar evidencias en el artefacto eft-evidencias-ui-local | [EFT Integration final](https://github.com/Bryan-t0/DSY1107-ET/actions/runs/49714090003) |
| Angular | Compilación, 4 pruebas de unidad y prueba de navegador con API/IdP simulados aprobadas (PKCE, state, Bearer y logout) | [Frontend Angular Compile](https://github.com/Bryan-t0/DSY1107-ET/actions/runs/49713313915) |

### Extracto comprobado de la ejecución E2E final 49714090003

```text
OK: ZooKeeper: 1 lider y 2 seguidores
OK: RabbitMQ: 2 nodos, 3 colas con consumidores, 3 DLQ, Direct y Topic
OK: Kafka: 2 topicos con 3 particiones y 3 replicas cada uno
OK: Kafka UI
OK: Backend
OK: ACK de mensajes validos en los tres flujos
OK: Auditoria Kafka: creacion y aprobacion
OK: Reporteria Kafka
OK: Mensaje rechazado tras reintentos en pedidos.dlq
OK: Mensaje rechazado tras reintentos en pedidos.aprobaciones.dlq
OK: Mensaje rechazado tras reintentos en pedidos.rechazos.dlq
OK: DLQ conserva mensaje tras inspeccion: pedidos.dlq
OK: DLQ conserva mensaje tras inspeccion: pedidos.aprobaciones.dlq
OK: DLQ conserva mensaje tras inspeccion: pedidos.rechazos.dlq
OK: mensajes inspeccionados y registrados desde las tres DLQ, sin eliminarlos
OK: Rabbit Admin creo y elimino cola, exchange Topic y binding
OK: Kafka Admin modifica configuracion y particiones
OK: Kafka Admin elimina topico temporal
PRUEBA E2E COMPLETADA
OK: Angular real crea, edita y elimina mediante backend Docker
OK: Angular real aprueba/rechaza y muestra reporte y auditoria Kafka
```

El primer intento de integración falló porque el script interpretaba el tipo de respuesta de Actuator como booleano en vez de JSON. Se corrigió para reconocer MIME +json. La ejecución siguiente aprobó E2E completo. La ampliación 49713316867 volvió a verificar tres DLQ, pero el nuevo inspector no identificó mensajes RabbitMQ de texto heredados. Se corrigió para leer la propiedad AMQP messageId y reconocer el formato anterior sin registrar descripción/comentario. La ejecución 49713819885 tuvo un fallo externo HTTP 429 de Maven Central durante el build Docker. La ejecución final reutilizó los JAR Maven compilados en el runner y aprobó todas las etapas.

## Capturas de la demostración local

En la [ejecución final aprobada](https://github.com/Bryan-t0/DSY1107-ET/actions/runs/49714090003), descargar el artefacto **eft-evidencias-ui-local** desde Artifacts (retención de siete días). Incluye `01-solicitante-pedido-editado-local.png` y `02-aprobador-reporteria-auditoria-local.png`. No representa un inicio de sesión Cognito ni despliegue en AWS.

### Capturas adicionales EFT (16/12/2026)

La [ejecución 49715036596](https://github.com/Bryan-t0/DSY1107-ET/actions/runs/49715036596) aprobó nuevamente la integración completa y añadió capturas reales del entorno local en el artefacto `eft-evidencias-ui-local`: `03-rabbitmq-colas-cluster-local.png` (seis colas, DLQ y estado de funcionamiento) y `04-kafka-topicos-cluster-local.png` (tópicos de eventos/auditoría, tres particiones y tres réplicas; cero réplicas fuera de sincronía). Las consolas son del runner Docker temporal, no de AWS. El artefacto también contiene dos capturas del frontend.

## Validación AWS del 16-12-2026

Durante la sesión de Learner Lab se desplegaron Amplify, Cognito con dos usuarios y grupos, API Gateway con autorizador JWT, VPC Link/ALB interno, EC2 (15 contenedores activos) y RDS MySQL privado y cifrado. Se registraron tres targets healthy, health UP de los servicios HTTP y respuesta 401 sin token. Se observó login y creación de un pedido como SOLICITANTE, sin captura final autenticada. Se comprobó la topología RabbitMQ de dos nodos y seis colas en EC2 mediante comandos. Las capturas de Kafka UI y los ensayos E2E exhaustivos corresponden al entorno Docker local, no a AWS.

Pendiente de nueva comprobación en una sesión activa: login APROBADOR, 403 por rol insuficiente, aprobación/rechazo, reportería/auditoría posteriores y detalle de los tópicos/grupos en Kafka UI cloud. No confundir el resultado observado el día del despliegue con disponibilidad permanente del laboratorio.

## Inspección de DLQ desde el microservicio administrador

En un entorno de demostración, solicita explícitamente una inspección que registra metadatos y reencola los mensajes (no los elimina). Puede afectar el orden de las cartas muertas; no usar como lectura normal de la cola de negocio.

```powershell
curl.exe -X POST "http://localhost:8082/api/rabbitmq/dlq/inspect?queueName=pedidos.aprobaciones.dlq&limit=10"
docker compose logs rabbitmq-admin
```

Buscar `DLQ_INSPECTED` con identificador de evento, cola original y causa. Comprobar también el contador de cartas muertas en RabbitMQ.
