# Ejecutar desde el proyecto tras desplegar terraform/eft-cloud y configurar AWS CLI.
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
$configPath = 'frontend-angular/public/config.json'
$originalConfig = [IO.File]::ReadAllBytes((Join-Path (Get-Location) $configPath))
$zip = Join-Path ([IO.Path]::GetTempPath()) ("pedidos360-eft-" + [Guid]::NewGuid() + ".zip")
try {
    $tfPath = 'terraform/eft-cloud'
    $config = terraform "-chdir=$tfPath" output -raw frontend_config
    if ($LASTEXITCODE -ne 0) { throw 'Falta aplicar el stack EFT cloud.' }
    $appId = terraform "-chdir=$tfPath" output -raw amplify_app_id
    $region = terraform "-chdir=$tfPath" output -raw aws_region
    $config | Set-Content -Encoding ascii $configPath
    Push-Location frontend-angular
    try {
        npm.cmd ci
        if ($LASTEXITCODE -ne 0) { throw 'npm ci fallo' }
        npm.cmd run build
        if ($LASTEXITCODE -ne 0) { throw 'npm build fallo' }
    } finally { Pop-Location }
    $dist = 'frontend-angular/dist/frontend-angular/browser'
    if (!(Test-Path "$dist/index.html") -or !(Test-Path "$dist/config.json")) { throw 'Bundle incompleto.' }
    Compress-Archive -Path "$dist/*" -DestinationPath $zip -Force
    $deployment = aws amplify create-deployment --region $region --app-id $appId --branch-name main --output json | ConvertFrom-Json
    if ($LASTEXITCODE -ne 0 -or !$deployment.jobId) { throw 'No se pudo crear despliegue Amplify.' }
    curl.exe --fail --silent --show-error -X PUT --upload-file $zip $deployment.zipUploadUrl
    if ($LASTEXITCODE -ne 0) { throw 'Fallo de subida a Amplify.' }
    aws amplify start-deployment --region $region --app-id $appId --branch-name main --job-id $deployment.jobId | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Fallo de inicio en Amplify.' }
    for ($i=0; $i -lt 60; $i++) {
        $state = aws amplify get-job --region $region --app-id $appId --branch-name main --job-id $deployment.jobId --query 'job.summary.status' --output text
        if ($state -eq 'SUCCEED') {
            terraform "-chdir=$tfPath" output -raw frontend_url
            return
        }
        if ($state -in @('FAILED','CANCELLED')) { throw "Amplify: $state" }
        Start-Sleep -Seconds 5
    }
    throw 'Amplify aun no confirma el despliegue. Revisar consola.'
} finally {
    [IO.File]::WriteAllBytes((Join-Path (Get-Location) $configPath), $originalConfig)
    if (Test-Path $zip) { Remove-Item $zip -Force }
    Pop-Location
}
