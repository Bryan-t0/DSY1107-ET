# Pedidos360 EFT: despliegue cloud

**Estado al 16-12-2026:** infraestructura aplicada en AWS Academy; EC2, RDS, Amplify, Cognito, Gateway y ALB verificados durante el laboratorio. La disponibilidad actual depende de una sesión activa. La prueba cloud completa de roles y consolas sigue pendiente de verificación.

## Diseño

```mermaid
flowchart LR
    U[Usuario] --> F[Angular · Amplify Hosting]
    F <-->|Code + PKCE| C[Cognito · User Pool]
    F -->|Access token HTTPS| G[API Gateway · JWT authorizer]
    G --> L[VPC Link + ALB interno]
    L --> B[Backend]
    L --> R[Reporting]
    L --> A[Audit]
    B --> D[(RDS MySQL privado)]
    R --> D
    A --> D
    B --> Q[RabbitMQ 2 nodos]
    B --> K[Kafka 3 brokers + 3 ZooKeeper]
    Q --> N[Notifications]
    K --> R
    K --> A
```

El ALB solo recibe tráfico del VPC Link; EC2 solo acepta los puertos de aplicación desde el ALB y SSH desde el CIDR personal. RDS no es público. Los servicios administrativos de mensajería quedan en la red Docker; para revisar sus interfaces, usar túneles SSH. Las contraseñas se generan al aplicar Terraform y no deben aparecer en capturas, commits ni el informe. El perfil cloud valida el JWT; el perfil local no lo hace.

**Alcance del laboratorio:** una EC2 para todos los contenedores (no tolera la pérdida del host), dos zonas para las subredes del balanceador/RDS, RDS de una instancia y un usuario de base de datos compartido para el ejercicio. En producción separaríamos nodos, distribuiríamos brokers entre zonas, aplicaríamos mínimo privilegio por servicio y verificaríamos TLS de extremo a extremo. Los servicios deben estar permitidos por Learner Lab; las cuotas, permisos y presupuesto deben revisarse en cada sesión. En el despliegue se utilizó t3.large por restricciones del laboratorio.

## Antes de crear recursos (Windows)

1. Obtener créditos, iniciar Learner Lab y configurar las credenciales temporales en AWS CLI de forma privada, incluyendo el token de sesión. No compartirlas.
2. Comprobar con `aws sts get-caller-identity` y verificar la región, par de claves y VPC en la consola.
3. Usar la rama `main` de la ET. Instalar Terraform y AWS CLI si aún no están disponibles. La clave privada se mantiene fuera del repositorio.
4. En PowerShell:

```powershell
git switch main
git pull --ff-only origin main
Copy-Item terraform/eft-cloud/terraform.tfvars.example terraform/eft-cloud/terraform.tfvars
# Editar terraform.tfvars: IP pública personal /32, key_name y región.
terraform -chdir=terraform/eft-cloud init
terraform -chdir=terraform/eft-cloud validate
terraform -chdir=terraform/eft-cloud plan -out=eft.tfplan
```

Revisar el plan, disponibilidad de servicios y estimación de costos ANTES de ejecutar `terraform -chdir=terraform/eft-cloud apply eft.tfplan`. No aplicar mientras falten créditos. Mantener copia privada del estado Terraform.

## Posterior a una aplicación exitosa

Obtener la IP de EC2 y transferir las variables por SSH/SCP. Sustituir la ruta de la clave por la propia; no mostrar el contenido del archivo generado.

```powershell
$ip = terraform -chdir=terraform/eft-cloud output -raw app_public_ip
$envPath = Join-Path ([IO.Path]::GetTempPath()) ("eft-" + [Guid]::NewGuid() + ".env")
try {
  terraform -chdir=terraform/eft-cloud output -raw cloud_env | Set-Content -Encoding ascii $envPath
  scp -i C:\ruta\vockey.pem $envPath "ubuntu@${ip}:~/eft.env"
} finally {
  Remove-Item $envPath -Force -ErrorAction SilentlyContinue
}
ssh -i C:\ruta\vockey.pem "ubuntu@$ip"
```

En EC2, esperar a cloud-init y clonar la rama (si el repo es privado, usar un mecanismo de acceso de solo lectura sin poner tokens en comandos). En una sesión nueva para captar el grupo docker:

```bash
sudo cloud-init status --wait
git clone -b main https://github.com/Bryan-t0/DSY1107-ET.git
cd DSY1107-ET
mv ~/eft.env .env.cloud
chmod 600 .env.cloud
export COMPOSE_PARALLEL_LIMIT=1
docker compose --env-file .env.cloud -f docker-compose.yml -f docker-compose.cloud.yml --profile app up -d --build
docker compose --env-file .env.cloud -f docker-compose.yml -f docker-compose.cloud.yml --profile app ps
```

Desde Windows, publicar el frontend en Amplify:

```powershell
./scripts/publish-eft-frontend.ps1
```

Crear dos usuarios de prueba en el pool de Cognito: uno miembro de SOLICITANTE y otro APROBADOR. Establecer contraseñas privadas y realizar el primer acceso para cambiarlas. Revisar los targets saludables en el ALB y que el VPC Link esté AVAILABLE.

## Verificación funcional de Gateway y roles

Tras confirmar el acceso HTTPS, iniciar sesión con cada usuario. Copiar los access tokens de los usuarios de prueba únicamente a la entrada oculta del siguiente script ejecutado en tu propia terminal. No pegarlos en el chat ni incluirlos en capturas. El script crea un pedido de demostración, intenta aprobarlo con el solicitante, después lo aprueba correctamente con el aprobador y comprueba auditoría.

```powershell
$api = terraform -chdir=terraform/eft-cloud output -raw api_url
./scripts/verify-eft-cloud.ps1 -ApiUrl $api
```

Para revisar herramientas privadas, abrir túnel desde Windows con la clave correspondiente:

```powershell
ssh -i C:\ruta\vockey.pem -N -L 15674:127.0.0.1:15674 -L 8090:127.0.0.1:8090 -L 8082:127.0.0.1:8082 -L 8085:127.0.0.1:8085 "ubuntu@$ip"
```

RabbitMQ Management: http://localhost:15674. Kafka UI: http://localhost:8090. Cierra el túnel al terminar. Usa la contraseña RabbitMQ generada, no la local; Kafka Admin cloud requiere Bearer APROBADOR. No exponer estos puertos en el security group.

## Checklist de evidencias para repetir la demostración (no simular)

- URL HTTPS de Amplify, inicio de sesión real, roles y creación de un pedido.
- Solicitud sin token rechazada por API Gateway y operación de aprobación rechazada al solicitante.
- Aprobar/rechazar con el aprobador; mostrar métricas y auditoría posteriores.
- RDS disponible y privado, rutas de API Gateway con authorizer, ALB interno con targets sanos.
- RabbitMQ: clúster, exchanges, colas, mensajes y DLQ; Kafka: brokers, topics, particiones y grupos.
- Registrar resultados reales de cada prueba. Si algo falla, explicar la limitación sin presentarlo como aprobado.

Después de la evaluación y con autorización del equipo, respaldar lo necesario y revisar `terraform destroy` para evitar costos innecesarios. No destruir datos que deban conservarse.
