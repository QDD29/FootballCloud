# 用途：按私有运行配置备份并部署打包产物。
param([switch]$SkipBuild)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
try { $config=Get-Content -Encoding UTF8 -Raw -LiteralPath (Join-Path $projectRoot '.local/runtime.json') | ConvertFrom-Json } catch { throw 'Private runtime configuration cannot be parsed; no changes applied.' }
if(-not $SkipBuild){ & (Join-Path $PSScriptRoot 'build_peer.ps1') -Goal package; if($LASTEXITCODE -ne 0){throw 'Build failed; running services unchanged.'} }
$backup=Join-Path $projectRoot ('.runtime/backups/'+(Get-Date -Format yyyyMMdd-HHmmss))
New-Item -ItemType Directory -Path $backup -Force | Out-Null
foreach($service in @('tomcat','wildfly')) {
 $pidFile=Join-Path $projectRoot ('.local/'+$service+'.pid')
 if(Test-Path -LiteralPath $pidFile){
  $servicePid=[int](Get-Content -LiteralPath $pidFile)
  $process=Get-CimInstance Win32_Process -Filter "ProcessId=$servicePid"
  $base=if($service -eq 'tomcat'){$config.tomcatBase}else{$config.wildflyBase}
  if($null -ne $process){
   if(-not $process.CommandLine.Contains($base) -or $process.Name -ne 'java.exe'){throw 'PID ownership does not match project runtime; stop refused.'}
   Stop-Process -Id $servicePid
   Wait-Process -Id $servicePid -ErrorAction SilentlyContinue
   Write-Output ($service+' project process stopped')
  }
 }
}
& python (Join-Path $PSScriptRoot 'write_wildfly_config.py')
if($LASTEXITCODE -ne 0){throw 'Runtime config failed'}
$war=Join-Path $config.tomcatBase 'webapps/football-portal.war'
$ear=Join-Path $config.wildflyBase 'deployments/football-paas.ear'
if(Test-Path -LiteralPath $war){Copy-Item -LiteralPath $war -Destination (Join-Path $backup 'football-portal.war')}
if(Test-Path -LiteralPath $ear){Copy-Item -LiteralPath $ear -Destination (Join-Path $backup 'football-paas.ear')}
$exploded=Join-Path $config.tomcatBase 'webapps/football-portal'
if(Test-Path -LiteralPath $exploded){
 $resolved=(Resolve-Path -LiteralPath $exploded).Path
 $intended=[IO.Path]::GetFullPath((Join-Path $projectRoot '.runtime/tomcat/webapps/football-portal'))
 if($resolved -ne $intended){throw 'Exploded application is outside the expected project path'}
 Move-Item -LiteralPath $resolved -Destination (Join-Path $backup 'portal-expanded')
}
Copy-Item -LiteralPath (Join-Path $projectRoot 'football-portal/target/football-portal.war') -Destination $war -Force
Copy-Item -LiteralPath (Join-Path $projectRoot 'football-paas/target/football-paas.ear') -Destination $ear -Force
Set-Content -LiteralPath ($ear+'.dodeploy') -Value ''
& (Join-Path $PSScriptRoot 'runtime.ps1') -Action wildfly
& (Join-Path $PSScriptRoot 'runtime.ps1') -Action tomcat
Write-Output 'Archives deployed and project processes started. Verify HTTP health separately.'
