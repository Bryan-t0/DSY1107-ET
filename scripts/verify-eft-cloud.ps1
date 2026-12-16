# Prueba manual asistida. Ejecutar SOLO tras desplegar AWS y con usuarios de prueba.
# No envíes los JWT al chat, correo ni Git. Las entradas se leen sin mostrarlas.
param([Parameter(Mandatory=$true)][string]$ApiUrl)
$ErrorActionPreference = 'Stop'
$ApiUrl = $ApiUrl.TrimEnd('/')
if (!$ApiUrl.StartsWith('https://')) { throw 'Usa la URL HTTPS de API Gateway de EFT.' }
Write-Host 'Esta prueba crea y aprueba UN pedido de demostración en la base cloud.'
function Read-PrivateToken([string]$Prompt) {
    $secret = Read-Host -Prompt $Prompt -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
    try {
        $value = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr).Trim()
        if ($value -notmatch '^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$') {
            throw 'La entrada no tiene formato JWT.'
        }
        return $value
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
        $secret.Dispose()
    }
}
function Check-Api([string]$Label, [string]$Method, [string]$Path, [string]$Token, [int[]]$Expected, $Body = $null) {
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    $params = @{Uri="$ApiUrl$Path"; Method=$Method; Headers=$headers; UseBasicParsing=$true; TimeoutSec=25; ErrorAction='Stop'}
    if ($null -ne $Body) {
        $params.ContentType = 'application/json'
        $params.Body = ($Body | ConvertTo-Json -Compress)
    }
    $result = $null
    try {
        $response = Invoke-WebRequest @params
        $status = [int]$response.StatusCode
        if ($response.Content -and $response.Headers['Content-Type'] -match 'json') {
            $result = $response.Content | ConvertFrom-Json
        }
    } catch {
        if (!$_.Exception.Response) { throw "Fallo de conexion durante: $Label" }
        $status = [int]$_.Exception.Response.StatusCode
    }
    if ($Expected -notcontains $status) { throw "FALLO: $Label, HTTP $status (esperado: $($Expected -join ', '))" }
    Write-Host "OK: $Label - HTTP $status"
    return $result
}
try {
    Check-Api 'Sin Bearer' GET '/pedidos' '' @(401) | Out-Null
    Check-Api 'Bearer invalido' GET '/pedidos' 'token.no.valido' @(401) | Out-Null
    $solicitante = Read-PrivateToken 'Access token SOLICITANTE (no ID token)'
    $aprobador = Read-PrivateToken 'Access token APROBADOR (no ID token)'
    Check-Api 'Solicitante lista pedidos' GET '/pedidos' $solicitante @(200) | Out-Null
    Check-Api 'Solicitante no puede consultar datos de aprobador' GET '/datos' $solicitante @(403) | Out-Null
    $desc = "EFT prueba cloud " + [DateTime]::UtcNow.ToString('yyyyMMddHHmmss')
    $pedido = Check-Api 'Solicitante crea pedido' POST '/pedidos' $solicitante @(200,201) @{descripcion=$desc}
    $id = $pedido.id
    if (!$id) { throw 'No se recibio identificador del pedido.' }
    Check-Api 'Solicitante no puede aprobar' PUT "/pedidos/$id/aprobar" $solicitante @(403) @{comentario='Prueba rol'} | Out-Null
    Check-Api 'Aprobador autorizado' GET '/datos' $aprobador @(200) | Out-Null
    $approved = Check-Api 'Aprobador aprueba pedido' PUT "/pedidos/$id/aprobar" $aprobador @(200) @{comentario='Validacion EFT'}
    if ($approved.estado -ne 'APROBADO') { throw 'El pedido no quedo aprobado.' }
    Check-Api 'Reporteria accesible a APROBADOR' GET '/reportes/metricas' $aprobador @(200) | Out-Null
    $auditOk = $false
    for ($i=0; $i -lt 20; $i++) {
        $data = Check-Api 'Auditoria accesible a APROBADOR' GET "/auditoria/eventos?pedidoId=$id" $aprobador @(200)
        if ($data.totalElements -ge 2) { $auditOk=$true; break }
        Start-Sleep -Seconds 3
    }
    if (!$auditOk) { throw 'Auditoria no recibio creacion y aprobacion en el plazo.' }
    Write-Host "OK: pedido de prueba #$id aprobado y auditado. JWT no incluidos en salida."
} finally {
    Remove-Variable solicitante,aprobador -ErrorAction SilentlyContinue
}
