$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot/.."
try{
$d='release/staging/RuneClash'
if(!(Test-Path "$d/RuneClash.exe") -or (Test-Path "$d/profile")){throw 'Use an unplayed app image.'}
foreach($dir in 'rsprox','lib','alter/game-server/build/libs','alter/data/castle-cache-v8'){
    New-Item -ItemType Directory -Force -Path "$d/$dir"|Out-Null
}
Copy-Item "$HOME/.rsprox/launcher/repository/*.jar" "$d/lib"
Copy-Item rsprox/stage/game-server-0.0.5-all.jar "$d/alter/game-server/build/libs"
Copy-Item alter/game.yml,alter/dev-settings.yml,alter/LICENSE "$d/alter"
Copy-Item alter/data/api.yml "$d/alter/data"
Set-Content "$d/alter/data/xteas.json" '[]' -Encoding ascii
Copy-Item alter/data/castle-cache-v8/main_file_cache.* "$d/alter/data/castle-cache-v8"
Copy-Item alter/data/cfg "$d/alter/data" -Recurse -Force
Copy-Item rsprox/RuneClashLocal.jar,rsprox/kits.txt,rsprox/Draft*.class,rsprox/CastleClient*.class "$d/rsprox"
Copy-Item rsprox/kit-art "$d/rsprox" -Recurse -Force
Get-ChildItem $d -File -Recurse |Measure-Object Length -Sum
}finally{Pop-Location}
