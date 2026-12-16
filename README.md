# DSY1107 · ET · Pedidos360

Evolución de EV2 con Kafka para reportería y auditoría. Angular, Spring Boot 3.5.5 / Java 21, MySQL, Cognito y RabbitMQ. La pauta recibida se titula EP5; EV3 es el nombre acordado para la entrega.

```mermaid
flowchart LR
    U[Angular + Cognito JWT] --> B[Backend de pedidos]
    B --> DB[(MySQL: pedidos y outbox)]
    DB --> P[Publicador de pendientes]
    P --> R[RabbitMQ: notificaciones y DLQ]
    P --> K1[Kafka: pedidos.eventos.v1]
    P --> K2[Kafka: pedidos.auditoria.v1]
    K1 --> REP[Reportería persistente]
    K2 --> AUD[Auditoría persistente]
    U --> REP
    U --> AUD
```

El pedido y sus entregas pendientes se guardan en una misma transacción. Kafka complementa RabbitMQ. Los consumidores deduplican por eventId y mantienen datos persistentes. El panel consulta cada cinco segundos.

- [Arranque, endpoints y demostración](docs/ARRANQUE-EV3.md).
- [Guía de defensa: conceptos, ejemplos y preguntas del profesor](docs/DEFENSA-EV3.md).
- [Correspondencia con la pauta](docs/PAUTA-EV3.md).
- [Resultados de validación](docs/VALIDACION.md).
- [Qué aprovechamos de la actividad del compañero](docs/APORTE-ACTIVIDAD-N3.md).

```powershell
./scripts/start-local.ps1
# En otra terminal:
cd frontend-angular
npm ci
npm start -- --port 5173
```

Componentes nuevos: event-contracts (biblioteca DTO), reporting-service, audit-service y kafka-admin. Compose incluye tres brokers, ZooKeeper, Kafka UI, dos nodos RabbitMQ y MySQL.

Los commits y el push los realiza el estudiante. El nombre del remoto sigue siendo EV2 hasta cambiarlo en GitHub. Los despliegues AWS son manuales; la infraestructura EV2 no despliega automáticamente los nuevos componentes.
