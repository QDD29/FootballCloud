param()
$ErrorActionPreference='Stop'
$project=Split-Path -Parent $PSScriptRoot
$meta=Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $project '.local/training-test-runtime.json') | ConvertFrom-Json
$dev=Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $project '.local/runtime.json') | ConvertFrom-Json
$expected=[IO.Path]::GetFullPath((Join-Path $project '.runtime/training-test'))
if($meta.state -ne 'server-staged' -or [IO.Path]::GetFullPath($meta.testRoot) -ine $expected -or
 [IO.Path]::GetFullPath($meta.wildflyBase) -ine (Join-Path $expected 'wildfly') -or
 [IO.Path]::GetFullPath($meta.tomcatBase) -ine (Join-Path $expected 'tomcat') -or
 $meta.schema -eq $dev.database -or $meta.schema -notmatch '^football_training_test_[0-9]{14}$' -or
 [int]$meta.tomcatHttpPort -eq [int]$dev.tomcatHttpPort){throw 'Test deployment is not isolated; nothing changed.'}
$war=Join-Path $project 'football-portal/target/football-portal.war'
$ear=Join-Path $project 'football-paas/target/football-paas.ear'
foreach($source in @($war,$ear)){if(!(Test-Path -LiteralPath $source -PathType Leaf)){throw 'Build both archives first.'}}
$stop=Join-Path $PSScriptRoot 'test_training_runtime.ps1'
& powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File $stop -Action stop
if($LASTEXITCODE -ne 0){throw 'Test services could not be stopped safely.'}
$backup=Join-Path $expected ('backups/'+(Get-Date -Format yyyyMMdd-HHmmss))
New-Item -ItemType Directory -Path $backup -Force | Out-Null
$targetWar=Join-Path $meta.tomcatBase 'webapps/football-portal.war'
$targetEar=Join-Path $meta.wildflyBase 'deployments/football-paas.ear'
foreach($item in @(@($war,$targetWar),@($ear,$targetEar))){
 if(Test-Path -LiteralPath $item[1]){Copy-Item -LiteralPath $item[1] -Destination (Join-Path $backup (Split-Path $item[1] -Leaf))}
 Copy-Item -LiteralPath $item[0] -Destination $item[1] -Force
}
$expanded=[IO.Path]::GetFullPath((Join-Path $meta.tomcatBase 'webapps/football-portal'))
if($expanded -ine (Join-Path $expected 'tomcat/webapps/football-portal')){throw 'Expanded test portal path mismatch.'}
if(Test-Path -LiteralPath $expanded){Move-Item -LiteralPath $expanded -Destination (Join-Path $backup 'portal-expanded')}
Set-Content -LiteralPath ($targetEar+'.dodeploy') -Value ''
Write-Output ('Test archives updated; backup: '+$backup)
& powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File $stop -Action start
if($LASTEXITCODE -ne 0){throw 'Test services failed to become ready.'}
