param([ValidateSet('start','status','stop')][string]$Action='status')
$ErrorActionPreference='Stop'
$project=Split-Path -Parent $PSScriptRoot
$meta=Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $project '.local/training-test-runtime.json') | ConvertFrom-Json
$dev=Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $project '.local/runtime.json') | ConvertFrom-Json
$root=(Resolve-Path (Join-Path $project '.runtime/training-test')).Path
if($meta.state -ne 'server-staged' -or [IO.Path]::GetFullPath($meta.testRoot) -ine $root -or
   [IO.Path]::GetFullPath($meta.wildflyBase) -ine (Join-Path $root 'wildfly') -or
   [IO.Path]::GetFullPath($meta.tomcatBase) -ine (Join-Path $root 'tomcat') -or
   $meta.schema -eq $dev.database -or [int]$meta.tomcatHttpPort -eq [int]$dev.tomcatHttpPort){throw 'Isolated training runtime identity check failed.'}
$java=Join-Path $dev.java 'bin/java.exe'
function Listening([int]$port){
 $socket=New-Object Net.Sockets.TcpClient
 try{$result=$socket.BeginConnect('127.0.0.1',$port,$null,$null);if(-not $result.AsyncWaitHandle.WaitOne(300)){return $false};$socket.EndConnect($result);return $true}
 catch{return $false}finally{$socket.Close()}
}
function Owned([string]$name,[string]$base){
 $pidFile=Join-Path $root ($name+'.pid');if(-not (Test-Path -LiteralPath $pidFile)){return $null}
 $processId=[int](Get-Content -LiteralPath $pidFile)
 $process=Get-CimInstance Win32_Process -Filter "ProcessId=$processId"
 if($null -eq $process){return $null}
 if($process.Name -ne 'java.exe' -or $process.CommandLine.IndexOf($base,[StringComparison]::OrdinalIgnoreCase) -lt 0){throw 'Test PID ownership mismatch.'}
 return $process
}
function WaitPort([int]$port,[int]$processId){
 for($i=0;$i -lt 90;$i++){if(Listening $port){return};if($null -eq (Get-Process -Id $processId -ErrorAction SilentlyContinue)){throw "Test process exited before port $port opened"};Start-Sleep -Seconds 1}
 throw "Test port $port did not open"
}
$health='http://127.0.0.1:'+$meta.tomcatHttpPort+'/football-portal/api/v1/health'
if($Action -eq 'status'){
 $ready=$false;try{$ready=(Invoke-RestMethod -Uri $health -TimeoutSec 5).data.status -eq 'UP'}catch{}
 Write-Output ('Training test WildFly: '+(Listening ([int]$meta.wildflyHttpPort))+'; Tomcat: '+(Listening ([int]$meta.tomcatHttpPort))+'; API: '+$ready)
 exit 0
}
if($Action -eq 'stop'){
 foreach($item in @(@('tomcat',$meta.tomcatBase),@('wildfly',$meta.wildflyBase))){$process=Owned $item[0] $item[1];if($process){Stop-Process -Id $process.ProcessId;Wait-Process -Id $process.ProcessId -ErrorAction SilentlyContinue}}
 exit 0
}
if((Owned 'wildfly' $meta.wildflyBase) -or (Owned 'tomcat' $meta.tomcatBase)){throw 'Isolated server is already running.'}
foreach($port in @([int]$meta.wildflyHttpPort,[int]$meta.wildflyManagementPort,[int]$meta.tomcatHttpPort,20003,18019,18453,14722,14723)){if(Listening $port){throw "Reserved test port $port is occupied."}}
if(-not (Test-Path (Join-Path $meta.wildflyBase 'deployments/football-paas.ear')) -or -not (Test-Path (Join-Path $meta.tomcatBase 'webapps/football-portal.war'))){throw 'Built archives are not staged.'}
$offset=10
$properties=@{
 'jboss.home.dir'=$dev.wildflyHome; 'jboss.server.base.dir'=$meta.wildflyBase;
 'jboss.socket.binding.port-offset'=$offset; 'jboss.http.port'=([int]$meta.wildflyHttpPort-$offset);
 'jboss.management.http.port'=([int]$meta.wildflyManagementPort-$offset);
 'football.bootstrap.passwordFile'=$meta.adminPasswordFile; 'football.uploads'=$meta.uploads;
 'football.staging'=$meta.staging; 'football.real.directory'=$dev.realDirectory;
 'football.real.zip'=$dev.realZip; 'football.game.zip'=$dev.gameZip;
 'jboss.bind.address'='127.0.0.1'; 'jboss.bind.address.management'='127.0.0.1';
 'java.net.preferIPv4Stack'='true'
}
$args=@('-Xms256m','-Xmx1536m','-Dfile.encoding=UTF-8')
foreach($name in $properties.Keys){$args+=('-D'+$name+'="'+$properties[$name]+'"')}
$args+=@('-jar',('"'+(Join-Path $dev.wildflyHome 'jboss-modules.jar')+'"'),'-mp',('"'+(Join-Path $dev.wildflyHome 'modules')+'"'),'org.jboss.as.standalone','-c','standalone.xml')
$wf=Start-Process -FilePath $java -ArgumentList $args -WorkingDirectory $project -WindowStyle Hidden -RedirectStandardOutput (Join-Path $meta.wildflyBase 'log/console.out') -RedirectStandardError (Join-Path $meta.wildflyBase 'log/console.err') -PassThru
Set-Content -LiteralPath (Join-Path $root 'wildfly.pid') -Value $wf.Id
WaitPort ([int]$meta.wildflyHttpPort) $wf.Id
WaitPort ([int]$meta.wildflyManagementPort) $wf.Id
$args=@('-Xms128m','-Xmx512m','-Dfile.encoding=UTF-8',('-Dcatalina.home="'+$dev.tomcatHome+'"'),('-Dcatalina.base="'+$meta.tomcatBase+'"'),('-Djava.io.tmpdir="'+(Join-Path $meta.tomcatBase 'temp')+'"'),('-Dfootball.client.config="'+$meta.portalProperties+'"'),'-cp',('"'+(Join-Path $dev.tomcatHome 'bin/bootstrap.jar')+';'+(Join-Path $dev.tomcatHome 'bin/tomcat-juli.jar')+'"'),'org.apache.catalina.startup.Bootstrap','start')
$tc=Start-Process -FilePath $java -ArgumentList $args -WorkingDirectory $project -WindowStyle Hidden -RedirectStandardOutput (Join-Path $meta.tomcatBase 'logs/console.out') -RedirectStandardError (Join-Path $meta.tomcatBase 'logs/console.err') -PassThru
Set-Content -LiteralPath (Join-Path $root 'tomcat.pid') -Value $tc.Id
WaitPort ([int]$meta.tomcatHttpPort) $tc.Id
for($i=0;$i -lt 90;$i++){try{if((Invoke-RestMethod -Uri $health -TimeoutSec 5).data.status -eq 'UP'){Write-Output ('Training test API UP: '+$health);exit 0}}catch{};Start-Sleep -Seconds 1}
throw 'Training test API did not become UP; inspect E: test logs.'
