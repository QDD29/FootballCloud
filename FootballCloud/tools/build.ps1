param([string]$Goal='verify',[switch]$Offline,[switch]$RealData,[switch]$SkipTests,[switch]$PortalOnly)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$env:JAVA_HOME='C:\Users\19148\Desktop\云服务器\runtime\jdk8u504-b01'
$maven='D:\大学\移动软件开发\SoftwareDeveloping\apache-maven-3.9.16\bin\mvn.cmd'
$arguments=@('-f',(Join-Path $projectRoot 'pom.xml'),('-Dmaven.repo.local='+$env:TEMP+'\footballcloud-m2'),'-B','-ntp',$Goal)
if($Offline){$arguments+='-o'}
if($PortalOnly){$arguments+=@('-pl','football-portal','-am')}
if($SkipTests){$arguments+='-DskipTests'}
if($RealData){$arguments+=('-Dfc.zip='+ (Join-Path (Split-Path -Parent $projectRoot) '球员球队联赛资源数据\FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip'));$arguments+=('-DrealPlDataRoot='+ (Join-Path (Split-Path -Parent $projectRoot) '足球云数据\英超2025-26真实数据'))}
& $maven @arguments
exit $LASTEXITCODE
