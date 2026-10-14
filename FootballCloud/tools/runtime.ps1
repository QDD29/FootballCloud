param([ValidateSet('mysql','wildfly','tomcat','status')][string]$Action='status')
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
try { $config=Get-Content -Encoding UTF8 -Raw -LiteralPath (Join-Path $projectRoot '.local/runtime.json') | ConvertFrom-Json } catch { throw 'Private runtime configuration cannot be parsed.' }
if($Action -eq 'status') { netstat -ano -p tcp | Select-String ':3306\s|:8088\s|:8080\s|:9990\s' | Select-String 'LISTENING'; exit 0 }
$projectJava=Join-Path $config.java 'bin/java.exe'
if($Action -eq 'mysql') {
 if((netstat -ano -p tcp | Select-String ':3306\s' | Select-String 'LISTENING')) { throw 'Port 3306 is occupied. Inspect ownership before starting.' }
 $process=Start-Process -FilePath (Join-Path $config.mysqlHome 'bin/mysqld.exe') -ArgumentList ('--defaults-file="'+(Join-Path $config.mysqlHome 'my.ini')+'"') -WorkingDirectory $config.mysqlHome -WindowStyle Hidden -PassThru
}
if($Action -eq 'wildfly') {
 if((netstat -ano -p tcp | Select-String ':8080\s' | Select-String 'LISTENING')) { throw 'Port 8080 is occupied.' }
 $properties=@{'jboss.home.dir'=$config.wildflyHome;'jboss.server.base.dir'=$config.wildflyBase;'football.bootstrap.passwordFile'=$config.adminPasswordFile;'football.uploads'=$config.uploads;'football.staging'=$config.staging;'football.real.directory'=$config.realDirectory;'football.real.zip'=$config.realZip;'football.game.zip'=$config.gameZip;'java.net.preferIPv4Stack'='true';'jboss.bind.address'='127.0.0.1';'jboss.bind.address.management'='127.0.0.1'}
 $jvmArgs=@('-Xms256m','-Xmx1536m','-Dfile.encoding=UTF-8')
 foreach($key in $properties.Keys){$jvmArgs+=('-D'+$key+'="'+$properties[$key]+'"')}
 $jvmArgs+=@('-jar',('"'+(Join-Path $config.wildflyHome 'jboss-modules.jar')+'"'),'-mp',('"'+(Join-Path $config.wildflyHome 'modules')+'"'),'org.jboss.as.standalone','-c','standalone.xml')
 $process=Start-Process -FilePath $projectJava -ArgumentList $jvmArgs -WorkingDirectory $projectRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $config.wildflyBase 'log/console.out') -RedirectStandardError (Join-Path $config.wildflyBase 'log/console.err') -PassThru
}
if($Action -eq 'tomcat') {
 if((netstat -ano -p tcp | Select-String ':8088\s' | Select-String 'LISTENING')) { throw 'Port 8088 is occupied.' }
 $jvmArgs=@('-Xms128m','-Xmx512m','-Dfile.encoding=UTF-8',('-Dcatalina.home="'+$config.tomcatHome+'"'),('-Dcatalina.base="'+$config.tomcatBase+'"'),('-Djava.io.tmpdir="'+(Join-Path $config.tomcatBase 'temp')+'"'),('-Dfootball.client.config="'+(Join-Path $projectRoot '.local/portal.properties')+'"'),'-cp',('"'+(Join-Path $config.tomcatHome 'bin/bootstrap.jar')+';'+(Join-Path $config.tomcatHome 'bin/tomcat-juli.jar')+'"'),'org.apache.catalina.startup.Bootstrap','start')
 $process=Start-Process -FilePath $projectJava -ArgumentList $jvmArgs -WorkingDirectory $projectRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $config.tomcatBase 'logs/console.out') -RedirectStandardError (Join-Path $config.tomcatBase 'logs/console.err') -PassThru
}
Set-Content -LiteralPath (Join-Path $projectRoot ('.local/'+$Action+'.pid')) -Value $process.Id
Write-Output ($Action+' process started, PID '+$process.Id+'; health not yet verified')
