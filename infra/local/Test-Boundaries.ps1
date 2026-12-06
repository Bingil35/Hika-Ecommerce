param()
$ErrorActionPreference = 'Stop'
$taskRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$envFile = Join-Path $PSScriptRoot '.env'
if (-not (Test-Path -LiteralPath $envFile)) { throw 'Run Initialize-FixtureEnv.ps1 first.' }
$tokens = @{}
Get-Content -LiteralPath $envFile | ForEach-Object {
    if ($_ -match '^(HIKA_FIXTURE_(?:CALLER|UPSTREAM)_TOKEN)=(.+)$') { $tokens[$matches[1]] = $matches[2] }
}
$compose = @('compose', '--env-file', $envFile, '-f', (Join-Path $PSScriptRoot 'compose.yaml'), '-f', (Join-Path $PSScriptRoot 'compose.fixture.yaml'))
function Invoke-Compose {
    param([string[]]$Arguments)
    $ErrorActionPreference = 'Continue'
    $value = & docker @compose @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Compose failed: $($Arguments[0])" }
    return $value
}
function Assert-Status {
    param([string]$Service, [string]$Url, [int[]]$Expected, [string]$Token = '', [bool]$CheckDependencyError = $false)
    $outputPath = if ($CheckDependencyError) { '/tmp/hika-boundary-error.json' } else { '/dev/null' }
    $argsList = @('exec', '-T', $Service, 'curl', '--silent', '--show-error', '--max-time', '6', '--output', $outputPath, '--write-out', '%{http_code}')
    if ($Token) { $argsList += @('--header', "Authorization: Bearer $Token") }
    $argsList += $Url
    $actual = (Invoke-Compose -Arguments $argsList | Out-String).Trim()
    if ($actual -notmatch '^\d{3}$' -or $Expected -notcontains [int]$actual) { throw "Unexpected HTTP status: $Service expected $Expected got $actual" }
    if ($CheckDependencyError) {
        $body = (Invoke-Compose -Arguments @('exec', '-T', $Service, 'cat', $outputPath) | Out-String) | ConvertFrom-Json
        $expectedCode = if ($actual -eq '504') { 'DEPENDENCY_TIMEOUT' } else { 'DEPENDENCY_UNAVAILABLE' }
        $correlation = [guid]::Empty
        if ($body.code -ne $expectedCode -or -not [guid]::TryParseExact($body.correlation_id, 'D', [ref]$correlation)) { throw 'Invalid dependency error envelope' }
        Write-Output "PASS: Gateway outage HTTP $actual, code=$($body.code), valid correlation ID"
    }
}
Push-Location $taskRoot
try {
    $model = (Invoke-Compose -Arguments @('config', '--format', 'json') | Out-String) | ConvertFrom-Json
    foreach ($name in @('identity', 'marketplace', 'internal-gateway')) {
        if ($model.services.$name.ports) { throw "Private service has published ports: $name" }
    }
    Invoke-Compose -Arguments @('up', '-d', '--wait', '--wait-timeout', '180') | Out-Null
    Assert-Status 'public-gateway' 'http://127.0.0.1:8080/api/v1/dev/identity/marketplace-ping' 200
    Write-Output 'PASS: public Gateway -> Identity -> internal Gateway -> Marketplace'
    Assert-Status 'identity' 'http://internal-gateway:8080/internal/v1/dev/marketplace/ping' @(401, 403)
    Assert-Status 'identity' 'http://internal-gateway:8080/internal/v1/dev/marketplace/ping' @(401, 403) 'synthetic-wrong-caller-token-000000'
    Assert-Status 'identity' 'http://internal-gateway:8080/internal/v1/dev/marketplace/ping' 200 $tokens['HIKA_FIXTURE_CALLER_TOKEN']
    Assert-Status 'internal-gateway' 'http://marketplace:8082/internal/v1/dev/marketplace/ping' 401
    Write-Output 'PASS: missing/wrong caller and missing owner credential denied'
    Assert-Status 'public-gateway' 'http://127.0.0.1:8080/internal/v1/dev/marketplace/ping' @(401, 403)
    Assert-Status 'identity' 'http://internal-gateway:8080/internal/v1/dev/unknown' @(401, 403) $tokens['HIKA_FIXTURE_CALLER_TOKEN']
    Write-Output 'PASS: private/unknown routes not exposed'
    $ownerId = (Invoke-Compose -Arguments @('ps', '-q', 'marketplace') | Out-String).Trim()
    $owner = (& docker inspect $ownerId | Out-String) | ConvertFrom-Json
    if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect Marketplace container' }
    $ownerIp = ($owner[0].NetworkSettings.Networks.PSObject.Properties.Value | Select-Object -First 1).IPAddress
    if (-not $ownerIp) { throw 'Marketplace IP not found' }
    foreach ($target in @('http://marketplace:8082/internal/v1/dev/marketplace/ping', "http://${ownerIp}:8082/internal/v1/dev/marketplace/ping")) {
        & docker @compose exec -T identity curl --noproxy '*' --silent --connect-timeout 2 --max-time 3 --output /dev/null $target
        $networkExit = $LASTEXITCODE
        if ($networkExit -eq 0) { throw 'Direct owner business port reachable without Gateway' }
        if ($networkExit -notin @(6, 7, 28)) { throw "Unexpected curl failure in network check: $networkExit" }
        Write-Output "PASS: bypass blocked for $target (curl exit $networkExit)"
    }
    Write-Output 'PASS: Identity cannot bypass internal Gateway via DNS or IP'
    try {
        Invoke-Compose -Arguments @('stop', 'internal-gateway') | Out-Null
        Assert-Status 'public-gateway' 'http://127.0.0.1:8080/api/v1/dev/identity/marketplace-ping' @(503, 504) '' $true
        Write-Output 'PASS: Gateway outage fails closed, no direct fallback'
    } finally {
        Invoke-Compose -Arguments @('up', '-d', '--wait', '--wait-timeout', '180', 'internal-gateway') | Out-Null
    }
    Write-Output 'Boundary checks passed. Containers remain running; use compose down to stop.'
} finally { Pop-Location }
