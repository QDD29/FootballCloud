param([ValidateRange(30,600)][int]$TimeoutSeconds = 180)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$lock = New-Object System.Threading.Mutex($false, 'Local\FootballCloudDevelopmentStartup')
$lockHeld = $false
$result = 1

function Get-PortOwners([int]$Port) {
    $rows = & "$env:SystemRoot\System32\netstat.exe" -ano -p tcp
    if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect listening ports.' }
    @($rows | ForEach-Object {
        if ($_ -match ('^\s*TCP\s+\S+:' + $Port + '\s+\S+\s+LISTENING\s+(\d+)\s*$')) {
            [int]$Matches[1]
        }
    } | Sort-Object -Unique)
}

function Assert-ServiceOwner($Service, [int]$OwnerId) {
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$OwnerId"
    if (!$process -or !$process.ExecutablePath -or !$process.CommandLine) {
        throw "Cannot verify ownership of PID $OwnerId. No process was stopped."
    }
    $expectedExe = [IO.Path]::GetFullPath($Service.Executable)
    $actualExe = [IO.Path]::GetFullPath($process.ExecutablePath)
    if ($actualExe -ine $expectedExe -or
        $process.CommandLine.IndexOf($Service.Marker, [StringComparison]::OrdinalIgnoreCase) -lt 0) {
        throw "Port conflict for $($Service.Name), PID $OwnerId. No process was stopped."
    }
}

function Test-ServicePorts($Service) {
    $allReady = $true
    foreach ($port in $Service.Ports) {
        $owners = @(Get-PortOwners $port)
        if ($owners.Count -eq 0) { $allReady = $false }
        foreach ($owner in $owners) { Assert-ServiceOwner $Service $owner }
    }
    return $allReady
}

try {
    try { $lockHeld = $lock.WaitOne(0) }
    catch [System.Threading.AbandonedMutexException] { $lockHeld = $true }
    if (!$lockHeld) { throw 'Another startup window is active. Please wait for it to finish.' }
    try {
        $config = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot '.local/runtime.json') | ConvertFrom-Json
    } catch { throw 'Cannot read private runtime configuration: .local/runtime.json' }
    $java = Join-Path $config.java 'bin/java.exe'
    $services = @(
        @{Name='MySQL'; Action='mysql'; Ports=@(3306); Executable=(Join-Path $config.mysqlHome 'bin/mysqld.exe'); Marker=(Join-Path $config.mysqlHome 'my.ini')},
        @{Name='WildFly'; Action='wildfly'; Ports=@(8080,9990); Executable=$java; Marker=$config.wildflyBase},
        @{Name='Tomcat'; Action='tomcat'; Ports=@(8088); Executable=$java; Marker=$config.tomcatBase}
    )
    foreach ($service in $services) {
        if (!(Test-Path -LiteralPath $service.Executable -PathType Leaf)) {
            throw "Missing executable for $($service.Name). Check the existing runtime installation."
        }
    }
    # Inspect every port before starting anything; unrelated services are never stopped.
    foreach ($service in $services) { $null = Test-ServicePorts $service }
    Write-Host 'Football Cloud - starting local services' -ForegroundColor Cyan
    foreach ($service in $services) {
        if (Test-ServicePorts $service) {
            Write-Host "[OK] $($service.Name) is already running."
            continue
        }
        $existing = @(Get-CimInstance Win32_Process | Where-Object {
            $_.ExecutablePath -ieq $service.Executable -and $_.CommandLine -and
            $_.CommandLine.IndexOf($service.Marker, [StringComparison]::OrdinalIgnoreCase) -ge 0
        })
        if ($existing.Count -eq 0) {
            Write-Host "[START] $($service.Name) ..."
            try { & (Join-Path $PSScriptRoot 'runtime.ps1') -Action $service.Action }
            catch { throw "Unable to start $($service.Name). Check its local runtime logs." }
        } else {
            Write-Host "[WAIT] $($service.Name) process exists; waiting for its ports ..."
        }
        $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
        while (!(Test-ServicePorts $service)) {
            if ((Get-Date) -ge $deadline) { throw "$($service.Name) did not open its ports within $TimeoutSeconds seconds. Check its runtime logs." }
            Start-Sleep -Seconds 2
        }
        Write-Host "[OK] $($service.Name) ports are ready."
    }
    Write-Host '[CHECK] Waiting for Tomcat -> WildFly -> MySQL health ...'
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $healthy = $false
    do {
        try {
            $health = Invoke-RestMethod -Uri 'http://127.0.0.1:8088/football-portal/api/v1/health' -TimeoutSec 8
            $healthy = $health.data.status -eq 'UP'
        } catch { $healthy = $false }
        if (!$healthy) { Start-Sleep -Seconds 2 }
    } while (!$healthy -and (Get-Date) -lt $deadline)
    if (!$healthy) { throw 'Services started, but application health is not UP. Check FootballCloud/.runtime logs; no services were stopped.' }
    Write-Host '[SUCCESS] Football Cloud is ready.' -ForegroundColor Green
    Write-Host 'http://127.0.0.1:8088/football-portal/#home'
    Write-Host 'You may close this window. The services will keep running.'
    $result = 0
} catch {
    Write-Host ('[FAILED] ' + $_.Exception.Message) -ForegroundColor Red
} finally {
    if ($lockHeld) { $lock.ReleaseMutex() }
    $lock.Dispose()
}
exit $result
