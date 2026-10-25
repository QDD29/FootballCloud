param([ValidateSet('start','status','stop')][string]$Action='status')
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
try {
 $dev=Get-Content -Encoding UTF8 -Raw -LiteralPath (Join-Path $projectRoot '.local/runtime.json') | ConvertFrom-Json
 $test=Get-Content -Encoding UTF8 -Raw -LiteralPath (Join-Path $projectRoot '.local/test-runtime.json') | ConvertFrom-Json
} catch { throw 'Private test runtime configuration cannot be parsed; no changes applied.' }
function Read-ConfiguredPort($configuration,[string]$name,[int]$fallback) {
 $port=$fallback
 if($null -ne $configuration.$name -and (![int]::TryParse([string]$configuration.$name,[ref]$port) -or $port -lt 1 -or $port -gt 65535)) { throw "$name must be an integer between 1 and 65535." }
 return $port
}
$wildflyHttpPort=Read-ConfiguredPort $test 'wildflyHttpPort' 8090
$wildflyManagementPort=Read-ConfiguredPort $test 'wildflyManagementPort' 10090
$tomcatHttpPort=Read-ConfiguredPort $test 'tomcatHttpPort' 8098
$socketOffset=10
if($wildflyHttpPort -le $socketOffset -or $wildflyManagementPort -le $socketOffset){throw 'Test WildFly ports must exceed its reserved socket offset of 10.'}
$java=Join-Path $dev.java 'bin/java.exe'
$healthUrl='http://127.0.0.1:'+$tomcatHttpPort+'/football-portal/api/v1/health'

