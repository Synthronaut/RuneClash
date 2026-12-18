# Local Godot asset preview

Double-click **Preview RuneClash.cmd** in the project root. It uses the installed Godot 4.8 .NET engine, the existing C# project and the files in `game/assets/preview`. It opens `game/scenes/CachePreview.tscn` without changing the default scene in `project.godot`.

* Click Rune, Armadyl or Dharok to inspect three sample outfits. These choices are independent of the item selection spreadsheet.
* Right-click a ground tile or the minimap to walk or run there. The thin blue outline marks the current server-rule tile and the yellow outline marks the destination. Scenery occupies blocked tiles.
* Left-drag on the minimap or move the pointer to the edge of the window to pan. Middle-drag to rotate and tilt, scroll to zoom, and click Centre to return to the character.

This scene tests rendering and local movement. It uses the C# Walker and Field in scripts/Field.cs. It has no online server, combat, skilling interactions, final battlefield or finished HUD. The ground layout and lighting are local preview choices. The art and legacy animation frames come from the supplied build 241 cache. The 117 HD renderer is not installed in this scene.

## Rebuild in PowerShell from the project root

The cache and asset folders are ignored by Git. Keep them locally. The preview export reads the extracted cache directly, without writing to the ZIP. It resolves texture references from the decoded sprite set. Install dependencies in cachelab with `npm ci --ignore-scripts` if needed.

```powershell
node cachelab/decode-all.mjs --textures-only
node cachelab/export-preview.mjs
$godot = "$HOME\Tools\Godot\Godot_v4.8-stable_mono_win64\Godot_v4.8-stable_mono_win64_console.exe"
dotnet build game/RuneClash.csproj
& $godot --headless --path game --import
& $godot --headless --path game --scene res://scenes/CachePreview.tscn --quit-after 8 -- --verify-preview
node --test controls/field.test.mjs
```

The Godot check prints `CACHE_PREVIEW_OK` after it reads the animation meshes and checks blocked movement, running and walking. The animation samples use 808/819/824 for the standard pose and 2065/2064/11466 for Dharok. The texture exporter now awaits asynchronous loaders before serializing them. The preview exporter retains texture coordinates and bakes animation poses separately from the existing static GLB files.
