param()
$ErrorActionPreference = 'Stop'
$taskRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
function Invoke-CheckedNative {
    param([string]$Executable, [string[]]$Arguments)
    # Windows PowerShell can turn native stderr warnings into terminating errors.
    $ErrorActionPreference = 'Continue'
    & $Executable @Arguments 2>&1 | ForEach-Object { $_.ToString() }
    if ($LASTEXITCODE -ne 0) { throw "$Executable failed with exit code $LASTEXITCODE" }
}
Push-Location $taskRoot
try {
    Invoke-CheckedNative './mvnw.cmd' @('--batch-mode', '--no-transfer-progress', 'clean', 'verify')
    $revision = (& git rev-parse HEAD).Trim()
    if (& git status --porcelain) { $revision += '-dirty' }
    $tag = if ($env:HIKA_IMAGE_TAG) { $env:HIKA_IMAGE_TAG } else { 'local' }
    [xml]$parentPom = Get-Content './pom.xml'
    $jarVersion = $parentPom.project.version
    foreach ($service in @('gateway', 'identity', 'marketplace', 'commerce', 'payment', 'intelligence', 'notification')) {
        Invoke-CheckedNative 'docker' @('build', '--file', 'infra/docker/Dockerfile', '--build-arg', "SERVICE=$service", '--build-arg', "JAR_VERSION=$jarVersion", '--build-arg', "BUILD_REVISION=$revision", '--tag', "hika/${service}:$tag", '.')
    }
} finally { Pop-Location }
