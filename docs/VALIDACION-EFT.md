# Bitácora de validación · Pedidos360 EFT

Los enlaces remiten a ejecuciones reales de GitHub Actions; la infraestructura Docker se levantó temporalmente en runners. No son evidencias de despliegue en AWS. Las pruebas se ejecutan sin credenciales AWS.

## Resultados verificados al 16 de diciembre de 2026

| Evidencia | Resultado | Ejecución |
|---|---|---|
| Maven verify | Aprobado, 24 pruebas Java (incluye validadores JWT y HTTP 401/403, con decoder simulado en prueba MVC) | [Backend Compile](https://github.com/Bryan-t0/DSY1107-EV3/actions/runs/49713313296) |
| Validación Terraform | Aprobado, init/validate sin credenciales ni apply | [EFT Cloud Validate](https://github.com/Bryan-t0/DSY1107-EV3/actions/runs/49712594955) |
| Compose cloud sin MySQL local | Aprobado, sintaxis y perfiles | [EFT Cloud Validate](https://github.com/Bryan-t0/DSY1107-EV3/actions/runs/49712594955) |
| Compose local y E2E | Paso de integración aprobado | [EFT Integration](https://github.com/Bryan-t0/DSY1107-EV3/actions/runs/49712671201) |
| Angular | Compilación, 4 pruebas de unidad y prueba de navegador con API/IdP simulados aprobadas (PKCE, state, Bearer y logout) | [Frontend Angular Compile](https://github.com/Bryan-t0/DSY1107-EV3/actions/runs/49713313915) |

### Extracto comprobado de la ejecución E2E 49712671201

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
PRUEBA E2E COMPLETADA
```

El primer intento de integración falló porque el script interpretaba el tipo de respuesta de Actuator como booleano en vez de JSON. Se corrigió para reconocer MIME +json. La ejecución siguiente aprobó E2E completo. La ampliación 49713316867 volvió a verificar tres DLQ, pero el nuevo inspector no identificó mensajes RabbitMQ de texto heredados. Se corrigió para leer la propiedad AMQP messageId y reconocer el formato anterior sin registrar descripción/comentario.

## Pendiente de prueba

- Navegador conectado a los microservicios reales de Docker (sin IDaaS en modo local).
- Firma real de Cognito y API Gateway requieren prueba cloud. Los validadores y roles ya tienen pruebas aprobadas.
- Creación/eliminación real de recursos temporales de ambos administradores y registros de inspección desde las DLQ.
- Usuarios Cognito, login real, enrutamiento y rechazo de JWT en Gateway, frontend HTTPS, acceso a RDS, ejecución Compose en EC2.
- Tomar capturas durante una sesión de nube válida, sin mostrar credenciales, tokens o estado Terraform. Las capturas de la EV3 quedan como evidencia histórica, no como evidencia de esta implementación cloud.

## Inspección de DLQ desde el microservicio administrador

En un entorno de demostración, solicita explícitamente una inspección que registra metadatos y reencola los mensajes (no los elimina). Puede afectar el orden de las cartas muertas; no usar como lectura normal de la cola de negocio.

```powershell
curl.exe -X POST "http://localhost:8082/api/rabbitmq/dlq/inspect?queueName=pedidos.aprobaciones.dlq&limit=10"
docker compose logs rabbitmq-admin
```

Buscar `DLQ_INSPECTED` con identificador de evento, cola original y causa. Comprobar también el contador de cartas muertas en RabbitMQ.
