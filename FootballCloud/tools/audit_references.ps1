param(
  [string]$WorkspaceRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName PresentationCore
Add-Type -AssemblyName WindowsBase

$archivePath = Join-Path $WorkspaceRoot '球员球队联赛资源数据\fc界面.zip'
$auditRoot = Join-Path $WorkspaceRoot 'FootballCloud\audit\references\fc界面'
$originalRoot = Join-Path $auditRoot 'originals'
$previewRoot = Join-Path $auditRoot 'previews'
New-Item -ItemType Directory -Force -Path $originalRoot, $previewRoot | Out-Null

if (-not (Test-Path -LiteralPath $archivePath -PathType Leaf)) {
  throw "Reference archive not found: $archivePath"
}

$archive = [System.IO.Compression.ZipFile]::OpenRead($archivePath)
$hash = [System.Security.Cryptography.SHA256]::Create()
$manifest = [System.Collections.Generic.List[object]]::new()
try {
  $entries = @($archive.Entries | Where-Object { $_.Name -ne '' })
  $totalBytes = ($entries | Measure-Object -Property Length -Sum).Sum
  if ($entries.Count -gt 1000 -or $totalBytes -gt 2GB) {
    throw "Archive bounds exceeded: $($entries.Count) files, $totalBytes bytes"
  }
  $rootFull = [System.IO.Path]::GetFullPath($originalRoot).TrimEnd('\') + '\'
  foreach ($entry in $entries) {
    $relative = $entry.FullName.Replace('/', '\')
    $segments = $relative.Split('\')
    if ([System.IO.Path]::IsPathRooted($relative) -or $relative.Contains(':') -or $segments -contains '..' -or $segments -contains '.') {
      throw "Unsafe archive path: $($entry.FullName)"
    }
    $target = [System.IO.Path]::GetFullPath((Join-Path $originalRoot $relative))
    if (-not $target.StartsWith($rootFull, [System.StringComparison]::OrdinalIgnoreCase)) {
      throw "Archive path escapes audit directory: $($entry.FullName)"
    }
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $target) | Out-Null
    $inputStream = $entry.Open()
    $memory = [System.IO.MemoryStream]::new()
    try {
      $inputStream.CopyTo($memory)
      $bytes = $memory.ToArray()
      $digest = [System.BitConverter]::ToString($hash.ComputeHash($bytes)).Replace('-', '').ToLowerInvariant()
      [System.IO.File]::WriteAllBytes($target, $bytes)
      $manifest.Add([pscustomobject]@{ archive_path=$entry.FullName; bytes=$entry.Length; sha256=$digest; extracted_copy=$target })
    } finally {
      $inputStream.Dispose()
      $memory.Dispose()
    }
  }
} finally {
  $archive.Dispose()
  $hash.Dispose()
}
$manifest | Export-Csv -LiteralPath (Join-Path $auditRoot 'archive_manifest.csv') -NoTypeInformation -Encoding utf8

# Convert only the screenshots tied to the current software page scope.
# The source JXR files remain untouched in originals/.
$imagePrefixes = @('01_', '03_', '05_', '06_', '07_', '08_', '09_', '10_', '13_', '17_', '18_')
$conversionRows = [System.Collections.Generic.List[object]]::new()
$jxrFiles = Get-ChildItem -LiteralPath $originalRoot -Recurse -File -Filter '*.jxr' |
  Where-Object { $name = $_.Name; $imagePrefixes | Where-Object { $name.StartsWith($_, [System.StringComparison]::Ordinal) } } |
  Sort-Object FullName
foreach ($file in $jxrFiles) {
  $relative = $file.FullName.Substring($originalRoot.Length).TrimStart('\')
  $output = Join-Path $previewRoot ([System.IO.Path]::ChangeExtension($relative, '.png'))
  New-Item -ItemType Directory -Force -Path (Split-Path -Parent $output) | Out-Null
  $stream = [System.IO.File]::OpenRead($file.FullName)
  try {
    $decoder = [Windows.Media.Imaging.BitmapDecoder]::Create(
      $stream,
      [Windows.Media.Imaging.BitmapCreateOptions]::PreservePixelFormat,
      [Windows.Media.Imaging.BitmapCacheOption]::OnLoad
    )
    $frame = $decoder.Frames[0]
    $encoder = [Windows.Media.Imaging.PngBitmapEncoder]::new()
    $encoder.Frames.Add($frame)
    $outputStream = [System.IO.File]::Create($output)
    try { $encoder.Save($outputStream) } finally { $outputStream.Dispose() }
    $conversionRows.Add([pscustomobject]@{ source=$relative; width=$frame.PixelWidth; height=$frame.PixelHeight; preview=$output; status='CONVERTED' })
  } catch {
    $conversionRows.Add([pscustomobject]@{ source=$relative; width=''; height=''; preview=''; status=('FAILED: ' + $_.Exception.Message) })
  } finally {
    $stream.Dispose()
  }
}
$conversionRows | Export-Csv -LiteralPath (Join-Path $previewRoot 'conversion_manifest.csv') -NoTypeInformation -Encoding utf8
Write-Output "Extracted $($manifest.Count) entries ($totalBytes bytes); converted $($conversionRows.Count) JXR previews."
