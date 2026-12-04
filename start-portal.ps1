$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'
$jar = Join-Path $backend 'target\portal-1.0.0.jar'

function Test-PortFree([int]$Port) {
    $inUse = [System.Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() |
        Where-Object { $_.Port -eq $Port }
    if ($inUse) { return $false }
    try {
        $listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, $Port)
        $listener.Start()
        $listener.Stop()
        return $true
    } catch {
        return $false
    }
}

# 1. If this portal is already running on 8095..8120, open its URL instead of launching a duplicate.
foreach ($p in 8095..8120) {
    if (-not (Test-PortFree $p)) {
        try {
            $health = Invoke-RestMethod -Uri "http://localhost:$p/api/health" -TimeoutSec 1 -ErrorAction Stop
            if ($health -and $health.PSObject.Properties['app'] -and $health.app -eq 'attendance-portal') {
                $existingUrl = "http://localhost:$p"
                Write-Host "Student Attendance Portal is already running at $existingUrl" -ForegroundColor Green
                Start-Process $existingUrl
                exit 0
            }
        } catch { }
    }
}

# 2. Pick the first free non-colliding port starting at 8095 (avoids 8080/3000/5000).
$chosenPort = $null
foreach ($p in 8095..8199) {
    if (Test-PortFree $p) {
        $chosenPort = $p
        break
    }
}
if (-not $chosenPort) {
    throw "No free port found between 8095 and 8199."
}

# 3. Build backend JAR if missing or if backend source files changed.
$needsBuild = -not (Test-Path $jar)
if (-not $needsBuild) {
    $jarTime = (Get-Item $jar).LastWriteTimeUtc
    $newestSrc = Get-ChildItem -Path (Join-Path $backend 'src'), (Join-Path $backend 'pom.xml') -Recurse -File |
        Sort-Object LastWriteTimeUtc -Descending | Select-Object -First 1
    if ($newestSrc -and $newestSrc.LastWriteTimeUtc -gt $jarTime) {
        $needsBuild = $true
    }
}

if ($needsBuild) {
    $mvnCmd = Get-Command mvn -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
    if (-not $mvnCmd -and (Test-Path 'E:\maven\apache-maven-3.9.16\bin\mvn.cmd')) {
        $mvnCmd = 'E:\maven\apache-maven-3.9.16\bin\mvn.cmd'
    }
    if (-not $mvnCmd) {
        throw "Maven (mvn) was not found and $jar is missing/outdated."
    }
    Write-Host "Building backend..." -ForegroundColor Cyan
    Push-Location $backend
    try {
        & $mvnCmd package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw "Maven build failed with exit code $LASTEXITCODE." }
    } finally {
        Pop-Location
    }
}

$url = "http://localhost:$chosenPort"
$env:PORT = "$chosenPort"
$env:FRONTEND_PATH = "file:$($frontend.Replace('\', '/'))/"

Write-Host ""
Write-Host "==================================================" -ForegroundColor Cyan
Write-Host "  Student Attendance Portal" -ForegroundColor White
Write-Host "  URL      : $url" -ForegroundColor Green
Write-Host "  Admin    : admin / admin123"
Write-Host "  Teacher  : teacher1 / teacher123"
Write-Host "  Student  : 1ST25AI013 / student123"
Write-Host "  Keep this window open; press Ctrl+C to stop." -ForegroundColor Yellow
Write-Host "==================================================" -ForegroundColor Cyan
Write-Host ""

# 4. Wait in background until /api/health responds, then automatically open the URL in the browser.
$watcherScript = "for (`$i=0; `$i -lt 90; `$i++) { Start-Sleep -Milliseconds 500; try { `$r = Invoke-RestMethod -Uri '$url/api/health' -TimeoutSec 1 -ErrorAction Stop; if (`$r.app -eq 'attendance-portal') { Start-Process '$url'; break } } catch {} }"
$encodedWatcher = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($watcherScript))
Start-Process powershell -WindowStyle Hidden -ArgumentList '-NoProfile', '-EncodedCommand', $encodedWatcher

# 5. Run the backend server in the foreground so closing this window stops it cleanly.
Set-Location $backend
& java -jar $jar
