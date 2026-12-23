$ErrorActionPreference='Stop'
$path=Join-Path $PSScriptRoot '.env'
if(Test-Path $path){throw 'Existing .env preserved'}
$rng=[Security.Cryptography.RandomNumberGenerator]::Create()
try {
 $lines=foreach($key in Get-Content "$PSScriptRoot/.env.example"){
  if($key -match '^[A-Z_]+=$'){
   $bytes=New-Object byte[] 32
   $rng.GetBytes($bytes)
   $key+[BitConverter]::ToString($bytes).Replace('-','')
  }
 }
 $lines | Set-Content -Encoding ascii -LiteralPath $path
} finally { $rng.Dispose() }
