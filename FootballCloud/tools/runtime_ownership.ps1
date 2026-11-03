function Assert-FootballServiceOwner($Service, [int]$OwnerId) {
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$OwnerId"
    $expectedExe = [IO.Path]::GetFullPath($Service.Executable)
    $ownershipVerified = $false
    if ($process -and $process.ExecutablePath -and $process.CommandLine) {
        $ownershipVerified = [IO.Path]::GetFullPath($process.ExecutablePath) -ieq $expectedExe -and
            $process.CommandLine.IndexOf($Service.Marker, [StringComparison]::OrdinalIgnoreCase) -ge 0
    } elseif ($process -and $Service.Name -ieq 'mysql' -and $process.Name -ieq 'mysqld.exe') {
        # A Windows service may hide process details from an unelevated session.
        # Verify its registered executable, defaults file, running state and PID.
        $registered = @(Get-CimInstance Win32_Service -Filter "ProcessId=$OwnerId" |
            Where-Object { $_.State -eq 'Running' -and $_.PathName })
        foreach ($entry in $registered) {
            $command = $entry.PathName.Trim()
            if ($command -match '^(?:"(?<exe>[^"]+\.exe)"|(?<exe>.+?\.exe))(?=\s|$)') {
                $registeredExe = [IO.Path]::GetFullPath($Matches['exe'])
                if ($registeredExe -ieq $expectedExe -and
                    $command.IndexOf($Service.Marker, [StringComparison]::OrdinalIgnoreCase) -ge 0) {
                    $ownershipVerified = $true
                    break
                }
            }
        }
    }
    if (-not $ownershipVerified) {
        throw "Cannot verify ownership of $($Service.Name) PID $OwnerId. No process was stopped."
    }
}
