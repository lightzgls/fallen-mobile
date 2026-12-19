function Resolve-FallenBackendRoot {
  param([Parameter(Mandatory)][string]$WorkspaceRoot)

  $candidates = if ($env:FALLEN_LOCAL_BACKEND_ROOT) {
    $env:FALLEN_LOCAL_BACKEND_ROOT
  } else {
    (Join-Path $WorkspaceRoot 'fallen-backend'), (Join-Path $WorkspaceRoot 'fallEN')
  }
  foreach ($candidate in $candidates) {
    if ((Test-Path -LiteralPath (Join-Path $candidate 'package.json') -PathType Leaf) -and
        (Test-Path -LiteralPath (Join-Path $candidate 'firebase.json') -PathType Leaf)) {
      return $candidate
    }
  }

  throw "Khong tim thay backend tai $($candidates -join ', '). Hay clone lightzgls/fallen-backend canh fallen-mobile."
}
