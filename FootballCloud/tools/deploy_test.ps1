param()
$ErrorActionPreference='Stop'
function Copy-ArchiveAfterStop([string]$Source,[string]$Destination) {
 for($attempt=0;$attempt -lt 10;$attempt++) {
  try { Copy-Item -LiteralPath $Source -Destination $Destination -Force -ErrorAction Stop; return }
  catch {
   $errorCode=$_.Exception.HResult -band 0xFFFF
   if($errorCode -notin @(32,33) -or $attempt -eq 9){throw}
   # Windows may retain a sharing lock briefly after the verified JVM has exited.
   Start-Sleep -Milliseconds 500
  }
 }
}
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
$tomcatHttpPort=Read-ConfiguredPort $test 'tomcatHttpPort' 8098

function FullPath([string]$path) { return [IO.Path]::GetFullPath($path).TrimEnd([char]'\') }
function SamePath([string]$left,[string]$right) { return [string]::Equals((FullPath $left),(FullPath $right),[StringComparison]::OrdinalIgnoreCase) }
function AssertNotReparse([string]$path) {
 $item=Get-Item -LiteralPath $path -ErrorAction Stop
 if(($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0){throw 'Test runtime path is a reparse point; deployment refused.'}
}
$expectedWildfly=Join-Path $projectRoot '.runtime/wildfly-test'
$expectedTomcat=Join-Path $projectRoot '.runtime/tomcat-test'
if(-not (SamePath $test.wildflyBase $expectedWildfly) -or -not (SamePath $test.tomcatBase $expectedTomcat)){
 throw 'Test server base does not match this project; deployment refused.'
}
if((SamePath $test.wildflyBase $dev.wildflyBase) -or (SamePath $test.tomcatBase $dev.tomcatBase)){
 throw 'Test and development server bases overlap; deployment refused.'
}
foreach($path in @((Join-Path $projectRoot '.runtime'),$expectedWildfly,$expectedTomcat,(Join-Path $expectedWildfly 'deployments'),(Join-Path $expectedTomcat 'webapps'))){AssertNotReparse $path}
$builtEar=Join-Path $projectRoot 'football-paas/target/football-paas.ear'
$builtWar=Join-Path $projectRoot 'football-portal/target/football-portal.war'
foreach($path in @($builtEar,$builtWar)){
 if(-not (Test-Path -LiteralPath $path -PathType Leaf) -or (Get-Item -LiteralPath $path).Length -eq 0){throw 'Built EAR/WAR is missing or empty; no services stopped.'}
}
$ear=Join-Path $expectedWildfly 'deployments/football-paas.ear'
$war=Join-Path $expectedTomcat 'webapps/football-portal.war'
$expanded=Join-Path $expectedTomcat 'webapps/football-portal'
$backupRoot=Join-Path $projectRoot '.runtime/backups'
AssertNotReparse $backupRoot
$backup=Join-Path $backupRoot ('test-deploy-'+(Get-Date -Format yyyyMMdd-HHmmss)+'-'+([Guid]::NewGuid().ToString('N').Substring(0,6)))
if(-not ((FullPath $backup).StartsWith((FullPath $backupRoot)+'\',[StringComparison]::OrdinalIgnoreCase))){throw 'Backup path escaped project backups directory.'}
if(Test-Path -LiteralPath $backup){throw 'Unique test backup path already exists; deployment refused.'}
if(Test-Path -LiteralPath $expanded){
 AssertNotReparse $expanded
 $resolvedExpanded=(Resolve-Path -LiteralPath $expanded).Path
 if(-not (SamePath $resolvedExpanded $expanded) -or -not ((FullPath $resolvedExpanded).StartsWith((FullPath (Join-Path $expectedTomcat 'webapps'))+'\',[StringComparison]::OrdinalIgnoreCase))){
  throw 'Expanded portal path is outside the test webapps directory; move refused.'
 }
}
$runtimeScript=Join-Path $PSScriptRoot 'test_runtime.ps1'
New-Item -ItemType Directory -Path $backup -ErrorAction Stop | Out-Null
& powershell -NoProfile -ExecutionPolicy Bypass -File $runtimeScript -Action stop
if($LASTEXITCODE -ne 0){throw 'Stopping test-only services failed; archives unchanged.'}
if(Test-Path -LiteralPath $ear){Copy-Item -LiteralPath $ear -Destination (Join-Path $backup 'football-paas.ear') -ErrorAction Stop}
if(Test-Path -LiteralPath $war){Copy-Item -LiteralPath $war -Destination (Join-Path $backup 'football-portal.war') -ErrorAction Stop}
if(Test-Path -LiteralPath $expanded){
 $resolvedExpanded=(Resolve-Path -LiteralPath $expanded).Path
 if(-not (SamePath $resolvedExpanded $expanded)){throw 'Expanded portal changed after stop; move refused.'}
 $destination=Join-Path $backup 'portal-expanded'
 if(-not ((FullPath $destination).StartsWith((FullPath $backup)+'\',[StringComparison]::OrdinalIgnoreCase))){throw 'Expanded portal backup escaped test backup directory.'}
 Move-Item -LiteralPath $resolvedExpanded -Destination $destination -ErrorAction Stop
}
Copy-ArchiveAfterStop $builtEar $ear
Copy-ArchiveAfterStop $builtWar $war
Set-Content -LiteralPath ($ear+'.dodeploy') -Value '' -ErrorAction Stop
& powershell -NoProfile -ExecutionPolicy Bypass -File $runtimeScript -Action start
if($LASTEXITCODE -ne 0){throw 'Test deployment copied but startup/health failed; backups retained at '+$backup}
$earHash=(Get-FileHash -LiteralPath $ear -Algorithm SHA256).Hash.ToLowerInvariant()
$warHash=(Get-FileHash -LiteralPath $war -Algorithm SHA256).Hash.ToLowerInvariant()
Write-Output ('Test-only deployment healthy at http://127.0.0.1:'+$tomcatHttpPort+'/football-portal/api/v1/health; backup '+$backup)
Write-Output ('EAR SHA-256 '+$earHash+'; WAR SHA-256 '+$warHash)
