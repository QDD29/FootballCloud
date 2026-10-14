$ErrorActionPreference='Stop'
$owned=Split-Path -Parent $PSCommandPath
$jre='C:\Users\19148\Desktop\云服务器\runtime\jdk8u504-b01\bin'
$paths=@('football-contracts','football-domain','football-persistence','football-services')|ForEach-Object{Join-Path $owned ('isolated-src/'+$_+'/target/classes')}
$paths+=Get-ChildItem -LiteralPath (Join-Path $owned 'm2-cache/com/fasterxml/jackson/core') -Recurse -Filter '*.jar' | Select-Object -ExpandProperty FullName
$paths+=Join-Path $owned 'm2-cache/javax/javaee-api/7.0/javaee-api-7.0.jar'
$classDirectory=Join-Path $owned 'probe-classes';New-Item -ItemType Directory -Path $classDirectory -Force|Out-Null
$cp=$paths -join ';'
& (Join-Path $jre 'javac.exe') -encoding UTF-8 -source 1.8 -target 1.8 -cp $cp -d $classDirectory (Join-Path $owned 'WorkspaceMemberContractProbe.java') 2>&1|Tee-Object -FilePath (Join-Path $owned 'contract-probe-compile.log')
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
& (Join-Path $jre 'java.exe') -cp ($classDirectory+';'+$cp) WorkspaceMemberContractProbe 2>&1|Tee-Object -FilePath (Join-Path $owned 'contract-probe.log')
exit $LASTEXITCODE
