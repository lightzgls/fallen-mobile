[CmdletBinding()]
param(
  [string]$Serial,
  [string]$KalaVenv,
  [ValidateRange(1, 3600)]
  [int]$StartupTimeoutSeconds = 180,
  # Skip building the offline dictionary, topic pack and Survival rules for the debug APK.
  [switch]$SkipOffline
)

$ErrorActionPreference = 'Stop'
$mobileRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'resolve-fallen-backend.ps1')
$backendRoot = Resolve-FallenBackendRoot -WorkspaceRoot (Split-Path -Parent $mobileRoot)
$manifest = Join-Path $backendRoot 'package.json'

$backendPackage = Get-Content -LiteralPath $manifest -Raw | ConvertFrom-Json
if (-not $backendPackage.scripts.'setup:all') {
  throw 'Hay cap nhat fallen-backend sang nhanh beta de co lenh setup:all.'
}

$npm = Get-Command npm.cmd -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $npm) { throw 'Khong tim thay npm. Hay cai Node.js 22 va npm.' }

$setupArguments = @('run', 'setup:all', '--', '-Mobile', '-StartupTimeoutSeconds', "$StartupTimeoutSeconds")
if ($Serial) { $setupArguments += @('-Serial', $Serial) }
if ($KalaVenv) {
  $setupArguments += @('-KalaVenv', $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($KalaVenv))
}

Push-Location -LiteralPath $backendRoot
try {
  & $npm.Source @setupArguments
  if ($LASTEXITCODE -ne 0) { throw "Setup local da loi (exit code $LASTEXITCODE). Xem log phia tren." }
}
finally {
  Pop-Location
}

if (-not $SkipOffline) {
  & (Join-Path $PSScriptRoot 'build-offline.ps1')
}
