$ErrorActionPreference='Stop'
$owned=Split-Path -Parent $PSCommandPath
$project='D:\云服务工程项目\FootballCloud'
$fixtureSource=Join-Path $project 'data/catalog-supplement-v1'
$fixtureTarget=Join-Path $owned 'isolated-src/data/catalog-supplement-v1'
New-Item -ItemType Directory -Path $fixtureTarget -Force|Out-Null
$ledger=@()
foreach($f in Get-ChildItem -LiteralPath $fixtureSource -File) {
 Copy-Item -LiteralPath $f.FullName -Destination (Join-Path $fixtureTarget $f.Name)
 $ledger+=@{path=$f.FullName;size=$f.Length;sha256=(Get-FileHash -LiteralPath $f.FullName -Algorithm SHA256).Hash}
}
$ledger|ConvertTo-Json -Depth 4|Set-Content -LiteralPath (Join-Path $owned 'catalog-fixture-inputs.json')
$jre='C:\Users\19148\Desktop\云服务器\runtime\jdk8u504-b01\bin'
$paths=@('football-contracts','football-domain','football-ingestion','football-persistence','football-services')|ForEach-Object{Join-Path $owned ('isolated-src/'+$_+'/target/classes')}
$paths+=Join-Path $owned 'isolated-src/football-services/target/test-classes'
$paths+=Get-ChildItem -LiteralPath (Join-Path $owned 'm2-cache/com/fasterxml/jackson/core') -Recurse -Filter '*.jar'|Select-Object -ExpandProperty FullName
$paths+=Join-Path $owned 'm2-cache/javax/javaee-api/7.0/javaee-api-7.0.jar'
$paths+=Join-Path $owned 'm2-cache/junit/junit/4.13.2/junit-4.13.2.jar'
$paths+=Join-Path $owned 'm2-cache/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar'
$classes=Join-Path $owned 'probe-classes';$cp=$paths -join ';'
& (Join-Path $jre 'javac.exe') -encoding UTF-8 -source 1.8 -target 1.8 -cp $cp -d $classes (Join-Path $owned 'CatalogFixtureProbe.java')
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
Push-Location (Join-Path $owned 'isolated-src/football-services')
try { & (Join-Path $jre 'java.exe') -cp ($classes+';'+$cp) CatalogFixtureProbe 2>&1|Tee-Object -FilePath (Join-Path $owned 'catalog-fixture-probe.log');$result=$LASTEXITCODE }
finally {Pop-Location}
@{exitCode=$result;executed=(Get-Date -Format o);scope='One unchanged previously skipped test method, copied fixture, memory repository, no server/DB'}|ConvertTo-Json|Set-Content -LiteralPath (Join-Path $owned 'catalog-fixture-probe-result.json')
exit $result
