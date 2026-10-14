$ErrorActionPreference = 'Stop'
$workspace = Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $PSScriptRoot))
$manifest = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $PSScriptRoot 'manifest.json') | ConvertFrom-Json
$ppt = $manifest | Where-Object { $_.file.EndsWith('.pptx') } | Select-Object -First 1
$app = $null
$deck = $null
try {
    $app = New-Object -ComObject PowerPoint.Application
    $app.AutomationSecurity = 3
    $deck = $app.Presentations.Open($ppt.file, -1, 0, 0)
    $deck.SaveAs((Join-Path $PSScriptRoot 'slides-preview.pdf'), 32)
    Write-Output ('Read-only PowerPoint render complete; slides=' + $deck.Slides.Count)
} finally {
    if ($null -ne $deck) { $deck.Close(); [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($deck) }
    if ($null -ne $app) { $app.Quit(); [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($app) }
}
$poppler = 'C:\Users\19148\.cache\codex-runtimes\codex-primary-runtime\dependencies\native\poppler\Library\bin\pdftoppm.exe'
$sources = @($manifest | Where-Object { $_.file.EndsWith('.pdf') } | ForEach-Object { $_.file })
$sources += Join-Path $PSScriptRoot 'slides-preview.pdf'
$sources += Join-Path $PSScriptRoot 'assignment-preview.pdf'
$index = 0
foreach ($source in $sources) {
    $index++
    $dir = Join-Path $PSScriptRoot ('render-' + $index)
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    & $poppler -scale-to 1800 -png $source (Join-Path $dir 'page')
    if ($LASTEXITCODE -ne 0) { throw "Render failed: source $index" }
    Write-Output ('Rendered source ' + $index)
}
