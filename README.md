# DSY1107 · EFT · Pedidos360

**Integrantes:** Bryan Torres y Ángel Estay.

Evolución de EV1, EV2 y EV3 hacia la Evaluación Final Transversal; Kafka para reportería y auditoría. Angular, Spring Boot 3.5.5 / Java 21, MySQL, Cognito y RabbitMQ. La rama de trabajo es `feature/eft`; la rama `main` conserva la versión EV3 hasta validar la entrega.

```mermaid
flowchart LR
    U[Angular + Cognito JWT] --> B[Backend de pedidos]
    B --> DB[(MySQL: pedidos y outbox)]
    DB --> P[Publicador de pendientes]
    P --> R[RabbitMQ: Direct + Topic, tres colas y tres DLQ]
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

Componentes nuevos: event-contracts (biblioteca DTO), reporting-service, audit-service y kafka-admin. Compose EFT incluye tres brokers, tres nodos ZooKeeper, Kafka UI, dos nodos RabbitMQ y MySQL.

## Validación EFT (local)

- `mvn -B -ntp verify`: pruebas de Java y enrutamiento RabbitMQ.
- `docker compose --profile app config --quiet`: sintaxis y referencias de Compose.
- `docker compose --profile app up -d --build` y `python scripts/verify-eft.py`: verificación real de ZooKeeper, Kafka, RabbitMQ, DLQ, auditoría y reportería. Solo ejecutar en un entorno de demostración; crea pedidos y mensajes de error controlados.
- Workflow [EFT Integration](.github/workflows/eft_integration.yml): ejecuta la prueba en GitHub Actions sin AWS ni cambios en datos del alumno.

El perfil local no valida Cognito. El despliegue cloud y la autenticación real requieren comprobación independiente.

## Despliegue EFT cloud (pendiente de AWS)

[Guía de despliegue, arquitectura, seguridad y evidencias pendientes](docs/DESPLIEGUE-EFT-CLOUD.md). Terraform en `terraform/eft-cloud`; Compose de nube separado del entorno local. Validación automatizada sin crear recursos AWS en el workflow `EFT Cloud Validate`.

## Entrega y defensa EFT

- [Lista de cotejo EFT: encargo (20%) y defensa (80%)](docs/PAUTA-EFT.md).
- [Guion de demostración y preguntas de defensa](docs/DEFENSA-EFT.md).
- [Bitácora de evidencias y pruebas EFT](docs/VALIDACION-EFT.md).
- La entrega formal indicada en la pauta es la URL del código GitHub (en AVA y al docente). El informe adicional, si se solicita, debe usar resultados reales.
