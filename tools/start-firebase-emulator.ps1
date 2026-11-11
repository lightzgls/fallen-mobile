[CmdletBinding()]
param(
  [string]$Serial,
  [switch]$ConnectOnly,
  [int]$StartupTimeoutSeconds = 180
)

$ErrorActionPreference = 'Stop'

function Get-OnlineAdbDevices {
  param([string]$AdbPath)

  $deviceLines = & $AdbPath devices
  if ($LASTEXITCODE -ne 0) {
    throw 'Could not query Android devices through adb.'
  }

  @($deviceLines | Select-Object -Skip 1 | ForEach-Object {
    if ($_ -match '^([^\s]+)\s+device$') { $Matches[1] }
  })
}

function Test-TcpPortOpen {
  param([int]$Port)

  $client = [System.Net.Sockets.TcpClient]::new()
  try {
    $connect = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
    if (-not $connect.AsyncWaitHandle.WaitOne(250)) { return $false }
    $client.EndConnect($connect)
    return $true
  }
  catch {
    return $false
  }
  finally {
    $client.Dispose()
  }
}

function Test-FirebaseLearnerSignIn {
  param(
    [string]$Email,
    [string]$Password
  )

  $uri = 'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-api-key'
  $body = @{
    email = $Email
    password = $Password
    returnSecureToken = $true
  } | ConvertTo-Json -Compress

  try {
    $result = Invoke-RestMethod -Method Post -Uri $uri -ContentType 'application/json' -Body $body -TimeoutSec 10
  }
  catch {
    $details = $_.ErrorDetails.Message
    if (-not $details) { $details = $_.Exception.Message }
    throw "Learner sign-in verification failed for '$Email' against the Auth emulator: $details. Check SEED_LEARNER_EMAIL and SEED_PASSWORD, then rerun the seed."
  }

  if (-not $result.localId) {
    throw "Learner sign-in verification returned no user ID for '$Email'. The Auth emulator is not ready for app sign-in."
  }
}

function ConvertTo-QuotedProcessArgument {
  param([string]$Value)

  '"' + $Value.Replace('"', '\"') + '"'
}

function Stop-ProcessTree {
  param([System.Diagnostics.Process]$Process)

  if ($null -ne $Process -and -not $Process.HasExited) {
    & taskkill.exe /PID $Process.Id /T /F 2>$null | Out-Null
  }
}

function Find-AdbExecutable {
  param([string]$ProjectRoot)

  $adbCommand = Get-Command adb.exe -ErrorAction SilentlyContinue
  if ($adbCommand) { return $adbCommand.Source }

  $sdkCandidates = [System.Collections.Generic.List[string]]::new()
  if ($env:ANDROID_SDK_ROOT) { $sdkCandidates.Add($env:ANDROID_SDK_ROOT) }
  if ($env:ANDROID_HOME) { $sdkCandidates.Add($env:ANDROID_HOME) }

  $localProperties = Join-Path $ProjectRoot 'local.properties'
  if (Test-Path -LiteralPath $localProperties -PathType Leaf) {
    $sdkProperty = Get-Content -LiteralPath $localProperties |
      Where-Object { $_ -match '^sdk\.dir=' } |
      Select-Object -First 1
    if ($sdkProperty) {
      $sdkPath = (($sdkProperty -replace '^sdk\.dir=', '') -replace '\\:', ':') -replace '\\\\', '\'
      $sdkCandidates.Add($sdkPath)
    }
  }

  foreach ($sdkRoot in $sdkCandidates) {
    $candidate = Join-Path $sdkRoot 'platform-tools\adb.exe'
    if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
  }

  return $null
}

$mobileRoot = Split-Path -Parent $PSScriptRoot
$workspaceRoot = Split-Path -Parent $mobileRoot
$backendRoot = Join-Path $workspaceRoot 'fallEN'
$firebaseCli = Join-Path $backendRoot 'node_modules\firebase-tools\lib\bin\firebase.js'
$seedCli = Join-Path $backendRoot 'node_modules\tsx\dist\cli.mjs'
$seedScript = Join-Path $backendRoot 'tools\seed.ts'
$emulatorLogRoot = Join-Path $backendRoot '.local'
$emulatorStdout = Join-Path $emulatorLogRoot 'mobile-emulators.stdout.log'
$emulatorStderr = Join-Path $emulatorLogRoot 'mobile-emulators.stderr.log'
$gradleWrapper = Join-Path $mobileRoot 'gradlew.bat'
$debugApk = Join-Path $mobileRoot 'app\build\outputs\apk\debug\app-debug.apk'
$emulatorPorts = @(9099, 8080, 9199, 5001)
$mobilePorts = @(9099, 5001, 9199)
$emulatorProcess = $null
$startedEmulators = $false
$keepReversedPorts = $false
$reversedPorts = [System.Collections.Generic.List[int]]::new()
$previousAndroidSerial = $env:ANDROID_SERIAL
$targetSerial = $null
$adbPath = $null

