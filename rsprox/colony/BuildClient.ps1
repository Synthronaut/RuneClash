$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$env:JAVA_HOME='C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
javac -encoding UTF-8 -proc:none -cp "$HOME/.runelite/repository2/*" -d classes ColonyLocalPlugin.java PartyControls.java SettlementBuild.java ColonyAtmosphere.java GatheringMap.java ColonyHotkeys.java PartyCheck.java
if($LASTEXITCODE){throw 'RuneLite plugin build failed'}
jar --create --file ColonyLocal.jar -C classes colony
if($LASTEXITCODE){throw 'Packaging failed'}
javac -encoding UTF-8 -proc:none -cp "..;$HOME/.rsprox/launcher/repository/*" -d . ColonyClient.java ColonyMenu.java FounderEditor.java RefugeArt.java
if($LASTEXITCODE){throw 'Launcher build failed'}


