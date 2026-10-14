$ErrorActionPreference = 'Stop'
$workspace = Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $PSScriptRoot))
$sourceDir = Get-ChildItem -LiteralPath $workspace -Directory | Where-Object { (Get-ChildItem -LiteralPath $_.FullName -Filter '*Cloud Service Enginee*.doc').Count -gt 0 } | Select-Object -First 1
if (!$sourceDir) { throw 'Source document folder not found.' }
$source = Get-ChildItem -LiteralPath $sourceDir.FullName -Filter '*Cloud Service Enginee*.doc' | Select-Object -First 1
$word = $null
$document = $null
try {
    $word = New-Object -ComObject Word.Application
    $word.Visible = $false
    $word.DisplayAlerts = 0
    $word.AutomationSecurity = 3
    $document = $word.Documents.Open($source.FullName, $false, $true, $false)
    [IO.File]::WriteAllText((Join-Path $PSScriptRoot 'assignment-body.txt'), $document.Content.Text, [Text.UTF8Encoding]::new($false))
    $document.ExportAsFixedFormat((Join-Path $PSScriptRoot 'assignment-preview.pdf'), 17)
    $extra = [Collections.Generic.List[string]]::new()
    foreach ($story in $document.StoryRanges) {
        $range = $story
        while ($null -ne $range) {
            $extra.Add(('Story type ' + $range.StoryType + "`n" + $range.Text))
            $range = $range.NextStoryRange
        }
    }
    [IO.File]::WriteAllText((Join-Path $PSScriptRoot 'assignment-stories.txt'), ($extra -join "`n`n"), [Text.UTF8Encoding]::new($false))
    Write-Output ('Read-only Word extraction complete; pages=' + $document.ComputeStatistics(2) + '; characters=' + $document.Content.Text.Length)
} finally {
    if ($null -ne $document) { $document.Close(0); [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($document) }
    if ($null -ne $word) { $word.Quit(0); [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($word) }
}
