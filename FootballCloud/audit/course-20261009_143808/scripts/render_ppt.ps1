$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$source='D:\云服务工程项目\老师下发的参考资料和作业'
$app=$null;$deck=$null
try{
 $app=New-Object -ComObject PowerPoint.Application;$app.AutomationSecurity=3
 $deck=$app.Presentations.Open((Join-Path $source 'C1+2SOA设计基础和云计算开发环境与平台20261001.pptx'),-1,0,0)
 $output=Join-Path $root 'source\S4'
 foreach($slide in $deck.Slides){$slide.Export((Join-Path $output ('page-{0:000}.png' -f $slide.SlideIndex)),'PNG',1800,1350)}
 Write-Output ('PPT readonly rendered original slides including hidden='+$deck.Slides.Count)
}finally{if($null-ne $deck){$deck.Close();[void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($deck)};if($null-ne $app){$app.Quit();[void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($app)}}
