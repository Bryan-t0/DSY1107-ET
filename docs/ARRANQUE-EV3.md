# Arranque y demostración de Pedidos360 EV3

Requiere Docker Desktop en modo Linux, JDK 21, Maven y Node compatible con Angular 22 (el pipeline usa Node 24). El entorno incluye tres brokers y varios servicios Java; asigna memoria suficiente a Docker.

Desde la raíz, en PowerShell:

```powershell
./scripts/start-local.ps1
cd frontend-angular
npm ci
npm start -- --port 5173
```

El script levanta infraestructura y microservicios, y activa `modoLocal` en `frontend-angular/public/config.json`. Cambia al rol APROBADOR en la pantalla para mostrar métricas y auditoría. El perfil local permite la demostración sin JWT y no debe usarse en producción.

| Componente | Puerto | Función |
|---|---:|---|
| Angular | 5173 | Login, pedidos, métricas, historial |
| Backend | 8080 | Pedidos y outbox |
| Notificaciones | 8081 | RabbitMQ y DLQ; notificaciones en logs |
| RabbitMQ Admin | 8082 | Administración heredada |
| Reportería | 8083 | /reportes/metricas |
| Auditoría | 8084 | /auditoria/eventos |
| Kafka Admin | 8085 | /kafka/topics, /kafka/groups |
| Kafka UI | 8090 | Inspección visual |
| RabbitMQ Management | 15674 | Consola RabbitMQ |
| MySQL | 3307 | Base persistente |
| Kafka | 9092, 9093, 9094 | Brokers accesibles desde Windows |

Credenciales locales: MySQL `root / pedidos-local-demo`; RabbitMQ `admin / admin123`. Cambiables con `LOCAL_DB_PASSWORD` y `LOCAL_RABBIT_PASSWORD` antes del primer arranque. No son credenciales cloud.

Kafka Admin crea los tópicos y las DLT. Si inició antes que el clúster y no pudo crearlos, revisa los logs y reinícialo:

```powershell
docker compose logs --tail 100 kafka-admin
docker compose restart kafka-admin
./scripts/demo.ps1
```

Para detener conservando datos:

```powershell
docker compose --profile app stop
```

## Desarrollo con Java en el host

```powershell
docker compose up -d
mvn -B -ntp install
```

Ejecuta cada JAR con `--spring.profiles.active=local`. Para el backend define DB_URL hacia MySQL en localhost:3307, DB_USERNAME y DB_PASSWORD. Desde Windows configura también RABBITMQ_PORT=5674 para conectar a los nodos de esta demo. Reportería y auditoría admiten H2 persistente local si no defines DB_URL. Los servicios heredados usan otros puertos por defecto: pasa `--server.port=8081` a notificaciones y `--server.port=8082` a RabbitMQ Admin. No inicies la misma aplicación en Docker y Java sobre el mismo puerto.

## Cognito y cloud

Usa un perfil distinto de local y configura COGNITO_ISSUER, COGNITO_CLIENT_ID, DB_URL, DB_USERNAME, DB_PASSWORD, KAFKA_BOOTSTRAP_SERVERS y RABBITMQ_HOST. En config.json usa modoLocal=false y URLs accesibles para los tres servicios. Ajusta los orígenes CORS para el frontend desplegado.

Los endpoints nuevos requieren APROBADOR fuera de local. La EFT tiene ahora una configuración separada en [DESPLIEGUE-EFT-CLOUD.md](DESPLIEGUE-EFT-CLOUD.md). No usar los workflows históricos Backend Deploy/Frontend Deploy para esta infraestructura. Los perfiles local y cloud se deben mantener separados. start-local.ps1 cambia config.json a modoLocal=true solo para la demostración; no confirmar ese cambio en Git ni publicar esa configuración en Amplify.

## Administración Kafka

```powershell
Invoke-RestMethod http://localhost:8085/kafka/topics
Invoke-RestMethod http://localhost:8085/kafka/topics/pedidos.eventos.v1
Invoke-RestMethod http://localhost:8085/kafka/groups
Invoke-RestMethod http://localhost:8085/kafka/groups/pedidos360-reporting-v1

$topic = @{name='pedidos.demo';partitions=1;replicationFactor=3;configs=@{'retention.ms'='3600000';'cleanup.policy'='delete'}} | ConvertTo-Json
Invoke-RestMethod -Method Post http://localhost:8085/kafka/topics -ContentType application/json -Body $topic
Invoke-RestMethod -Method Put http://localhost:8085/kafka/topics/pedidos.demo/configs -ContentType application/json -Body '{"retention.ms":"7200000"}'
Invoke-RestMethod -Method Put http://localhost:8085/kafka/topics/pedidos.demo/partitions -ContentType application/json -Body '{"total":2}'
Invoke-RestMethod -Method Delete http://localhost:8085/kafka/topics/pedidos.demo
```

Fuera de local agrega un JWT APROBADOR. Usa pedidos.demo para cambios destructivos. Kafka permite aumentar particiones, no reducirlas. Aumentarlas cambia el mapeo de claves.

## Mensajes defectuosos

```powershell
'no-es-json' | docker compose exec -T kafka-1 kafka-console-producer --bootstrap-server kafka-1:29092 --topic pedidos.eventos.v1
```

Después de los reintentos, inspecciona pedidos.eventos.v1.DLT en Kafka UI. Ejecuta demo.ps1 para comprobar que los eventos siguientes siguen procesándose.

Para demostrar caída de Kafka, detén solo los tres brokers de este Compose, crea un pedido, observa la outbox pendiente y vuelve a iniciarlos. Espera su recuperación y comprueba la entrega. No borres volúmenes.

## Pruebas

```powershell
./scripts/build.ps1
```

Incluyen rollback conjunto pedido/outbox, tres destinos, publicación fallida y recuperación, deduplicación, validación y continuidad después de payload inválido, además de las pruebas heredadas.
