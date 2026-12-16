# Lista de cotejo · EFT DSY1107
Bryan Torres y Ángel Estay · Pedidos360

**Fuente:** EFT_DSY1107_Estudiante_encargo.pdf, páginas 2–4; EFT_DSY1107_Estudiante_presentación.pdf, páginas 2–6. El encargo es grupal (20%) y la defensa se evalúa individualmente (80%). El encargo pide entregar el código por GitHub, copiando URL a AVA y correo del docente. La defensa debe durar 5 a 10 minutos; existe una contradicción entre video individual e interrogación grupal en las instrucciones, a confirmar con el docente.

## Encargo (100 puntos)

| Indicador | Peso | Implementación / respaldo | Estado |
|---|---:|---|---|
| Backend completo | 11% | Spring Boot, seis servicios, Maven verify y E2E de pedidos | Integración local validada |
| Frontend completo | 9% | Angular, CRUD, roles y analítica, compilación y 4 pruebas unitarias | Compilación, unidad, navegador simulado y navegador con Docker real validados |
| Frontend + IDaaS | 6% | OAuth 2.0 Authorization Code con PKCE S256, state, OIDC y envío de access token | PKCE/state simulado; login real SOLICITANTE observado |
| Backend + IDaaS | 6% | Resource Server, issuer, client_id, token_use, roles | 24 pruebas Java aprobadas; acceso real SOLICITANTE observado; 403 real por comprobar |
| Base de datos cloud | 6% | Entidades, repositorios JPA, propiedades RDS, Terraform | MySQL local funcional; RDS privado disponible durante el despliegue AWS |
| Compose RabbitMQ cloud | 8% | Dos nodos, cluster formation, configuración de red | Clúster local y dos nodos en AWS verificados |
| Produce/consume RabbitMQ | 12% | Backend outbox, notifications-service, tres colas/ACK | E2E validado |
| Manejo DLQ + logs | 6% | DLX, tres DLQ, tres intentos, NACK sin requeue; inspección no destructiva desde Rabbit Admin | E2E validado: DLQ y logs de inspección no destructiva |
| Rabbit Admin | 6% | Crear/eliminar exchanges, colas y bindings; Direct/Topic | E2E validado: creación y eliminación de cola, exchange y binding |
| ZooKeeper 3 y Kafka 3 | 15% | docker-compose.yml, quorum, brokers, almacenamiento | Quorum y brokers verificados |
| Produce/consume Kafka | 10% | Outbox, reportería, auditoría, grupos separados y deduplicación | E2E validado |
| Kafka Admin | 5% | AdminClient, topics/config/partitions/groups | E2E validado: creación, cambio de configuración/particiones y eliminación de tópico temporal |

No asignar nota estimada como resultado real: el docente decide el nivel y requiere comprobar en nube varios puntos.

## Defensa (100 puntos)

| Indicador | Peso | Qué mostrar en vivo |
|---|---:|---|
| Instancia API Manager cloud | 7% | API Gateway HTTP API, stage $default |
| Rutas del API Manager | 9% | GET/POST/PUT/DELETE de pedidos; aprobar/rechazar, datos, reportes y auditoría; ALB y VPC Link |
| Frontend llama API Manager | 9% | Network del navegador: URL de Gateway y respuestas; ocultar JWT |
| API Manager valida JWT | 10% | Sin token 401; token inválido 401; token válido 200; rol insuficiente 403 desde Spring |
| Tenant y usuarios | 6% | Cognito User Pool, dos usuarios y grupos, sin mostrar contraseñas |
| OAuth 2.0 y OIDC | 11% | App client, callback HTTPS, code+PKCE; inicio real y regreso a Angular |
| Backend/frontend desplegados | 9% | Amplify HTTPS, EC2 Compose, targets saludables y RDS privado |
| Dos nodos RabbitMQ | 2% | Pestaña Nodes con ambas instancias |
| Clúster RabbitMQ | 5% | Estado de clúster y nodos unidos |
| Tres colas funcionales | 6% | Eventos generales, aprobaciones, rechazos; consumidores |
| DLQ por cola | 6% | Provocar un fallo controlado y ver DLQ correspondiente; inspeccionar sin borrar |
| Direct y Topic | 5% | Exchanges, routing keys y bindings |
| Dos tópicos 3x3 | 9% | Kafka UI: pedidos.eventos.v1 y pedidos.auditoria.v1, 3 particiones/3 réplicas cada uno |
| Kafka UI | 6% | Kafka UI: brokers, topics, consumer groups y lag |

La infraestructura cloud se desplegó el 16-12-2026; requiere una sesión AWS Academy activa para repetir la demostración. Se observaron 401 sin JWT, login SOLICITANTE y creación de un pedido; la prueba cloud de APROBADOR y 403 sigue pendiente. Los resultados locales no sustituyen la demostración cloud de los indicadores que explícitamente la exigen. Las APIs administrativas quedan restringidas a la máquina de aplicación/túneles SSH, no a la entrada pública de la aplicación.
