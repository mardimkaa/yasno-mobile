param(
    [ValidateSet("public", "emulator", "usb", "lan", "custom")]
    [string]$Mode = "public",
    [string]$CustomUrl
)

$ErrorActionPreference = "Stop"

function Get-RepoRoot {
    Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
}

function Get-LanApiUrl {
    $config = Get-NetIPConfiguration |
        Where-Object { $_.IPv4DefaultGateway -ne $null -and $_.IPv4Address -ne $null } |
        Select-Object -First 1

    if (-not $config) {
        throw "Unable to detect LAN IPv4 address for mode 'lan'."
    }

    return "http://$($config.IPv4Address.IPAddress):8080/"
}

function Escape-PropertiesValue([string]$Value) {
    $Value -replace ":", "\:"
}

$repoRoot = Get-RepoRoot
$localPropertiesPath = Join-Path $repoRoot "local.properties"

if (-not (Test-Path $localPropertiesPath)) {
    throw "local.properties not found: $localPropertiesPath"
}

$apiBaseUrl = switch ($Mode) {
    "public" { "https://api.yasno.ru/" }
    "emulator" { "http://10.0.2.2:8080/" }
    "usb" { "http://127.0.0.1:8080/" }
    "lan" { Get-LanApiUrl }
    "custom" {
        if ([string]::IsNullOrWhiteSpace($CustomUrl)) {
            throw "Mode 'custom' requires -CustomUrl."
        }
        $CustomUrl
    }
}

$escapedUrl = Escape-PropertiesValue $apiBaseUrl
$newLine = "YASNO_API_BASE_URL=$escapedUrl"
$content = Get-Content -Path $localPropertiesPath -Raw

if ($content -match "(?m)^YASNO_API_BASE_URL=.*$") {
    $content = [regex]::Replace($content, "(?m)^YASNO_API_BASE_URL=.*$", $newLine)
} else {
    if (-not $content.EndsWith([Environment]::NewLine)) {
        $content += [Environment]::NewLine
    }
    $content += $newLine + [Environment]::NewLine
}

[System.IO.File]::WriteAllText($localPropertiesPath, $content)

Write-Output "YASNO_API_BASE_URL updated to $apiBaseUrl"
