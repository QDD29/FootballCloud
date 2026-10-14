param([string]$Goal='verify',[switch]$Offline,[switch]$SkipTests)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$config=Get-Content -LiteralPath (Join-Path $projectRoot '.local/runtime.json') -Raw -Encoding UTF8 | ConvertFrom-Json
if (-not $config.maven) { throw 'Missing maven path; use configure_peer.py on the new machine.' }
$env:JAVA_HOME=$config.java
$arguments=@('-f',(Join-Path $projectRoot 'pom.xml'),'-B','-ntp',$Goal,
 ('-Dfc.zip='+$config.gameZip),('-DrealPlDataRoot='+$config.realDirectory))
if($Offline){$arguments+='-o'}
if($SkipTests){$arguments+='-DskipTests'}
& (Join-Path $config.maven 'bin/mvn.cmd') @arguments
exit $LASTEXITCODE
