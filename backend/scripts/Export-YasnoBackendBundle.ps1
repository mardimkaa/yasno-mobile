[CmdletBinding()]
param(
    [string]$OutputRoot,
    [string]$BundlePrefix = "yasno-backend-bundle",
    [string]$ApiImage = "backend-api:latest",
    [string]$ApiContainerName = "yasno-api",
    [string]$PostgresContainerName = "yasno-postgres",
    [string]$UploadsVolumeName = "backend_uploads"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

function Get-BackendRoot {
    Split-Path -Parent $PSScriptRoot
}

function Assert-Command([string]$Name) {
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "Required command not found: $Name"
    }
}

function Get-ContainerState([string]$ContainerName) {
    $stateJson = docker inspect $ContainerName --format '{{json .State}}'
    if (-not $stateJson) {
        throw "Container not found: $ContainerName"
    }
    $stateJson | ConvertFrom-Json
}

function Assert-RunningContainer([string]$ContainerName) {
    $state = Get-ContainerState -ContainerName $ContainerName
    if (-not $state.Running) {
        throw "Container $ContainerName is not running."
    }
}

function Write-Section([string]$Message) {
    Write-Host "==> $Message"
}

$backendRoot = Get-BackendRoot
if (-not $OutputRoot) {
    $OutputRoot = Join-Path $backendRoot ".migration-export"
}

Assert-Command -Name "docker"
Assert-RunningContainer -ContainerName $ApiContainerName
Assert-RunningContainer -ContainerName $PostgresContainerName

$null = docker image inspect $ApiImage | Out-Null
$null = docker volume inspect $UploadsVolumeName | Out-Null

$timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$bundleName = "$BundlePrefix-$timestamp"
$bundleDir = Join-Path $OutputRoot $bundleName
$bundleArchivePath = Join-Path $OutputRoot "$bundleName.tar.gz"

New-Item -ItemType Directory -Force -Path $bundleDir | Out-Null

$apiImageTarPath = Join-Path $bundleDir "api-image.tar"
$postgresDumpPath = Join-Path $bundleDir "postgres.dump"
$uploadsArchivePath = Join-Path $bundleDir "uploads.tar.gz"
$manifestPath = Join-Path $bundleDir "manifest.json"
$checksumsPath = Join-Path $bundleDir "SHA256SUMS.txt"

Write-Section "Exporting API image $ApiImage"
docker save --output $apiImageTarPath $ApiImage

Write-Section "Creating PostgreSQL custom dump from $PostgresContainerName"
try {
    docker exec $PostgresContainerName sh -lc 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc -f /tmp/postgres.dump'
    docker cp "${PostgresContainerName}:/tmp/postgres.dump" $postgresDumpPath
}
finally {
    docker exec $PostgresContainerName sh -lc 'rm -f /tmp/postgres.dump' | Out-Null
}

Write-Section "Archiving uploads volume $UploadsVolumeName"
docker run --rm `
    -v "${UploadsVolumeName}:/source" `
    -v "${bundleDir}:/backup" `
    alpine:3.20 `
    sh -lc 'tar -czf /backup/uploads.tar.gz -C /source .'

Write-Section "Copying server runtime files into bundle"
Copy-Item (Join-Path $backendRoot "docker-compose.server.yml") $bundleDir
Copy-Item (Join-Path $backendRoot "Caddyfile") $bundleDir
Copy-Item (Join-Path $backendRoot ".env.server.example") $bundleDir
Copy-Item (Join-Path $backendRoot "DOCKER_SERVER_MIGRATION.md") $bundleDir
Copy-Item (Join-Path $backendRoot "scripts\import-yasno-backend-bundle.sh") $bundleDir

$apiImageInspect = docker image inspect $ApiImage | ConvertFrom-Json
$apiContainerInspect = docker inspect $ApiContainerName | ConvertFrom-Json
$postgresContainerInspect = docker inspect $PostgresContainerName | ConvertFrom-Json

$manifest = [ordered]@{
    bundle_name = $bundleName
    created_at_utc = (Get-Date).ToUniversalTime().ToString("o")
    source_backend_root = $backendRoot
    source_host = $env:COMPUTERNAME
    included_artifacts = @(
        "api-image.tar",
        "postgres.dump",
        "uploads.tar.gz",
        "docker-compose.server.yml",
        "Caddyfile",
        ".env.server.example",
        "DOCKER_SERVER_MIGRATION.md",
        "import-yasno-backend-bundle.sh"
    )
    excluded_artifacts = @(
        "backend/.env",
        "Cloudflare tunnel tokens",
        "Docker volumes outside backend_uploads",
        "Windows firewall, portproxy and local Android settings"
    )
    docker = [ordered]@{
        api_image = [ordered]@{
            name = $ApiImage
            id = $apiImageInspect[0].Id
            digest = $apiImageInspect[0].RepoDigests[0]
        }
        containers = @(
            [ordered]@{
                name = $ApiContainerName
                id = $apiContainerInspect[0].Id
                status = $apiContainerInspect[0].State.Status
            },
            [ordered]@{
                name = $PostgresContainerName
                id = $postgresContainerInspect[0].Id
                status = $postgresContainerInspect[0].State.Status
            }
        )
        volumes = @(
            [ordered]@{
                name = $UploadsVolumeName
                purpose = "Uploaded files served from /uploads"
            },
            [ordered]@{
                name = "backend_pgdata"
                purpose = "Live PostgreSQL data volume represented in postgres.dump"
            }
        )
    }
}

$manifest | ConvertTo-Json -Depth 6 | Set-Content -Path $manifestPath -Encoding utf8

$filesForChecksums = Get-ChildItem -Path $bundleDir -File |
    Where-Object { $_.Name -ne "SHA256SUMS.txt" } |
    Sort-Object Name

$checksumLines = foreach ($file in $filesForChecksums) {
    $hash = (Get-FileHash -Path $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    "{0} *{1}" -f $hash, $file.Name
}
$checksumLines | Set-Content -Path $checksumsPath -Encoding ascii

if (Get-Command tar -ErrorAction SilentlyContinue) {
    Write-Section "Packing tar.gz archive"
    if (Test-Path $bundleArchivePath) {
        Remove-Item -LiteralPath $bundleArchivePath -Force
    }
    tar -czf $bundleArchivePath -C $OutputRoot $bundleName
}

Write-Host ""
Write-Host "Bundle directory: $bundleDir"
if (Test-Path $bundleArchivePath) {
    Write-Host "Bundle archive:   $bundleArchivePath"
}
