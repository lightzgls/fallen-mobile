[CmdletBinding()]
param(
  [string]$Serial,
  [string]$KalaVenv,
  [ValidateRange(1, 3600)]
  [int]$StartupTimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'
$mobileRoot = Split-Path -Parent $PSScriptRoot
$backendRoot = Join-Path (Split-Path -Parent $mobileRoot) 'fallEN'
$manifest = Join-Path $backendRoot 'package.json'
if (-not (Test-Path -LiteralPath $manifest -PathType Leaf)) {
  throw "Hay clone backend vao thu muc fallEN canh fallen-mobile. Thu muc mong doi la $backendRoot."
}

$backendPackage = Get-Content -LiteralPath $manifest -Raw | ConvertFrom-Json
if (-not $backendPackage.scripts.'setup:all') {
  throw 'Hay cap nhat fallEN sang nhanh feat/ml-01b-kala-topic-pilot de co lenh setup:all.'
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
