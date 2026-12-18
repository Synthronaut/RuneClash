# Build into an empty staging folder after rsprox/VerifyRuneClash.ps1.
$ErrorActionPreference='Stop'
if(!$env:JAVA_HOME){throw 'Set JAVA_HOME to a Windows x64 JDK 21.'}
$env:Path="$env:JAVA_HOME\bin;$env:Path"
function Confirm-PackagingResult([string]$phase) {
    if($LASTEXITCODE -ne 0){throw "$phase failed ($LASTEXITCODE)"}
}
Push-Location $PSScriptRoot
try {
    if((Test-Path staging) -or (Test-Path runtime) -or (Test-Path input)){throw 'Move the previous staging, runtime and input folders out of release first.'}
    if(!(Test-Path ../rsprox/stage/game-server-0.0.5-all.jar)){throw 'Missing verified game server'}
    Set-Location ../rsprox
    javac -encoding UTF-8 -proc:none -cp ".;$HOME/.rsprox/launcher/repository/*" CastleClient.java Draft.java
    Confirm-PackagingResult 'Draft build'
    Set-Location $PSScriptRoot
    New-Item -ItemType Directory -Path input|Out-Null
    javac -encoding UTF-8 -d input Play.java
    Confirm-PackagingResult 'Launcher'
    jar --create --file input/play.jar -C input Play.class
    Confirm-PackagingResult 'Launcher archive'
    jlink --add-modules ALL-MODULE-PATH --strip-debug --no-header-files --no-man-pages --output runtime
    Confirm-PackagingResult 'Runtime'
    jpackage --name RuneClash --type app-image --input input --main-jar play.jar --main-class Play --runtime-image runtime --app-version 0.1.0 --dest staging
    Confirm-PackagingResult 'Windows executable'
    & ./assemble.ps1
    Copy-Item 'START HERE.txt' staging/RuneClash
    $bad=Get-ChildItem -File -Recurse staging | Where-Object {$_.Name -match '\.(log|pem|key|pid|ticket|rsa|err|bak|env|sql|sqlite)$|^(local-draft.txt|modulus|credentials|client.json)$'}
    if ($bad -or (Test-Path staging/RuneClash/profile)){throw 'Unexpected files in release'}
    $name='RuneClash-0.1-Windows.zip'
    if(Test-Path $name){throw 'Archive already exists. Move it first.'}
    [IO.Compression.ZipFile]::CreateFromDirectory((Resolve-Path staging/RuneClash).Path,(Join-Path $PWD $name),[IO.Compression.CompressionLevel]::Optimal,$true)
    $digest=(Get-FileHash $name -Algorithm SHA256).Hash.ToLowerInvariant()
    Set-Content SHA256.txt "$digest  $name" -Encoding ascii
    Write-Output "Built $name for testing only. No upload was performed."
} finally {Pop-Location}
