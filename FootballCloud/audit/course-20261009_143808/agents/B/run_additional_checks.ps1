param([ValidateSet('ear-diagnostic','real-it','node')][string]$Check)
$ErrorActionPreference='Stop'
$owned=Split-Path -Parent $PSCommandPath
$isolated=Join-Path $owned 'isolated-src'
$env:JAVA_HOME='C:\Users\19148\Desktop\云服务器\runtime\jdk8u504-b01'
$env:PATH=(Join-Path $env:JAVA_HOME 'bin')+';'+$env:PATH
$env:TEMP=Join-Path $owned 'temp';$env:TMP=$env:TEMP
$maven='D:\大学\移动软件开发\SoftwareDeveloping\apache-maven-3.9.16\bin\mvn.cmd'
if($Check -eq 'node') {
 $rows=@()
 foreach($script in @('test_comparison_race.cjs','test_player_detail_race.cjs','test_motion_spring.cjs')) {
  $output=& 'D:\nodejs\node.exe' (Join-Path $isolated ('tools/'+$script)) 2>&1
  $rows+=@{script=$script;exitCode=$LASTEXITCODE;output=($output -join "`n")}
 }
 $rows|ConvertTo-Json -Depth 5|Set-Content -LiteralPath (Join-Path $owned 'node-test-results.json')
 $rows|ConvertTo-Json -Depth 5
 exit 0
}
$arguments=@('-f',(Join-Path $isolated 'pom.xml'),('-Dmaven.repo.local='+ (Join-Path $owned 'm2-cache')),'-B','-ntp','-o')
if($Check -eq 'ear-diagnostic') {$arguments+=@('-e','-pl','football-paas','-am','package','-DskipTests')}
else {$arguments+=@('-pl','football-integration-tests','-am','test','-Dtest=RealApiIT','-Dsurefire.failIfNoSpecifiedTests=false','-Dfootball.api.baseUrl=http://127.0.0.1:8088/football-portal/api/v1')}
$started=Get-Date -Format o
& $maven @arguments 2>&1 | Tee-Object -FilePath (Join-Path $owned ($Check+'.log'))
$result=$LASTEXITCODE
@{started=$started;finished=(Get-Date -Format o);exitCode=$result;command=$maven;arguments=$arguments;check=$Check}|ConvertTo-Json -Depth 5|Set-Content -LiteralPath (Join-Path $owned ($Check+'-result.json'))
exit $result
