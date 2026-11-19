# 用途：替换 Tomcat 门户 WAR 并保留备份。
param([switch]$SkipBuild)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
try { $config=Get-Content -Encoding UTF8 -Raw -LiteralPath (Join-Path $projectRoot '.local/runtime.json') | ConvertFrom-Json } catch { throw 'Private runtime configuration cannot be parsed; no changes applied.' }
if(-not $SkipBuild) {
 & (Join-Path $PSScriptRoot 'build_peer.ps1') -Goal package -PortalOnly
 if($LASTEXITCODE -ne 0){throw 'Build failed; running services unchanged.'}
}
$builtWar=Join-Path $projectRoot 'football-portal/target/football-portal.war'
if(-not (Test-Path -LiteralPath $builtWar)){throw 'Portal archive not found.'}
$webapps=[IO.Path]::GetFullPath((Join-Path $config.tomcatBase 'webapps'))
$expected=[IO.Path]::GetFullPath((Join-Path $projectRoot '.runtime/tomcat/webapps'))
if($webapps -ne $expected){throw 'Portal target is outside the expected project runtime.'}
$war=Join-Path $webapps 'football-portal.war'
$exploded=Join-Path $webapps 'football-portal'
if(Test-Path -LiteralPath $exploded) {
 if((Resolve-Path -LiteralPath $exploded).Path -ne (Join-Path $expected 'football-portal')) {throw 'Expanded application path mismatch.'}
}
$backup=Join-Path $projectRoot ('.runtime/backups/'+(Get-Date -Format yyyyMMdd-HHmmss)+'-portal')
New-Item -ItemType Directory -Path $backup -Force | Out-Null
if(Test-Path -LiteralPath $war){Copy-Item -LiteralPath $war -Destination (Join-Path $backup 'football-portal.war')}
& (Join-Path $PSScriptRoot 'stop_project_service.ps1') -Service tomcat
if(Test-Path -LiteralPath $exploded){Move-Item -LiteralPath $exploded -Destination (Join-Path $backup 'portal-expanded')}
Copy-Item -LiteralPath $builtWar -Destination $war -Force
& (Join-Path $PSScriptRoot 'runtime.ps1') -Action tomcat
Write-Output ('Portal archive deployed; backup: '+$backup+'. HTTP health must be verified separately.')
