param(
  [Parameter(Mandatory=$true)][ValidateSet('football-domain','football-services','football-portal')][string]$Module,
  [Parameter(Mandatory=$true)][string[]]$Tests,
  [string]$ProjectRoot=(Split-Path -Parent $PSScriptRoot),
  [string]$EnvironmentRoot=(Join-Path (Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $PSScriptRoot))) 'FootballCloud-environment')
)
$ErrorActionPreference='Stop'
$ProjectRoot=(Resolve-Path -LiteralPath $ProjectRoot).Path
$EnvironmentRoot=(Resolve-Path -LiteralPath $EnvironmentRoot).Path
$config=Get-Content -LiteralPath (Join-Path $ProjectRoot '.local/runtime.json') -Raw -Encoding UTF8 | ConvertFrom-Json
$temp=Join-Path $EnvironmentRoot 'temp'
$repo=$config.mavenRepository
foreach ($path in @($ProjectRoot,$EnvironmentRoot,$temp,$repo)) {
  if (-not ([System.IO.Path]::GetFullPath($path) -match '^E:\\')) { throw 'Project, environment, temporary files and Maven cache must reside on E:.' }
}
if (-not $Tests -or ($Tests | Where-Object { $_ -notmatch '^[A-Za-z0-9_.$*?-]+$' })) { throw 'Invalid JUnit test class name.' }
New-Item -ItemType Directory -Force -Path $temp,$repo | Out-Null
$names=@('JAVA_HOME','TEMP','TMP','MAVEN_OPTS')
$saved=@{}
foreach ($name in $names) { $saved[$name]=[Environment]::GetEnvironmentVariable($name,'Process') }
try {
  $env:JAVA_HOME=$config.java
  $env:TEMP=$temp
  $env:TMP=$temp
  $env:MAVEN_OPTS='-Dfile.encoding=UTF-8 -Djava.io.tmpdir="'+$temp+'"'
  $argsList=@('-s',(Join-Path $EnvironmentRoot 'maven-settings.xml'),('-Dmaven.repo.local='+$repo),'-f',(Join-Path $ProjectRoot 'pom.xml'),'-B','-ntp','-o','-pl',$Module,'-am',('-Dtest='+($Tests -join ',')),'-Dsurefire.failIfNoSpecifiedTests=false',('-Dfc.zip='+$config.gameZip),('-DrealPlDataRoot='+$config.realDirectory),'test')
  & (Join-Path $config.maven 'bin/mvn.cmd') @argsList
  if ($LASTEXITCODE -ne 0) { throw "Maven test failed with exit code $LASTEXITCODE" }
} finally {
  foreach ($name in $names) { [Environment]::SetEnvironmentVariable($name,$saved[$name],'Process') }
}
