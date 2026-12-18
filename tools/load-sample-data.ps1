[CmdletBinding()]
param(
  [ValidateSet('active','new','done','returning','stress','disposable','guest')][string]$Profile='active',
  [switch]$Reset,
  [switch]$DeviceOnly,
  [switch]$SkipBuild,
  [string]$Serial='emulator-5554',
  [ValidateSet('live','ai-demo','offline','slow','retry','image-error','empty-decks','empty-topics','ai-limit','ai-error','pending','conflict')][string]$Scenario='live'
)
$ErrorActionPreference='Stop'
$taskRoot=Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot 'resolve-fallen-backend.ps1')
$taskBackend=Resolve-FallenBackendRoot -WorkspaceRoot (Split-Path -Parent $taskRoot)
$taskAdb=Join-Path $env:LOCALAPPDATA 'Android/Sdk/platform-tools/adb.exe'
Push-Location -LiteralPath $taskRoot
try {
  if(-not $DeviceOnly) {
    python tools/sample-data/generate.py
    if($LASTEXITCODE -ne 0){throw 'Fixture generation failed.'}
    node tools/sample-data/photos.mjs
    if($LASTEXITCODE -ne 0){throw 'Sample photo download failed.'}
    $taskSeedArgs=@('tools/sample-data/seed.mjs')
    if($Reset){$taskSeedArgs+='--reset'}
    node "$taskBackend/node_modules/tsx/dist/cli.mjs" @taskSeedArgs
    if($LASTEXITCODE -ne 0){throw 'Backend fixture seed failed.'}
    node tools/sample-data/verify.mjs
    if($LASTEXITCODE -ne 0){throw 'Backend fixture verification failed.'}
  }
  New-Item -ItemType Directory -Force app/src/debug/assets/sample-data | Out-Null
  Copy-Item -LiteralPath .local/sample-data/device.json -Destination app/src/debug/assets/sample-data/device.json
  if(-not $SkipBuild) {
    & .\gradlew.bat :app:assembleDebug --offline
    if($LASTEXITCODE -ne 0){throw 'Debug build failed.'}
    & $taskAdb -s $Serial install -r app/build/outputs/apk/debug/app-debug.apk
    if($LASTEXITCODE -ne 0){throw 'Debug install failed.'}
  }
  foreach($taskPort in @(9099,5001,9199)){& $taskAdb -s $Serial reverse "tcp:$taskPort" "tcp:$taskPort" | Out-Null}
  & $taskAdb -s $Serial shell am force-stop vn.fallen.mobile.debug
  & $taskAdb -s $Serial shell am start -n vn.fallen.mobile.debug/com.fallen.debug.SampleDataActivity --es profile $Profile --es after_scenario $Scenario --ez reset ($Reset.IsPresent.ToString().ToLower())
  if($LASTEXITCODE -ne 0){throw 'Device fixture loader failed to launch.'}
} finally {Pop-Location}
