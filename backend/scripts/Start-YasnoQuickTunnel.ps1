param(
    [int]$LogTail = 120,
    [switch]$SyncAndroid
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    docker compose up -d api | Out-Null
    docker compose -f docker-compose.yml -f docker-compose.tunnel.yml up -d quick-tunnel | Out-Null

    Start-Sleep -Seconds 6

    $logs = docker compose -f docker-compose.yml -f docker-compose.tunnel.yml logs quick-tunnel --tail $LogTail
    $match = $logs | Select-String -Pattern 'https://[-a-z0-9]+\.trycloudflare\.com' | Select-Object -Last 1

    if (-not $match) {
        throw "Quick tunnel URL not found in cloudflared logs."
    }

    $url = $match.Matches[-1].Value.TrimEnd('/')
    if ($SyncAndroid) {
        & (Join-Path $PSScriptRoot "Set-YasnoApiBaseUrlMode.ps1") -Mode custom -CustomUrl "$url/" | Out-Null
    }
    Write-Output $url
    Write-Output ""
    if ($SyncAndroid) {
        Write-Output "Android API base URL synced to $url/"
    } else {
        Write-Output "Use this in local.properties:"
        Write-Output "YASNO_API_BASE_URL=$url/"
    }
}
finally {
    Pop-Location
}
