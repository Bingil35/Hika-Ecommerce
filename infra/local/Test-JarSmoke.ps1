param()
$ErrorActionPreference = 'Stop'
$taskRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$processes = New-Object 'System.Collections.Generic.List[System.Diagnostics.Process]'
$ports = @{}
function New-LocalPort {
    $listener = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback, 0)
    $listener.Start()
    try { return $listener.LocalEndpoint.Port } finally { $listener.Stop() }
}
function Start-App {
    param([string]$Name, [string]$Service, [string]$Profiles, [string[]]$Extra, [string]$Caller = '', [string]$Upstream = '')
    $port = New-LocalPort
    $management = New-LocalPort
    $ports[$Name] = $port
    [xml]$pom = Get-Content (Join-Path $taskRoot 'pom.xml')
    $jar = Join-Path $taskRoot "services/$Service/target/$Service-$($pom.project.version).jar"
    if (-not (Test-Path -LiteralPath $jar)) { throw "Build executable JAR first: $Service" }
    $savedCaller = $env:HIKA_FIXTURE_CALLER_TOKEN
    $savedUpstream = $env:HIKA_FIXTURE_UPSTREAM_TOKEN
    try {
        $env:HIKA_FIXTURE_CALLER_TOKEN = $Caller
        $env:HIKA_FIXTURE_UPSTREAM_TOKEN = $Upstream
        $arguments = @('-Xmx256m', '-jar', ('"' + $jar + '"'), "--spring.profiles.active=$Profiles", '--server.address=127.0.0.1', "--server.port=$port", "--management.server.port=$management") + $Extra
        $process = Start-Process -FilePath (Join-Path $env:JAVA_HOME 'bin/java.exe') -ArgumentList $arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $taskRoot ".cache/jar-$Name.out.log") -RedirectStandardError (Join-Path $taskRoot ".cache/jar-$Name.err.log")
        $processes.Add($process)
        return @{Process=$process; Management=$management; Name=$Name}
    } finally {
        $env:HIKA_FIXTURE_CALLER_TOKEN = $savedCaller
        $env:HIKA_FIXTURE_UPSTREAM_TOKEN = $savedUpstream
    }
}
function Get-Status {
    param([string]$Url)
    try { return [int](Invoke-WebRequest -UseBasicParsing -Uri $Url -TimeoutSec 5).StatusCode }
    catch {
        if ($_.Exception.Response) { return [int]$_.Exception.Response.StatusCode }
        return 0
    }
}
Push-Location $taskRoot
try {
    if (-not $env:JAVA_HOME) { throw 'JAVA_HOME is required.' }
    New-Item -ItemType Directory -Force '.cache' | Out-Null
    $caller = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
    $upstream = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
    $market = Start-App 'marketplace' 'marketplace' 'container,integration-fixture' @() '' $upstream
    $internal = Start-App 'internal' 'gateway' 'container,gateway-internal,integration-fixture' @("--hika.gateway.marketplace-uri=http://127.0.0.1:$($ports['marketplace'])") $caller $upstream
    $identity = Start-App 'identity' 'identity' 'container,bootstrap,integration-fixture' @("--hika.fixture.internal-gateway-uri=http://127.0.0.1:$($ports['internal'])") $caller
    $public = Start-App 'public' 'gateway' 'container,gateway-public,integration-fixture' @("--hika.gateway.identity-uri=http://127.0.0.1:$($ports['identity'])")
    foreach ($app in @($market, $internal, $identity, $public)) {
        $deadline = [DateTime]::UtcNow.AddSeconds(90)
        do {
            if ($app.Process.HasExited) { throw "JAR exited: $($app.Name)" }
            $ready = Get-Status "http://127.0.0.1:$($app.Management)/actuator/health/readiness"
            if ($ready -eq 200) { break }
            Start-Sleep -Milliseconds 500
        } while ([DateTime]::UtcNow -lt $deadline)
        if ($ready -ne 200) { throw "Readiness timed out: $($app.Name)" }
    }
    $base = "http://127.0.0.1:$($ports['public'])"
    $id = [guid]::NewGuid().ToString()
    $response = Invoke-WebRequest -UseBasicParsing -Uri "$base/api/v1/dev/identity/marketplace-ping" -Headers @{'X-Correlation-Id'=$id} -TimeoutSec 10
    if ($response.StatusCode -ne 200 -or $response.Headers['X-Correlation-Id'] -ne $id -or ($response.Content | ConvertFrom-Json).upstream -ne 'marketplace') { throw 'JAR multi-hop/correlation check failed' }
    Write-Output 'PASS: four executable JARs, readiness and correlation across both Gateways'
    if ((Get-Status "$base/internal/v1/dev/marketplace/ping") -notin @(401,403)) { throw 'Public listener exposed internal API' }
    Write-Output 'PASS: public listener denies internal path'
    Stop-Process -Id $internal.Process.Id
    $status = Get-Status "$base/api/v1/dev/identity/marketplace-ping"
    if ($status -ne 503) { throw "Expected 503 when internal Gateway stops, got $status" }
    Write-Output 'PASS: internal Gateway outage returns 503; no fallback to owner'
    Write-Output 'Host JVM smoke passed; this does not test Docker network isolation.'
} finally {
    foreach ($process in $processes) {
        if (-not $process.HasExited) { Stop-Process -Id $process.Id -ErrorAction SilentlyContinue }
        $process.Dispose()
    }
    Pop-Location
}
