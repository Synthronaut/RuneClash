# Run in a new PowerShell process. Builds staging artifacts only. No port, GUI, player saves or guest ticket.
$ErrorActionPreference = 'Stop'
if ($PSVersionTable.PSVersion.Major -ge 7) { $PSNativeCommandUseErrorActionPreference = $false }
$root = Split-Path -Parent $PSScriptRoot
$gradle = (Get-ChildItem "$HOME/.gradle/wrapper/dists/gradle-8.11-bin" -Recurse -Filter gradle.bat | Select-Object -First 1).FullName
$preferred = 'C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot'
if (Test-Path "$preferred/bin/java.exe") { $env:JAVA_HOME=$preferred }
if (!$gradle -or !(Test-Path "$env:JAVA_HOME/bin/java.exe")) { throw 'Install JDK 21 and Gradle 8.11 first.' }
$env:Path="$env:JAVA_HOME\bin;$env:Path"
function Confirm-GameCommand([string]$phase) {
    if ($LASTEXITCODE -ne 0) { throw "$phase failed with exit code $LASTEXITCODE" }
}
function Test-GameLog([string]$log,[string[]]$expected) {
    $content=Get-Content -Raw -LiteralPath $log
    if (!$content -or $content -match 'ERROR |Exception:|Exception in thread|Check failed|AssertionError') {
        Get-Content $log | Select-String -Pattern 'ERROR |Exception|Check failed|AssertionError' -Context 0,3 | Select-Object -First 4
        throw "Review $log"
    }
    foreach ($entry in $expected) {
        if ($content -notmatch $entry) { throw "Missing result '$entry' in $log" }
    }
}
Push-Location -LiteralPath $PSScriptRoot
try {
    Set-Location "$root/cachelab"
    node castle.mjs --verify *> "$PSScriptRoot/check-map.log"
    Confirm-GameCommand 'Map comparison'
    Test-GameLog "$PSScriptRoot/check-map.log" @('Verified [0-9]+ cache entries')
    Get-Content "$PSScriptRoot/check-map.log" -Tail 2
    Set-Location $PSScriptRoot
    $cp = ".;../runelite/cache/build/libs/*;../alter/game-server/build/libs/game-server-0.0.5-all.jar;$HOME/.runelite/repository2/*"
    javac -proc:none -cp $cp CheckWidgets.java CheckCitadel.java
    Confirm-GameCommand 'Cache readers'
    foreach ($check in 'CheckWidgets','CheckCitadel') {
        java -cp $cp $check
        Confirm-GameCommand $check
    }
    javac -encoding UTF-8 -proc:none -cp "$HOME/.runelite/repository2/*" -d guest-build local/RuneClashLocalPlugin.java local/BattleFog.java local/TacticalMap.java local/FieldGuide.java
    Confirm-GameCommand 'Client build'
    jar --create --file RuneClashNext.jar -C guest-build local
    Confirm-GameCommand 'Client package'
    javac -encoding UTF-8 -proc:none -cp ".;$HOME/.rsprox/launcher/repository/*" -d stage CastleClient.java Draft.java
    Confirm-GameCommand 'Draft build'
    java '-Djava.awt.headless=true' -cp 'stage;.' Draft
    Confirm-GameCommand 'Draft'
    Set-Location "$root/alter"
    & $gradle --offline -I ../rsprox/stage.gradle --console=plain --quiet :game-server:shadowJar *> "$PSScriptRoot/build.log"
    if($LASTEXITCODE) { Get-Content "$PSScriptRoot/build.log" -First 15; throw 'Server build failed' }
    Set-Location game-server
    $jar="$PSScriptRoot/stage/game-server-0.0.5-all.jar"
    foreach($mode in 0..6) {
        $log=if ($mode) { "$PSScriptRoot/sim$mode.log" } else { "$PSScriptRoot/audit.log" }
        java '-Druneclash=true' '-Druneclash.audit=true' "-Druneclash.sim=$mode" '-XX:ActiveProcessorCount=2' -Xmx1900m -cp $jar org.alter.game.Launcher *> $log
        Confirm-GameCommand "Game simulation $mode"
        $expected=if(!$mode) {
            @('offline world audit finished','Expedition audit passed','Hunter audit passed','Estate audit passed','Unreached: \[\] stranded monsters: \[\]','isolated=\[\], unguarded runite=\[\]')
        } else {
            @('Practice cleanup passed','700 tick simulation: .*players left 0')
        }
        if($mode -in 1..4){ $expected+="Simulation result: mode $mode " }
        if($mode -eq 5){ $expected+=@('Player actions passed','Facility upgrades passed: side 0','Facility upgrades passed: side 1') }
        if($mode -eq 6){ foreach($path in 0..2){ $expected+="Runner result: path $path, .*died true" } }
        Test-GameLog $log $expected
        Get-Content $log | Where-Object { $_ -match 'offline world audit finished|Simulation result:|Player actions passed|Runner result:|700 tick simulation:' }
    }
    Write-Output 'All seven local checks passed. Live installation unchanged.'
} finally {
    Pop-Location
}