Push-Location -LiteralPath $mobileRoot
try {
  if (-not (Test-Path -LiteralPath $backendRoot -PathType Container)) {
    throw "Could not find sibling fallEN repository: $backendRoot"
  }
  if (-not (Test-Path -LiteralPath $firebaseCli -PathType Leaf) -or
      -not (Test-Path -LiteralPath $seedCli -PathType Leaf) -or
      -not (Test-Path -LiteralPath $seedScript -PathType Leaf)) {
    throw "fallEN dependencies are missing. Run 'npm ci' in $backendRoot first."
  }
  if (-not (Test-Path -LiteralPath $gradleWrapper -PathType Leaf)) {
    throw "Could not find the Android Gradle wrapper: $gradleWrapper"
  }

  $nodeCommand = Get-Command node.exe -ErrorAction SilentlyContinue
  $npmCommand = Get-Command npm.cmd -ErrorAction SilentlyContinue
  $adbPath = Find-AdbExecutable -ProjectRoot $mobileRoot
  if (-not $nodeCommand -or -not $npmCommand) {
    throw 'Node.js and npm must be available on PATH.'
  }
  if (-not $adbPath) {
    throw 'Could not find adb on PATH, through ANDROID_SDK_ROOT/ANDROID_HOME, or in local.properties.'
  }

  $onlineDevices = @(Get-OnlineAdbDevices -AdbPath $adbPath)
  if ($Serial) {
    if ($Serial -notin $onlineDevices) {
      throw "ADB device '$Serial' is not online. Check 'adb devices' and retry."
    }
    $targetSerial = $Serial
  }
  elseif ($onlineDevices.Count -eq 1) {
    $targetSerial = $onlineDevices[0]
  }
  elseif ($onlineDevices.Count -eq 0) {
    throw "No Android device is online. Start an Android emulator or connect a device, then retry."
  }
  else {
    throw "More than one Android device is online. Retry with -Serial <device-id>."
  }

  $occupiedPorts = @($emulatorPorts | Where-Object { Test-TcpPortOpen -Port $_ })
  if ($ConnectOnly -and $occupiedPorts.Count -ne $emulatorPorts.Count) {
    throw 'The demo-fallen Firebase emulators must be running before using -ConnectOnly.'
  }
  if ($occupiedPorts.Count -gt 0 -and $occupiedPorts.Count -lt $emulatorPorts.Count) {
    throw "Only some Firebase ports are active ($($occupiedPorts -join ', ')). Stop that partial session and retry."
  }

  Write-Host "Using Android device $targetSerial. Setting up adb reverse for Auth, Functions, and Storage..." -ForegroundColor Cyan
  $existingRoutes = & $adbPath -s $targetSerial reverse --list
  if ($LASTEXITCODE -ne 0) { throw 'Could not list existing adb reverse routes.' }
  foreach ($port in $mobilePorts) {
    if ($existingRoutes -match "\btcp:$port\s+tcp:$port\s*$") { continue }
    & $adbPath -s $targetSerial reverse --no-rebind "tcp:$port" "tcp:$port"
    if ($LASTEXITCODE -ne 0) { throw "adb reverse failed for port $port." }
    $reversedPorts.Add($port)
  }

  . (Join-Path $backendRoot 'tools\emulator-env.ps1')
  if ($occupiedPorts.Count -eq $emulatorPorts.Count) {
    Write-Host 'Using the Firebase emulators already running on ports 9099, 8080, 9199, and 5001.' -ForegroundColor Yellow
  }
  else {
    Write-Host 'Building fallEN Functions for the local emulator...' -ForegroundColor Cyan
    Push-Location -LiteralPath $backendRoot
    try {
      & $npmCommand.Source run build -w functions
      if ($LASTEXITCODE -ne 0) { throw 'Functions build failed.' }

      New-Item -ItemType Directory -Path $emulatorLogRoot -Force | Out-Null
      $arguments = @(
        (ConvertTo-QuotedProcessArgument $firebaseCli),
        'emulators:start',
        '--project demo-fallen',
        '--only auth,firestore,storage,functions'
      ) -join ' '
      $emulatorProcess = Start-Process -FilePath $nodeCommand.Source `
        -ArgumentList $arguments `
        -WorkingDirectory $backendRoot `
        -RedirectStandardOutput $emulatorStdout `
        -RedirectStandardError $emulatorStderr `
        -PassThru `
        -WindowStyle Hidden
      $startedEmulators = $true
    }
    finally {
      Pop-Location
    }

    Write-Host "Waiting for Firebase emulators (logs: $emulatorStdout)" -ForegroundColor Cyan
    $deadline = [DateTime]::UtcNow.AddSeconds($StartupTimeoutSeconds)
    while ([DateTime]::UtcNow -lt $deadline) {
      if ($emulatorProcess.HasExited) {
        $details = if (Test-Path -LiteralPath $emulatorStderr) { Get-Content -LiteralPath $emulatorStderr -Tail 30 | Out-String } else { '' }
        throw "Firebase emulator process exited with code $($emulatorProcess.ExitCode).`n$details"
      }

      $unavailablePorts = @($emulatorPorts | Where-Object { -not (Test-TcpPortOpen -Port $_) })
      if ($unavailablePorts.Count -eq 0) { break }
      Start-Sleep -Seconds 1
    }

    $unavailablePorts = @($emulatorPorts | Where-Object { -not (Test-TcpPortOpen -Port $_) })
    if ($unavailablePorts.Count -gt 0) {
      throw "Firebase emulators did not open port(s) $($unavailablePorts -join ', ') within $StartupTimeoutSeconds seconds. See $emulatorStderr"
    }
    # Give Functions time to finish loading its exported handlers after the port opens.
    Start-Sleep -Seconds 2
  }

  Write-Host 'Seeding the demo-fallen Auth and Firestore emulators...' -ForegroundColor Cyan
  Push-Location -LiteralPath $backendRoot
  try {
    & $nodeCommand.Source $seedCli $seedScript
    if ($LASTEXITCODE -ne 0) { throw 'The demo-fallen emulator seed failed.' }

    $learnerEmail = if ($env:SEED_LEARNER_EMAIL) { $env:SEED_LEARNER_EMAIL } else { 'learner@fallen.local' }
    $seedPassword = if ($env:SEED_PASSWORD) { $env:SEED_PASSWORD } else { 'Local-demo-2026!' }
    Write-Host "Verifying learner sign-in for $learnerEmail against the Auth emulator..." -ForegroundColor Cyan
    Test-FirebaseLearnerSignIn -Email $learnerEmail -Password $seedPassword
  }
  finally {
    Pop-Location
  }

  Write-Host 'Building and installing the Android debug app with 127.0.0.1 emulator routing...' -ForegroundColor Cyan
  $env:ANDROID_SERIAL = $targetSerial
  $gradleArguments = @(':app:assembleDebug', '-PfirebaseEmulatorHost=127.0.0.1')
  & $gradleWrapper @gradleArguments
  if ($LASTEXITCODE -ne 0) { throw 'Android debug build failed.' }
  if (-not (Test-Path -LiteralPath $debugApk -PathType Leaf)) {
    throw "Gradle completed but the debug APK was not found at $debugApk"
  }

  & $adbPath -s $targetSerial install -r $debugApk
  if ($LASTEXITCODE -ne 0) { throw 'Installing the Android debug app failed.' }
  & $adbPath -s $targetSerial shell am start -n 'vn.fallen.mobile.debug/com.fallen.app.MainActivity'
  if ($LASTEXITCODE -ne 0) { throw 'Launching the Android debug app failed.' }

  Write-Host ''
  Write-Host "Firebase emulator session is ready. Sign in to the debug app as $learnerEmail." -ForegroundColor Green
  if ($ConnectOnly) {
    $keepReversedPorts = $true
    return
  }
  Write-Host 'Keep this PowerShell window open while using the app. Press Ctrl+C to stop the emulators.'
  Write-Host 'Emulator UI (when enabled): http://127.0.0.1:4000'
  while (($emulatorPorts | Where-Object { -not (Test-TcpPortOpen -Port $_) }).Count -eq 0) {
    if ($startedEmulators -and $emulatorProcess.HasExited) { break }
    Start-Sleep -Seconds 1
  }
  throw 'Firebase emulators stopped.'
}
finally {
  Stop-ProcessTree -Process $emulatorProcess
  if (-not $keepReversedPorts -and $targetSerial -and $adbPath) {
    foreach ($port in $reversedPorts) {
      & $adbPath -s $targetSerial reverse --remove "tcp:$port" 2>$null | Out-Null
    }
  }
  $env:ANDROID_SERIAL = $previousAndroidSerial
  Pop-Location
}
