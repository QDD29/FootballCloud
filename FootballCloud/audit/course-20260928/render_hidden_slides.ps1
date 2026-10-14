$ErrorActionPreference = 'Stop'
$manifest = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $PSScriptRoot 'manifest.json') | ConvertFrom-Json
$ppt = $manifest | Where-Object { $_.file.EndsWith('.pptx') } | Select-Object -First 1
$app = $null
$deck = $null
$dir = Join-Path $PSScriptRoot 'render-hidden'
New-Item -ItemType Directory -Force -Path $dir | Out-Null
try {
    $app = New-Object -ComObject PowerPoint.Application
    $app.AutomationSecurity = 3
    $deck = $app.Presentations.Open($ppt.file, -1, 0, 0)
    foreach ($slide in $deck.Slides) {
        if ($slide.SlideShowTransition.Hidden -eq -1) {
            $slide.Export((Join-Path $dir ('slide-' + $slide.SlideIndex + '.png')), 'PNG', 1800, 1013)
            Write-Output ('Rendered hidden slide ' + $slide.SlideIndex)
        }
    }
} finally {
    if ($null -ne $deck) { $deck.Close(); [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($deck) }
    if ($null -ne $app) { $app.Quit(); [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($app) }
}
