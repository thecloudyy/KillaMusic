param([string]$Sdk=$env:ANDROID_HOME, [string]$Java=$env:JAVA_HOME)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
if(-not $Sdk -or -not $Java){throw 'Set ANDROID_HOME and JAVA_HOME (JDK 21+) first.'}
$env:ANDROID_HOME=$Sdk
$env:JAVA_HOME=$Java
$env:PATH="$Java/bin;$env:PATH"
Push-Location $root
try {
    & ./gradlew.bat --no-daemon :app:assembleRelease :app:lintRelease
    if($LASTEXITCODE -ne 0){throw 'Android compilation or lint failed'}
    if(-not $env:KILLA_KEYSTORE -or -not $env:KILLA_KEY_ALIAS -or -not $env:KILLA_STORE_PASSWORD){throw 'Release compiled. Set KILLA_KEYSTORE, KILLA_KEY_ALIAS, KILLA_STORE_PASSWORD and KILLA_KEY_PASSWORD to sign it. Never commit your signing key.'}
    if(-not $env:KILLA_KEY_PASSWORD){$env:KILLA_KEY_PASSWORD=$env:KILLA_STORE_PASSWORD}
    $output=Join-Path $root 'releases/KillaMusic-1.1.0-android.apk'
    New-Item -ItemType Directory -Force (Split-Path $output -Parent) | Out-Null
    & "$Sdk/build-tools/36.0.0/zipalign.exe" -f -p 4 app/build/outputs/apk/release/app-release-unsigned.apk "$output.aligned"
    if($LASTEXITCODE -ne 0){throw 'zipalign failed'}
    & "$Sdk/build-tools/36.0.0/apksigner.bat" sign --ks $env:KILLA_KEYSTORE --ks-key-alias $env:KILLA_KEY_ALIAS --ks-pass env:KILLA_STORE_PASSWORD --key-pass env:KILLA_KEY_PASSWORD --out $output "$output.aligned"
    if($LASTEXITCODE -ne 0){throw 'Signing failed'}
    Remove-Item -LiteralPath "$output.aligned"
    & "$Sdk/build-tools/36.0.0/apksigner.bat" verify --verbose --print-certs $output
    if($LASTEXITCODE -ne 0){throw 'Signature verification failed'}
    Get-Item $output | Select-Object FullName,Length
} finally {Pop-Location}
