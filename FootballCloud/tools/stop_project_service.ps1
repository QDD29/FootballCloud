# 用途：核对进程归属后停止本项目的 Tomcat 或 WildFly 实例。
param([Parameter(Mandatory=$true)][ValidateSet('wildfly','tomcat')][string]$Service)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
try {$config=Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $root '.local/runtime.json') | ConvertFrom-Json} catch {throw 'Invalid private runtime configuration'}
$servicePid=[int](Get-Content -LiteralPath (Join-Path $root ('.local/'+$Service+'.pid')))
$process=Get-CimInstance Win32_Process -Filter "ProcessId=$servicePid"
if($null -eq $process){Write-Output 'Project process already stopped';exit 0}
$base=if($Service -eq 'tomcat'){$config.tomcatBase}else{$config.wildflyBase}
if($process.Name -ne 'java.exe' -or -not $process.CommandLine.Contains($base)){throw 'Ownership mismatch: stop refused'}
Stop-Process -Id $servicePid
Wait-Process -Id $servicePid -ErrorAction SilentlyContinue
Write-Output ($Service+' project process stopped; unrelated services unchanged')
