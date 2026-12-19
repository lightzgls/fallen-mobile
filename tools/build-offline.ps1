[CmdletBinding()]
param(
  [string]$Python = 'python'
)

# Builds everything the debug APK carries for offline use, from the backend checkout next to this repo:
# the published KALA dictionary (only when missing, it takes a few minutes), the content database made
# from it with its topic words ranked (needs numpy), and the Survival rules. Re-run after the KALA data or the Survival rules change.
$ErrorActionPreference = 'Stop'
$mobileRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'resolve-fallen-backend.ps1')
$backendRoot = Resolve-FallenBackendRoot -WorkspaceRoot (Split-Path -Parent $mobileRoot)
$assets = Join-Path $mobileRoot '.local/offline/assets'
$dictionary = Join-Path $mobileRoot '.local/offline/published.sqlite'

function Invoke-Step([string]$Name, [scriptblock]$Command) {
  Write-Host "== $Name"
  & $Command
  if ($LASTEXITCODE -ne 0) { throw "$Name failed (exit code $LASTEXITCODE)." }
}

# Earlier versions packaged the published dictionary itself and a second copy of it, kala.pack.
$packaged = Join-Path $assets 'dictionary/published.sqlite'
if ((Test-Path -LiteralPath $packaged) -and -not (Test-Path -LiteralPath $dictionary)) {
  Move-Item -LiteralPath $packaged -Destination $dictionary
}
foreach ($old in 'dictionary/published.sqlite', 'dictionary/published.sha256', 'kala.pack', 'kala.sha256') {
  $path = Join-Path $assets $old
  if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
}

if (-not (Test-Path -LiteralPath $dictionary)) {
  Push-Location -LiteralPath $backendRoot
  try { Invoke-Step 'Published dictionary' { npm.cmd run kala:sqlite -- $dictionary } }
  finally { Pop-Location }
}

Push-Location -LiteralPath $mobileRoot
try {
  Invoke-Step 'Content database' { & $Python -I -X utf8 tools/offline/pack-content.py $dictionary $backendRoot }
  Invoke-Step 'Topic words' { & $Python -I -X utf8 tools/offline/rank-topics.py $backendRoot }
  Invoke-Step 'Survival rules' { node tools/offline/build-endless.cjs $backendRoot }
  Invoke-Step 'Survival rules test' { node tools/offline/test-survival-local.cjs }
  Invoke-Step 'Endless rules test' { node tools/offline/test-endless.cjs }
}
finally {
  Pop-Location
}
