$ErrorActionPreference='Stop'
$owned=Split-Path -Parent $PSCommandPath
$isolated=Join-Path $owned 'isolated-src'
$env:JAVA_HOME='C:\Users\19148\Desktop\云服务器\runtime\jdk8u504-b01'
$env:PATH=(Join-Path $env:JAVA_HOME 'bin')+';'+$env:PATH
$env:TEMP=Join-Path $owned 'temp'
$env:TMP=$env:TEMP
New-Item -ItemType Directory -Path $env:TEMP -Force | Out-Null
$maven='D:\大学\移动软件开发\SoftwareDeveloping\apache-maven-3.9.16\bin\mvn.cmd'
& $maven --version 2>&1 | Set-Content -LiteralPath (Join-Path $owned 'maven-version.log')
$arguments=@('-f',(Join-Path $isolated 'pom.xml'),('-Dmaven.repo.local='+ (Join-Path $owned 'm2-cache')),'-B','-ntp','-o','verify','-Dfc.zip=D:\云服务工程项目\球员球队联赛资源数据\FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip','-DrealPlDataRoot=D:\云服务工程项目\足球云数据\英超2025-26真实数据')
$started=Get-Date -Format o
& $maven @arguments 2>&1 | Tee-Object -FilePath (Join-Path $owned 'maven-verify.log')
$result=$LASTEXITCODE
@{started=$started;finished=(Get-Date -Format o);exitCode=$result;command=$maven;arguments=$arguments;isolation=$isolated;databaseAccess='No test connections, database CLI, server start or deployment. RealApiIT excluded by default Surefire naming. Existing tests use memory/fakes and isolated TemporaryFolder.'}|ConvertTo-Json -Depth 5|Set-Content -LiteralPath (Join-Path $owned 'build-result.json')
exit $result
