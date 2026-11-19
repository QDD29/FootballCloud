# 用途：使用本机配置以 Java 8 构建 WAR 和 EAR。
param([string]$Goal='verify',[switch]$Offline,[switch]$SkipTests,[switch]$PortalOnly)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$config=Get-Content -LiteralPath (Join-Path $projectRoot '.local/runtime.json') -Raw -Encoding UTF8 | ConvertFrom-Json
if (-not $config.maven) { throw 'Missing maven path; use configure_peer.py on the new machine.' }
$env:JAVA_HOME=$config.java
$arguments=@('-f',(Join-Path $projectRoot 'pom.xml'),'-B','-ntp',$Goal,
 ('-Dfc.zip='+$config.gameZip),('-DrealPlDataRoot='+$config.realDirectory))
if($config.mavenRepository){$arguments+=('-Dmaven.repo.local='+$config.mavenRepository)}
if($config.javaCompiler){
 if(!(Test-Path -LiteralPath $config.javaCompiler -PathType Leaf)){throw 'Configured Java compiler does not exist.'}
 $arguments+=@('-Dmaven.compiler.fork=true',('-Dmaven.compiler.executable='+$config.javaCompiler))
}
if($PortalOnly){$arguments+=@('-pl','football-portal','-am')}
if($Offline){$arguments+='-o'}
if($SkipTests){$arguments+='-DskipTests'}
& (Join-Path $config.maven 'bin/mvn.cmd') @arguments
if($LASTEXITCODE -ne 0){throw "Maven build failed with exit code $LASTEXITCODE"}
