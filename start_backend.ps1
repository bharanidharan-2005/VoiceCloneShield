# Start VoiceClone Shield Django Backend (PowerShell)
param(
    [switch]$Migrate
)

$ErrorActionPreference = "Stop"

$BackendDir = Join-Path $PSScriptRoot "backend"
Push-Location $BackendDir
try {
    $env:PYTHONPATH = ".;.."
    if (-not $env:WHISPER_LOCAL_FILES_ONLY) {
        $env:WHISPER_LOCAL_FILES_ONLY = "true"
    }

    if ($Migrate -or -not (Test-Path "voiceclone_shield.db")) {
        Write-Host "Running Django migrations..." -ForegroundColor Cyan
        & .\.venv\Scripts\python.exe manage.py migrate --noinput
        if ($LASTEXITCODE -ne 0) {
            throw "Django migrations failed with exit code $LASTEXITCODE"
        }
    }

    Write-Host "Starting VoiceClone Shield Django backend on http://127.0.0.1:8000 (loading PyTorch/AASIST, ~20-40s on first start)..." -ForegroundColor Green
    & .\.venv\Scripts\python.exe manage.py runserver 127.0.0.1:8000 --noreload
}
finally {
    Pop-Location
}
