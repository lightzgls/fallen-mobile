[CmdletBinding()]
param(
  [string]$Python = 'python'
)

# Builds everything the debug APK carries for offline use, from the backend checkout next to this repo:
# the published KALA dictionary (only when missing, it takes a few minutes), the topic and word pack,
# and the Survival rules. Re-run after the KALA data or the Survival rules change.
$ErrorActionPreference = 'Stop'
$mobileRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'resolve-fallen-backend.ps1')
$backendRoot = Resolve-FallenBackendRoot -WorkspaceRoot (Split-Path -Parent $mobileRoot)
$dictionary = Join-Path $mobileRoot '.local/offline/assets/dictionary/published.sqlite'

function Invoke-Step([string]$Name, [scriptblock]$Command) {
  Write-Host "== $Name"
  & $Command
  if ($LASTEXITCODE -ne 0) { throw "$Name failed (exit code $LASTEXITCODE)." }
}

if (-not (Test-Path -LiteralPath $dictionary)) {
  Push-Location -LiteralPath $backendRoot
  try { Invoke-Step 'Published dictionary' { npm.cmd run kala:sqlite -- $dictionary } }
  finally { Pop-Location }
}

Push-Location -LiteralPath $mobileRoot
try {
  Invoke-Step 'Topic and word pack' { & $Python -I tools/offline/pack-offline.py $dictionary $backendRoot }
  Invoke-Step 'Survival rules' { node tools/offline/build-endless.cjs $backendRoot }
  Invoke-Step 'Survival rules test' { node tools/offline/test-survival-local.cjs }
  Invoke-Step 'Endless rules test' { node tools/offline/test-endless.cjs }
}
finally {
  Pop-Location
}
