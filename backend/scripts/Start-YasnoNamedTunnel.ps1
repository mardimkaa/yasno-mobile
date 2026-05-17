param(
    [int]$HealthTimeoutSec = 20,
    [switch]$SkipAndroidSync
)

$ErrorActionPreference = "Stop"

function Get-RepoRoot {
    Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
}

function Get-BackendRoot {
    Split-Path -Parent $PSScriptRoot
}

function Get-DotEnvValue([string]$Path, [string]$Key) {
    if (-not (Test-Path $Path)) {
        return $null
    }

    $line = Get-Content -Path $Path | Where-Object { $_ -match "^$Key=" } | Select-Object -First 1
    if (-not $line) {
        return $null
    }

    return ($line -split "=", 2)[1].Trim()
}

$backendRoot = Get-BackendRoot
$dotEnvPath = Join-Path $backendRoot ".env"

if (-not $env:CLOUDFLARE_TUNNEL_TOKEN) {
    $tokenFromDotEnv = Get-DotEnvValue -Path $dotEnvPath -Key "CLOUDFLARE_TUNNEL_TOKEN"
    if ($tokenFromDotEnv) {
        $env:CLOUDFLARE_TUNNEL_TOKEN = $tokenFromDotEnv
    }
}

if (-not $env:CLOUDFLARE_TUNNEL_TOKEN) {
    throw "CLOUDFLARE_TUNNEL_TOKEN is not set. Create the named tunnel in Cloudflare, add the token to backend/.env or the process environment, then run this script again."
}

if (-not $env:PUBLIC_API_HOST) {
    $publicApiHost = Get-DotEnvValue -Path $dotEnvPath -Key "PUBLIC_API_HOST"
    if (-not $publicApiHost) {
        $publicApiHost = "api.yasno.ru"
    }
    $env:PUBLIC_API_HOST = $publicApiHost
}
if (-not $env:RESET_PASSWORD_BASE_URL) {
    $resetPasswordBaseUrl = Get-DotEnvValue -Path $dotEnvPath -Key "RESET_PASSWORD_BASE_URL"
    if (-not $resetPasswordBaseUrl) {
        $resetPasswordBaseUrl = "https://$($env:PUBLIC_API_HOST)"
    }
    $env:RESET_PASSWORD_BASE_URL = $resetPasswordBaseUrl
}
if (-not $env:CORS_ALLOWED_HOSTS) {
    $corsAllowedHosts = Get-DotEnvValue -Path $dotEnvPath -Key "CORS_ALLOWED_HOSTS"
    if (-not $corsAllowedHosts) {
        $corsAllowedHosts = $env:PUBLIC_API_HOST
    }
    $env:CORS_ALLOWED_HOSTS = $corsAllowedHosts
}

Push-Location $backendRoot
try {
    docker compose up -d postgres api | Out-Null
    docker compose -f docker-compose.yml -f docker-compose.named-tunnel.yml up -d named-tunnel | Out-Null
}
finally {
    Pop-Location
}

Start-Sleep -Seconds 6
$healthUrl = "https://$($env:PUBLIC_API_HOST)/health"

try {
    $response = Invoke-WebRequest -Uri $healthUrl -UseBasicParsing -TimeoutSec $HealthTimeoutSec
    if (-not $SkipAndroidSync) {
        & (Join-Path $PSScriptRoot "Set-YasnoApiBaseUrlMode.ps1") -Mode public | Out-Null
        Write-Output "Android API base URL synced to https://$($env:PUBLIC_API_HOST)/"
    }
    Write-Output "Named tunnel is up: $healthUrl"
    Write-Output $response.Content
}
catch {
    Write-Error "Named tunnel started locally, but $healthUrl is not reachable yet. Android local.properties was left unchanged. This usually means Cloudflare DNS/hostname routing for $($env:PUBLIC_API_HOST) is not configured yet or still propagating."
    throw
}
