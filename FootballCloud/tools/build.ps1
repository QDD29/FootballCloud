param([string]$Goal='verify',[switch]$Offline,[switch]$RealData,[switch]$SkipTests,[switch]$PortalOnly)
# 用途：兼容旧构建命令，从本机配置读取数据和工具路径，再委托 build_peer.ps1。
$parameters=@{Goal=$Goal; Offline=$Offline; SkipTests=$SkipTests; PortalOnly=$PortalOnly}
& (Join-Path $PSScriptRoot 'build_peer.ps1') @parameters
if($LASTEXITCODE -ne 0){throw "Maven build failed with exit code $LASTEXITCODE"}
