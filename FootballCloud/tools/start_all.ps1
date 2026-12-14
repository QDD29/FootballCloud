# 用途：启动项目的 MySQL、WildFly 与 Tomcat 并检查就绪。
param([ValidateRange(30,600)][int]$TimeoutSeconds = 180,[switch]$OpenBrowser)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'runtime_ownership.ps1')
$lock = New-Object System.Threading.Mutex($false, 'Local\FootballCloudDevelopmentStartup')
$lockHeld = $false
$result = 1

function Read-ConfiguredPort($configuration,[string]$name,[int]$fallback) {
 $port=$fallback
 if($null -ne $configuration.$name -and (![int]::TryParse([string]$configuration.$name,[ref]$port) -or $port -lt 1 -or $port -gt 65535)) { throw "$name must be an integer between 1 and 65535." }
 return $port
}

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
    Assert-FootballServiceOwner -Service $Service -OwnerId $OwnerId
}

function Test-ServicePorts($Service) {
    $allReady = $true
    foreach ($port in $Service.Ports) {
        $owners = @(Get-PortOwners $port)
        if ($owners.Count -eq 0) { $allReady = $false }
        foreach ($owner in $owners) {
            if (!($Service.Name -eq 'MySQL' -and $config.mysqlExternallyManaged -eq $true)) { Assert-ServiceOwner $Service $owner }
        }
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
    $wildflyHttpPort = Read-ConfiguredPort $config 'wildflyHttpPort' 8080
    $wildflyManagementPort = Read-ConfiguredPort $config 'wildflyManagementPort' 9990
    $tomcatHttpPort = Read-ConfiguredPort $config 'tomcatHttpPort' 8088
    $portalBase = 'http://127.0.0.1:' + $tomcatHttpPort + '/football-portal/'
    $java = Join-Path $config.java 'bin/java.exe'
    $mysqlPort = 3306
    if ($null -ne $config.mysqlPort -and (![int]::TryParse([string]$config.mysqlPort, [ref]$mysqlPort) -or $mysqlPort -lt 1 -or $mysqlPort -gt 65535)) {
        throw 'mysqlPort must be an integer between 1 and 65535.'
    }
    $mysqlDefaultsFile = if ([string]::IsNullOrWhiteSpace([string]$config.mysqlDefaultsFile)) { Join-Path $config.mysqlHome 'my.ini' } else { [string]$config.mysqlDefaultsFile }
    if (![IO.Path]::IsPathRooted($mysqlDefaultsFile)) { $mysqlDefaultsFile = Join-Path $projectRoot $mysqlDefaultsFile }
    $mysqlDefaultsFile = [IO.Path]::GetFullPath($mysqlDefaultsFile)
    $services = @(
        @{Name='MySQL'; Action='mysql'; Ports=@($mysqlPort); Executable=(Join-Path $config.mysqlHome 'bin/mysqld.exe'); Marker=('--defaults-file="'+$mysqlDefaultsFile+'"')},
        @{Name='WildFly'; Action='wildfly'; Ports=@($wildflyHttpPort,$wildflyManagementPort); Executable=$java; Marker=$config.wildflyBase},
        @{Name='Tomcat'; Action='tomcat'; Ports=@($tomcatHttpPort); Executable=$java; Marker=$config.tomcatBase}
    )
    foreach ($service in $services) {
        if (!(Test-Path -LiteralPath $service.Executable -PathType Leaf)) {
            throw "Missing executable for $($service.Name). Check the existing runtime installation."
        }
    }
    if (!(Test-Path -LiteralPath $mysqlDefaultsFile -PathType Leaf)) {
        throw 'MySQL defaults file does not exist. Check private runtime configuration.'
    }
    # Inspect every port before starting anything; unrelated services are never stopped.
    foreach ($service in $services) { $null = Test-ServicePorts $service }
    if ($config.mysqlExternallyManaged -eq $true) {
        if (!(Test-ServicePorts $services[0])) { throw 'The externally managed MySQL service is not listening. Start it using its existing service manager.' }
        $python = if ($config.python) { $config.python } else { 'python' }
        & $python (Join-Path $PSScriptRoot 'database.py') query --query 'SELECT DATABASE() AS project_schema, @@port AS mysql_port;'
        if ($LASTEXITCODE -ne 0) { throw 'The externally managed MySQL connection or project schema could not be authenticated.' }
    }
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
            $health = Invoke-RestMethod -Uri ($portalBase + 'api/v1/health') -TimeoutSec 8
            $healthy = $health.data.status -eq 'UP'
        } catch { $healthy = $false }
        if (!$healthy) { Start-Sleep -Seconds 2 }
    } while (!$healthy -and (Get-Date) -lt $deadline)
    if (!$healthy) { throw 'Services started, but application health is not UP. Check FootballCloud/.runtime logs; no services were stopped.' }
    Write-Host '[SUCCESS] Football Cloud is ready.' -ForegroundColor Green
    Write-Host ($portalBase + '#home')
    if ($OpenBrowser) {
        try { Start-Process ($portalBase + '#home') -ErrorAction Stop; Write-Host '[OK] Opened the portal in the default browser.' }
        catch { Write-Warning 'Services are ready, but the browser could not be opened. Use the URL above.' }
    }
    Write-Host 'You may close this window. The services will keep running.'
    $result = 0
} catch {
    Write-Host ('[FAILED] ' + $_.Exception.Message) -ForegroundColor Red
} finally {
    if ($lockHeld) { $lock.ReleaseMutex() }
    $lock.Dispose()
}
exit $result
