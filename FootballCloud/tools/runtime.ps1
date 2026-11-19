# 用途：管理本项目配置下的各运行组件。
param([ValidateSet('mysql','wildfly','tomcat','status')][string]$Action='status')
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'runtime_ownership.ps1')
try { $config=Get-Content -Encoding UTF8 -Raw -LiteralPath (Join-Path $projectRoot '.local/runtime.json') | ConvertFrom-Json } catch { throw 'Private runtime configuration cannot be parsed.' }
function Read-ConfiguredPort($configuration,[string]$name,[int]$fallback) {
 $port=$fallback
 if($null -ne $configuration.$name -and (![int]::TryParse([string]$configuration.$name,[ref]$port) -or $port -lt 1 -or $port -gt 65535)) { throw "$name must be an integer between 1 and 65535." }
 return $port
}
$wildflyHttpPort=Read-ConfiguredPort $config 'wildflyHttpPort' 8080
$wildflyManagementPort=Read-ConfiguredPort $config 'wildflyManagementPort' 9990
$tomcatHttpPort=Read-ConfiguredPort $config 'tomcatHttpPort' 8088
$mysqlPort=3306
if($null -ne $config.mysqlPort -and (![int]::TryParse([string]$config.mysqlPort,[ref]$mysqlPort) -or $mysqlPort -lt 1 -or $mysqlPort -gt 65535)) { throw 'mysqlPort must be an integer between 1 and 65535.' }
$mysqlDefaultsFile=if([string]::IsNullOrWhiteSpace([string]$config.mysqlDefaultsFile)) { Join-Path $config.mysqlHome 'my.ini' } else { [string]$config.mysqlDefaultsFile }
if(![IO.Path]::IsPathRooted($mysqlDefaultsFile)) { $mysqlDefaultsFile=Join-Path $projectRoot $mysqlDefaultsFile }
$mysqlDefaultsFile=[IO.Path]::GetFullPath($mysqlDefaultsFile)
$projectJava=Join-Path $config.java 'bin/java.exe'
$services=@(
 @{Name='mysql'; Ports=@($mysqlPort); Executable=(Join-Path $config.mysqlHome 'bin/mysqld.exe'); Marker=('--defaults-file="'+$mysqlDefaultsFile+'"')},
 @{Name='wildfly'; Ports=@($wildflyHttpPort,$wildflyManagementPort); Executable=$projectJava; Marker=$config.wildflyBase},
 @{Name='tomcat'; Ports=@($tomcatHttpPort); Executable=$projectJava; Marker=$config.tomcatBase}
)
function Get-PortOwners([int]$Port) {
 $rows=& "$env:SystemRoot\System32\netstat.exe" -ano -p tcp
 if($LASTEXITCODE -ne 0) { throw 'Cannot inspect listening ports.' }
 @($rows | ForEach-Object {
  if($_ -match ('^\s*TCP\s+\S+:'+$Port+'\s+\S+\s+LISTENING\s+(\d+)\s*$')) { [int]$Matches[1] }
 } | Sort-Object -Unique)
}
function Assert-ServiceOwner($Service,[int]$OwnerId) {
 Assert-FootballServiceOwner -Service $Service -OwnerId $OwnerId
}
if($Action -eq 'status') {
 foreach($service in $services) {
  if($service.Name -eq 'mysql' -and $config.mysqlExternallyManaged -eq $true) {
   $python=if($config.python){$config.python}else{'python'}
   & $python (Join-Path $PSScriptRoot 'database.py') query --query 'SELECT DATABASE() AS project_schema, @@port AS mysql_port;'
   if($LASTEXITCODE -ne 0){throw 'External MySQL connection or project schema could not be authenticated.'}
   Write-Output 'mysql externally managed (authenticated; no process control)'
   continue
  }
  foreach($port in $service.Ports) {
   $owners=@(Get-PortOwners $port)
   if($owners.Count -eq 0) { Write-Output ($service.Name+' port '+$port+' is not listening') }
   foreach($ownerId in $owners) {
    Assert-ServiceOwner $service $ownerId
    Write-Output ($service.Name+' port '+$port+' LISTENING PID '+$ownerId+' (verified)')
   }
  }
 }
 exit 0
}
$selectedService=$services | Where-Object { $_.Name -eq $Action }
foreach($port in $selectedService.Ports) {
 $owners=@(Get-PortOwners $port)
 foreach($ownerId in $owners) { Assert-ServiceOwner $selectedService $ownerId }
 if($owners.Count -gt 0) { throw "Port $port is occupied by the configured $Action process. Reuse tools/start_all.ps1." }
}
if($Action -eq 'mysql') {
 if($config.mysqlExternallyManaged -eq $true){throw 'MySQL is externally managed. Use its existing service manager; this project will not start another instance.'}
 if(!(Test-Path -LiteralPath $mysqlDefaultsFile -PathType Leaf)) { throw 'MySQL defaults file does not exist. Check private runtime configuration.' }
 $process=Start-Process -FilePath $selectedService.Executable -ArgumentList $selectedService.Marker -WorkingDirectory $config.mysqlHome -WindowStyle Hidden -PassThru
}
if($Action -eq 'wildfly') {
 $properties=@{'jboss.http.port'=$wildflyHttpPort;'jboss.management.http.port'=$wildflyManagementPort;'jboss.socket.binding.port-offset'='0';'jboss.home.dir'=$config.wildflyHome;'jboss.server.base.dir'=$config.wildflyBase;'football.bootstrap.passwordFile'=$config.adminPasswordFile;'football.uploads'=$config.uploads;'football.staging'=$config.staging;'football.real.directory'=$config.realDirectory;'football.real.zip'=$config.realZip;'football.game.zip'=$config.gameZip;'java.net.preferIPv4Stack'='true';'jboss.bind.address'='127.0.0.1';'jboss.bind.address.management'='127.0.0.1'}
 $jvmArgs=@('-Xms256m','-Xmx1536m','-Dfile.encoding=UTF-8')
 foreach($key in $properties.Keys){$jvmArgs+=('-D'+$key+'="'+$properties[$key]+'"')}
 $jvmArgs+=@('-jar',('"'+(Join-Path $config.wildflyHome 'jboss-modules.jar')+'"'),'-mp',('"'+(Join-Path $config.wildflyHome 'modules')+'"'),'org.jboss.as.standalone','-c','standalone.xml')
 $process=Start-Process -FilePath $projectJava -ArgumentList $jvmArgs -WorkingDirectory $projectRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $config.wildflyBase 'log/console.out') -RedirectStandardError (Join-Path $config.wildflyBase 'log/console.err') -PassThru
}
if($Action -eq 'tomcat') {
 $jvmArgs=@('-Xms128m','-Xmx512m','-Dfile.encoding=UTF-8',('-Dcatalina.home="'+$config.tomcatHome+'"'),('-Dcatalina.base="'+$config.tomcatBase+'"'),('-Djava.io.tmpdir="'+(Join-Path $config.tomcatBase 'temp')+'"'),('-Dfootball.client.config="'+(Join-Path $projectRoot '.local/portal.properties')+'"'),'-cp',('"'+(Join-Path $config.tomcatHome 'bin/bootstrap.jar')+';'+(Join-Path $config.tomcatHome 'bin/tomcat-juli.jar')+'"'),'org.apache.catalina.startup.Bootstrap','start')
 $process=Start-Process -FilePath $projectJava -ArgumentList $jvmArgs -WorkingDirectory $projectRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $config.tomcatBase 'logs/console.out') -RedirectStandardError (Join-Path $config.tomcatBase 'logs/console.err') -PassThru
}
Set-Content -LiteralPath (Join-Path $projectRoot ('.local/'+$Action+'.pid')) -Value $process.Id
Write-Output ($Action+' process started, PID '+$process.Id+'; health not yet verified')
