# Gera .env a partir de .env.example com segredos aleatorios. Idempotente: nao sobrescreve .env existente.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
if (Test-Path .env) { Write-Host '.env ja existe - nada a fazer.'; exit 0 }

function New-Secret([int]$Bytes = 32) {
    $b = New-Object byte[] $Bytes
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($b)
    $rng.Dispose()
    ([Convert]::ToBase64String($b)).TrimEnd('=').Replace('+', 'A').Replace('/', 'B')
}

$c = Get-Content .env.example -Raw
$c = $c.Replace('change-me-jwt-secret', (New-Secret 48))
$c = $c.Replace('change-me-db-password', (New-Secret 24))
$c = $c.Replace('change-me-db-app-password', (New-Secret 24))
$c = $c.Replace('change-me-storage-password', (New-Secret 24))
[IO.File]::WriteAllText((Join-Path (Get-Location) '.env'), $c, (New-Object Text.UTF8Encoding($false)))
Write-Host '.env criado. Preencha STRIPE_SECRET_KEY / STRIPE_WEBHOOK_SECRET (modo teste) e rode: docker compose up --build'
