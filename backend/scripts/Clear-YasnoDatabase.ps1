param(
    [string]$PostgresContainer = "yasno-postgres",
    [string]$PostgresUser = "yasno",
    [string]$PostgresDb = "yasno",
    [string]$KeepTables = "flyway_schema_history",
    [switch]$Force
)

$ErrorActionPreference = "Stop"

if (-not $Force) {
    Write-Error "This deletes all data from database '$PostgresDb' in container '$PostgresContainer'. Re-run with -Force to continue."
}

docker inspect $PostgresContainer *> $null
if ($LASTEXITCODE -ne 0) {
    throw "Postgres container not found: $PostgresContainer"
}

Write-Host "[clear-db] waiting for postgres readiness"
$ready = $false
for ($i = 0; $i -lt 30; $i++) {
    docker exec $PostgresContainer pg_isready -U $PostgresUser -d $PostgresDb *> $null
    if ($LASTEXITCODE -eq 0) {
        $ready = $true
        break
    }
    Start-Sleep -Seconds 2
}

if (-not $ready) {
    throw "Postgres is not ready in container: $PostgresContainer"
}

$escapedKeepTables = $KeepTables.Replace("'", "''")
$sql = @"
DO `$`$
DECLARE
    tables_to_keep text[] := string_to_array('$escapedKeepTables', ',');
    tables_to_truncate text;
BEGIN
    SELECT string_agg(format('%I.%I', schemaname, tablename), ', ')
    INTO tables_to_truncate
    FROM pg_tables
    WHERE schemaname = 'public'
      AND NOT (tablename = ANY (tables_to_keep));

    IF tables_to_truncate IS NULL THEN
        RAISE NOTICE 'No tables to truncate.';
    ELSE
        EXECUTE 'TRUNCATE TABLE ' || tables_to_truncate || ' RESTART IDENTITY CASCADE';
    END IF;
END `$`$;
"@

Write-Host "[clear-db] truncating public tables except: $KeepTables"
$sql | docker exec -i $PostgresContainer psql -v ON_ERROR_STOP=1 -U $PostgresUser -d $PostgresDb
if ($LASTEXITCODE -ne 0) {
    throw "Database cleanup failed"
}

Write-Host "[clear-db] done"
