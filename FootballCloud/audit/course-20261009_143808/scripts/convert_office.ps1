$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$source='D:\云服务工程项目\老师下发的参考资料和作业'
$word=$null; $doc=$null
try {
 $word=New-Object -ComObject Word.Application
 $word.Visible=$false; $word.DisplayAlerts=0; $word.AutomationSecurity=3
 $doc=$word.Documents.Open((Join-Path $source '学号_姓名_班级一Cloud Service Enginee (1).doc'),$false,$true,$false)
 $output=Join-Path $root 'source\S2'
 [IO.File]::WriteAllText((Join-Path $output 'body.txt'),$doc.Content.Text,[Text.UTF8Encoding]::new($false))
 $stories=[Collections.Generic.List[object]]::new()
 foreach($story in $doc.StoryRanges){$range=$story;while($null -ne $range){$stories.Add(@{type=$range.StoryType;text=$range.Text});$range=$range.NextStoryRange}}
 $meta=@{pages=$doc.ComputeStatistics(2);tables=$doc.Tables.Count;inlineShapes=$doc.InlineShapes.Count;shapes=$doc.Shapes.Count;sections=$doc.Sections.Count;stories=$stories}
 $meta | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $output 'structure.json') -Encoding utf8
 $doc.ExportAsFixedFormat((Join-Path $output 'converted.pdf'),17)
 Write-Output ('DOC readonly pages='+$meta.pages+' tables='+$meta.tables+' inlineShapes='+$meta.inlineShapes+' shapes='+$meta.shapes)
} finally {if($null-ne $doc){$doc.Close([ref]0);[void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($doc)};if($null-ne $word){$word.Quit([ref]0);[void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($word)}}
$app=$null;$deck=$null
try{
 $app=New-Object -ComObject PowerPoint.Application;$app.AutomationSecurity=3
 $deck=$app.Presentations.Open((Join-Path $source 'C1+2SOA设计基础和云计算开发环境与平台20261001.pptx'),-1,0,0)
 $output=Join-Path $root 'source\S4'
 foreach($slide in $deck.Slides){$slide.Export((Join-Path $output ('page-{0:000}.png' -f $slide.SlideIndex)),'PNG',1800,1350)}
 Write-Output ('PPT readonly rendered original slides including hidden='+$deck.Slides.Count)
}finally{if($null-ne $deck){$deck.Close();[void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($deck)};if($null-ne $app){$app.Quit();[void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($app)}}
