param()
$ErrorActionPreference = 'Stop'
$target = Join-Path $PSScriptRoot '.env'
if (Test-Path -LiteralPath $target) { throw 'Local .env already exists; keep or edit it explicitly.' }
function New-FixtureToken {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return ([BitConverter]::ToString($bytes)).Replace('-', '').ToLowerInvariant()
}
$text = [System.IO.File]::ReadAllText((Join-Path $PSScriptRoot '.env.example'))
$text = $text.Replace('HIKA_FIXTURE_CALLER_TOKEN=', ('HIKA_FIXTURE_CALLER_TOKEN=' + (New-FixtureToken)))
$text = $text.Replace('HIKA_FIXTURE_UPSTREAM_TOKEN=', ('HIKA_FIXTURE_UPSTREAM_TOKEN=' + (New-FixtureToken)))
[System.IO.File]::WriteAllText($target, $text)
Write-Output 'Created ignored local .env with two random fixture credentials.'
