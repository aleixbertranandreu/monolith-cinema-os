# Aleix Cinema OS — Windows 1-Click Companion Setup (Sunshine 1080p60 + Stremio 21GB+ Server)
# Ejecutar en PowerShell (como Administrador) cuando arranques en Windows:
#   powershell -ExecutionPolicy Bypass -File .\scripts\windows_cinema_setup.ps1

Write-Host "=== Aleix Cinema OS — Setup Windows (Sunshine + Stremio Server) ===" -ForegroundColor Cyan

# 1. Instalar Sunshine (Streaming 1080p60 NVENC para Moonlight) si no existe
if (-not (Get-Command sunshine -ErrorAction SilentlyContinue)) {
    Write-Host "[1/4] Instalando Sunshine via winget..." -ForegroundColor Yellow
    winget install --id LizardByte.Sunshine -e --accept-source-agreements --accept-package-agreements
} else {
    Write-Host "[1/4] Sunshine ya instalado." -ForegroundColor Green
}

# 2. Instalar Stremio Service (Servidor 21GB+ en segundo plano con auto-limpieza de caché)
$stremioDir = "$env:LOCALAPPDATA\Programs\StremioService"
if (-not (Test-Path "$stremioDir\stremio-service.exe")) {
    Write-Host "[2/4] Descargando Stremio Service oficial (v0.1.22)..." -ForegroundColor Yellow
    $zip = "$env:TEMP\stremio-service-windows.zip"
    Invoke-WebRequest -Uri "https://github.com/Stremio/stremio-service/releases/download/v0.1.22/stremio-service-windows.zip" -OutFile $zip
    New-Item -ItemType Directory -Force -Path $stremioDir | Out-Null
    Expand-Archive -Path $zip -DestinationPath $stremioDir -Force
    Remove-Item $zip -Force
    # Auto-arranque al iniciar sesión en Windows
    $shortcutPath = "$env:APPDATA\Microsoft\Windows\Start Menu\Programs\Startup\StremioService.lnk"
    $ws = New-Object -ComObject WScript.Shell
    $sc = $ws.CreateShortcut($shortcutPath)
    $sc.TargetPath = "$stremioDir\stremio-service.exe"
    $sc.WorkingDirectory = $stremioDir
    $sc.Save()
    Start-Process "$stremioDir\stremio-service.exe"
} else {
    Write-Host "[2/4] Stremio Service ya instalado." -ForegroundColor Green
}

# 3. Abrir puertos en Firewall de Windows (solo red privada Wi-Fi de casa)
Write-Host "[3/4] Abriendo puertos LAN en Firewall de Windows (Sunshine + Stremio :11470)..." -ForegroundColor Yellow
New-NetFirewallRule -DisplayName "Aleix Cinema - Stremio Server TCP" -Direction Inbound -Protocol TCP -LocalPort 11470 -Profile Private -Action Allow -ErrorAction SilentlyContinue | Out-Null
New-NetFirewallRule -DisplayName "Aleix Cinema - Sunshine TCP" -Direction Inbound -Protocol TCP -LocalPort 47984,47989,47990,48010 -Profile Private -Action Allow -ErrorAction SilentlyContinue | Out-Null
New-NetFirewallRule -DisplayName "Aleix Cinema - Sunshine UDP" -Direction Inbound -Protocol UDP -LocalPort 47998-48010 -Profile Private -Action Allow -ErrorAction SilentlyContinue | Out-Null

# 4. Mostrar IP local de Windows para meterla en http://Android-2.local:8080
$ip = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.InterfaceAlias -notmatch "Loopback|vEthernet|WSL" -and $_.IPAddress -like "192.168.*" } | Select-Object -First 1).IPAddress
Write-Host ""
Write-Host "=== ¡LISTO! ===" -ForegroundColor Green
Write-Host "IP de tu Windows en casa: $ip" -ForegroundColor Cyan
Write-Host "1) Para juegos/escritorio: abre https://localhost:47990 -> crea usuario -> vincula PIN en Moonlight."
Write-Host "2) Para pelis 21GB+ en Stremio: abre http://Android-2.local:8080 -> pestaña Apps -> pon IP $ip -> pulsa 'Usar PC (21 GB+)'."
