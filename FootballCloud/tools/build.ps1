param([string]$Goal='verify',[switch]$Offline,[switch]$RealData,[switch]$SkipTests,[switch]$PortalOnly)
# Compatibility entry point: paths and real-data inputs come from local configuration.
$parameters=@{Goal=$Goal; Offline=$Offline; SkipTests=$SkipTests; PortalOnly=$PortalOnly}
& (Join-Path $PSScriptRoot 'build_peer.ps1') @parameters
if($LASTEXITCODE -ne 0){throw "Maven build failed with exit code $LASTEXITCODE"}