function IsListening([int]$port) {
 $client=New-Object System.Net.Sockets.TcpClient
 try { $result=$client.BeginConnect('127.0.0.1',$port,$null,$null); if(-not $result.AsyncWaitHandle.WaitOne(400)){return $false}; $client.EndConnect($result); return $true }
 catch { return $false }
 finally { $client.Close() }
}
function TestPid([string]$name,[string]$base) {
 $file=Join-Path $projectRoot ('.local/'+$name+'-test.pid')
 if(-not (Test-Path -LiteralPath $file)){return $null}
 $servicePid=[int](Get-Content -LiteralPath $file)
 $process=Get-CimInstance Win32_Process -Filter "ProcessId=$servicePid"
 if($null -eq $process){return $null}
 if($process.Name -ne 'java.exe' -or -not $process.CommandLine.Contains($base)){throw "Test PID ownership mismatch for $name; no process touched"}
 return $process
}
function WaitPort([int]$port,[int]$seconds,[int]$servicePid) {
 for($attempt=0;$attempt -lt $seconds;$attempt++){
  if(IsListening $port){return}
  if($null -eq (Get-Process -Id $servicePid -ErrorAction SilentlyContinue)){throw "Test process $servicePid exited before port $port opened"}
  Start-Sleep -Seconds 1
 }
 throw "Test port $port did not open within $seconds seconds"
}
if($Action -eq 'status') {
 $wf=TestPid 'wildfly' $test.wildflyBase
 $tc=TestPid 'tomcat' $test.tomcatBase
 $health='unavailable'
 try { $response=Invoke-RestMethod -Uri $healthUrl -TimeoutSec 5; if($response.data.status -eq 'UP'){$health='UP'} } catch {}
 Write-Output ('WildFly-test PID='+$(if($wf){$wf.ProcessId}else{'stopped'})+' HTTP'+$wildflyHttpPort+'='+(IsListening $wildflyHttpPort)+' management'+$wildflyManagementPort+'='+(IsListening $wildflyManagementPort))
 Write-Output ('Tomcat-test PID='+$(if($tc){$tc.ProcessId}else{'stopped'})+' HTTP'+$tomcatHttpPort+'='+(IsListening $tomcatHttpPort)+' API='+$health)
 exit 0
}
if($Action -eq 'stop') {
 foreach($item in @(@('tomcat',$test.tomcatBase),@('wildfly',$test.wildflyBase))){
  $process=TestPid $item[0] $item[1]
  if($process){Stop-Process -Id $process.ProcessId; Wait-Process -Id $process.ProcessId -ErrorAction SilentlyContinue; Write-Output ($item[0]+'-test stopped')}
 }
 exit 0
}
if($null -eq $test.clone -or [int]$test.clone.testTables -eq 0 -or [int]$test.clone.testTables -ne [int]$test.clone.sourceTables){throw 'Verified acceptance clone metadata is missing or incomplete; test servers not started'}
foreach($port in @($wildflyHttpPort,$wildflyManagementPort,$tomcatHttpPort)){if(IsListening $port){throw "Port $port is already occupied; no service started"}}
if((TestPid 'wildfly' $test.wildflyBase) -or (TestPid 'tomcat' $test.tomcatBase)){throw 'Test PID already running; no service started'}
& python (Join-Path $PSScriptRoot 'write_wildfly_config.py') --test
if($LASTEXITCODE -ne 0){throw 'Test datasource recovery configuration failed; servers not started'}
foreach($folder in @((Join-Path $test.wildflyBase 'log'),(Join-Path $test.tomcatBase 'logs'),(Join-Path $test.tomcatBase 'temp'))){New-Item -ItemType Directory -Path $folder -Force | Out-Null}
$properties=@{
 'jboss.home.dir'=$dev.wildflyHome;
 'jboss.server.base.dir'=$test.wildflyBase;
 # Retain isolated transaction/remoting ports; HTTP properties are pre-offset values.
 'jboss.socket.binding.port-offset'=$socketOffset;
 'jboss.http.port'=($wildflyHttpPort-$socketOffset);
 'jboss.management.http.port'=($wildflyManagementPort-$socketOffset);
 'football.bootstrap.passwordFile'=$dev.adminPasswordFile;
 'football.uploads'=$test.uploads;
 'football.staging'=$test.staging;
 'football.real.directory'=$dev.realDirectory;
 'football.real.zip'=$dev.realZip;
 'football.game.zip'=$dev.gameZip;
 'java.net.preferIPv4Stack'='true';
 'jboss.bind.address'='127.0.0.1';
 'jboss.bind.address.management'='127.0.0.1'
}
$wfArgs=@('-Xms256m','-Xmx1536m','-Dfile.encoding=UTF-8')
foreach($key in $properties.Keys){$wfArgs+=('-D'+$key+'="'+$properties[$key]+'"')}
$wfArgs+=@('-jar',('"'+(Join-Path $dev.wildflyHome 'jboss-modules.jar')+'"'),'-mp',('"'+(Join-Path $dev.wildflyHome 'modules')+'"'),'org.jboss.as.standalone','-c','standalone.xml')
$wfProcess=Start-Process -FilePath $java -ArgumentList $wfArgs -WorkingDirectory $projectRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $test.wildflyBase 'log/console.out') -RedirectStandardError (Join-Path $test.wildflyBase 'log/console.err') -PassThru
Set-Content -LiteralPath (Join-Path $projectRoot '.local/wildfly-test.pid') -Value $wfProcess.Id
Write-Output ('WildFly-test started PID '+$wfProcess.Id)
WaitPort $wildflyHttpPort 90 $wfProcess.Id
WaitPort $wildflyManagementPort 90 $wfProcess.Id
$tcArgs=@('-Xms128m','-Xmx512m','-Dfile.encoding=UTF-8',('-Dcatalina.home="'+$dev.tomcatHome+'"'),('-Dcatalina.base="'+$test.tomcatBase+'"'),('-Djava.io.tmpdir="'+(Join-Path $test.tomcatBase 'temp')+'"'),('-Dfootball.client.config="'+$test.portalProperties+'"'),'-cp',('"'+(Join-Path $dev.tomcatHome 'bin/bootstrap.jar')+';'+(Join-Path $dev.tomcatHome 'bin/tomcat-juli.jar')+'"'),'org.apache.catalina.startup.Bootstrap','start')
$tcProcess=Start-Process -FilePath $java -ArgumentList $tcArgs -WorkingDirectory $projectRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $test.tomcatBase 'logs/console.out') -RedirectStandardError (Join-Path $test.tomcatBase 'logs/console.err') -PassThru
Set-Content -LiteralPath (Join-Path $projectRoot '.local/tomcat-test.pid') -Value $tcProcess.Id
Write-Output ('Tomcat-test started PID '+$tcProcess.Id)
WaitPort $tomcatHttpPort 60 $tcProcess.Id
for($attempt=0;$attempt -lt 90;$attempt++){
 try { $response=Invoke-RestMethod -Uri $healthUrl -TimeoutSec 5; if($response.data.status -eq 'UP'){Write-Output ('Test API healthy: '+$healthUrl); exit 0} } catch {}
 if($null -eq (Get-Process -Id $tcProcess.Id -ErrorAction SilentlyContinue)){throw 'Tomcat-test exited before API health passed'}
 Start-Sleep -Seconds 1
}
throw 'Test API did not become healthy within 90 seconds; inspect test-only logs'
