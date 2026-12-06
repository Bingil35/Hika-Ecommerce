# Local containers

## Chuẩn bị

JDK 25, Docker Engine Linux đang chạy và Docker Compose. `docker version` cần có cả Client và Server.

## Build và test

Chạy từ root bằng PowerShell:

```powershell
docker version
if (-not (Test-Path infra/local/.env)) { ./infra/local/Initialize-FixtureEnv.ps1 }
./infra/local/Build-Images.ps1
docker compose --env-file infra/local/.env -f infra/local/compose.yaml up -d --wait
./infra/local/Test-Boundaries.ps1
docker compose --env-file infra/local/.env -f infra/local/compose.yaml -f infra/local/compose.fixture.yaml down
```

Kiểm JAR trên host sau khi build: `./infra/local/Test-JarSmoke.ps1`.
