using Godot;
using RuneClash.Sim;
using System;
using System.Collections.Generic;
using System.Linq;

namespace RuneClash;

public partial class MobaGame : Node3D
{
    private const double TickSeconds = 0.6;
    private const int MapHalf = 56;

    private Camera3D _camera = null!;
    private Node3D _playerNode = null!;
    private MeshInstance3D _destMarker = null!;
    private Control _hud = null!;

    // Lobby / Class Select
    private bool _inLobby = true;
    private int _selectedClass = 0; // 0 Melee, 1 Ranged, 2 Magic
    private readonly string[] _classNames = { "Melee (Dragon Scimitar)", "Ranged (Magic Shortbow)", "Magic (Staff of Air)" };

    // OSRS Camera
    private float _yaw = 0.0f;
    private float _pitch = 0.68f;
    private float _distance = 24.0f;
    private bool _rotating;
    private Vector2 _lastMouse;

    // World & Units
    private readonly Field _field = new();
    private readonly List<Unit> _units = new();
    private readonly List<Tower> _towers = new();
    private readonly List<Hitsplat> _hitsplats = new();
    private Unit _player = null!;
    private Unit? _attackTarget;
    private ImageTexture? _minimapTex;

    // Player HUD & Economy
    private int _gp = 500;
    private int _kills;
    private int _deaths;
    private int _activeTab = 1; // 0 Cmb, 1 Bag, 2 Pry, 3 Mag, 4 Shop, 5 Skl
    private int _activePrayer = -1; // 0 Magic, 1 Missiles, 2 Melee
    private int _selectedSpell = -1; // 0 Fire Blast, 1 Ice Barrage
    private int _prayer = 99;
    private bool _running = true;
    private bool _matchOver;
    private string _winner = "";
    private double _tickElapsed;
    private int _tickCount;
    private float _walkBob;
    private readonly int[] _bag = new int[28];
    private readonly List<string> _chat = new()
    {
        "Welcome to RuneClash (5v5 OSRS MOBA).",
        "Left-click ground to move, enemies to attack. Right-click for menu.",
        "Keys 1-6 switch tabs. Middle-drag or Arrow keys rotate camera."
    };

    // Right-click menu
    private bool _menuOpen;
    private Vector2 _menuPos;
    private readonly List<(string Label, Color Col, Action Fn)> _menuItems = new();

    private sealed class Unit
    {
        public string Name = "";
        public int Team; // 0 Saradomin (Blue), 1 Zamorak (Red)
        public int Role; // 0 Melee, 1 Ranged, 2 Magic
        public bool IsHero;
        public bool IsPlayer;
        public int Lane; // 0 Top, 1 Mid, 2 Bot
        public int WaypointIdx;
        public Walker Walk = null!;
        public int Hp = 100;
        public int MaxHp = 100;
        public int Cooldown;
        public int FreezeTicks;
        public int RespawnTicks;
        public int BonusDmg;
        public Node3D Node = null!;
    }

    private sealed class Tower
    {
        public string Name = "";
        public int Team;
        public bool IsNexus;
        public TilePos Tile;
        public int Hp = 300;
        public int MaxHp = 300;
        public int Cooldown;
        public Node3D Node = null!;
    }

    private sealed class Hitsplat
    {
        public Vector3 Pos;
        public int Damage;
        public int Ticks = 2;
    }

    public override void _Ready()
    {
        _camera = GetNode<Camera3D>("Camera3D");
        _playerNode = GetNode<Node3D>("Player");
        _destMarker = GetNode<MeshInstance3D>("DestMarker");
        _hud = GetNode<Control>("HudLayer/MobaHud");
        _hud.Draw += DrawHud;

        BuildMobaArena();
        BuildMinimap();
        UpdateCamera();
    }

    private void BuildMobaArena()
    {
        var st = new SurfaceTool();
        st.Begin(Mesh.PrimitiveType.Triangles);

        for (int x = -MapHalf; x < MapHalf; x++)
        {
            for (int y = -MapHalf; y < MapHalf; y++)
            {
                var p = new TilePos(x, y);
                bool inside = MapLayout.Inside(p);
                bool river = Math.Abs(x - y) <= 2;
                bool bridge = river && (Math.Abs(x + y) <= 3 || Math.Abs(Math.Abs(x + y) - 72) <= 3);
                bool onLane = IsOnLane(x, y);

                Color c;
                if (!inside) { c = new Color(0.11f, 0.16f, 0.10f); }
                else if (river && !bridge) { c = new Color(0.18f, 0.36f, 0.58f); _field.Block(p, true); }
                else if (bridge) { c = new Color(0.46f, 0.33f, 0.19f); }
                else if (onLane) { c = new Color(0.48f, 0.43f, 0.32f); }
                else { c = ((x + y) & 1) == 0 ? new Color(0.24f, 0.42f, 0.19f) : new Color(0.22f, 0.39f, 0.18f); }

                var v00 = new Vector3(x, 0, y);
                var v10 = new Vector3(x + 1, 0, y);
                var v11 = new Vector3(x + 1, 0, y + 1);
                var v01 = new Vector3(x, 0, y + 1);
                st.SetColor(c); st.SetNormal(Vector3.Up); st.AddVertex(v00);
                st.SetColor(c); st.SetNormal(Vector3.Up); st.AddVertex(v10);
                st.SetColor(c); st.SetNormal(Vector3.Up); st.AddVertex(v11);
                st.SetColor(c); st.SetNormal(Vector3.Up); st.AddVertex(v00);
                st.SetColor(c); st.SetNormal(Vector3.Up); st.AddVertex(v11);
                st.SetColor(c); st.SetNormal(Vector3.Up); st.AddVertex(v01);
            }
        }

        var mat = new StandardMaterial3D
        {
            VertexColorUseAsAlbedo = true,
            Roughness = 0.95f,
            ShadingMode = BaseMaterial3D.ShadingModeEnum.PerVertex,
        };
        var mesh = st.Commit();
        mesh.SurfaceSetMaterial(0, mat);
        AddChild(new MeshInstance3D { Mesh = mesh });

        // Jungle OSRS trees & rocks
        var rng = new Random(2746);
        string[] treeGlbs = { "res://assets/models/objects/obj_1276.glb", "res://assets/models/objects/obj_10820.glb", "res://assets/models/objects/obj_10822.glb" };
        for (int i = 0; i < 160; i++)
        {
            int tx = rng.Next(-48, 49);
            int ty = rng.Next(-48, 49);
            var tp = new TilePos(tx, ty);
            if (!MapLayout.Inside(tp) || !_field.Open(tp) || IsOnLane(tx, ty)) continue;
            if (MapLayout.Bases.Any(b => b.Chebyshev(tp) < 9)) continue;
            _field.Block(tp, true);
            SpawnGlb(treeGlbs[i % treeGlbs.Length], new Vector3(tx + 0.5f, 0, ty + 0.5f));
        }

        // Towers & Base Nexuses
        SpawnTower("Saradomin Nexus", 0, true, MapLayout.Bases[0]);
        SpawnTower("Zamorak Nexus", 1, true, MapLayout.Bases[1]);
        foreach (var lane in MapLayout.Lanes)
        {
            SpawnTower("Saradomin Tower", 0, false, lane[1]);
            SpawnTower("Zamorak Tower", 1, false, lane[^2]);
        }
    }

    private void SpawnTower(string name, int team, bool nexus, TilePos pos)
    {
        var n = new Node3D { Position = new Vector3(pos.X + 0.5f, 0, pos.Y + 0.5f) };
        var m = new MeshInstance3D
        {
            Mesh = new CylinderMesh { TopRadius = nexus ? 1.2f : 0.7f, BottomRadius = nexus ? 1.5f : 0.9f, Height = nexus ? 4.2f : 3.2f },
            Position = new Vector3(0, nexus ? 2.1f : 1.6f, 0),
            MaterialOverride = new StandardMaterial3D { AlbedoColor = team == 0 ? new Color("2f76d2") : new Color("c93b3b") },
        };
        n.AddChild(m);
        AddChild(n);
        _towers.Add(new Tower
        {
            Name = name,
            Team = team,
            IsNexus = nexus,
            Tile = pos,
            Hp = nexus ? 600 : 250,
            MaxHp = nexus ? 600 : 250,
            Node = n,
        });
    }

    private static bool IsOnLane(int x, int y)
    {
        foreach (var lane in MapLayout.Lanes)
        {
            for (int i = 0; i < lane.Length - 1; i++)
            {
                var a = lane[i];
                var b = lane[i + 1];
                float dx = b.X - a.X, dy = b.Y - a.Y;
                float len2 = dx * dx + dy * dy;
                if (len2 < 1) continue;
                float t = Math.Clamp(((x - a.X) * dx + (y - a.Y) * dy) / len2, 0f, 1f);
                float px = a.X + t * dx, py = a.Y + t * dy;
                if (MathF.Sqrt((x - px) * (x - px) + (y - py) * (y - py)) <= 2.4f) return true;
            }
        }
        return false;
    }

    private void StartMatch()
    {
        _inLobby = false;
        _player = new Unit
        {
            Name = "You",
            Team = 0,
            Role = _selectedClass,
            IsHero = true,
            IsPlayer = true,
            Walk = new Walker(_field, new TilePos(-38, 28)),
            Hp = 99,
            MaxHp = 99,
            Node = _playerNode,
        };
        _units.Add(_player);
        _bag[0] = 385; // Shark
        _bag[1] = 385;
        _bag[2] = 385;

        // Spawn 4 allied + 5 enemy heroes
        for (int i = 0; i < 4; i++)
            SpawnHero($"Saradomin Hero {i + 1}", 0, i % 3, i % 3, new TilePos(-36 + i, 26));
        for (int i = 0; i < 5; i++)
            SpawnHero($"Zamorak Hero {i + 1}", 1, i % 3, i % 3, new TilePos(36 - i, -26));

        SpawnWave();
        _playerNode.Position = new Vector3(_player.Walk.Tile.X + 0.5f, 0, _player.Walk.Tile.Y + 0.5f);
        UpdateCamera();
    }

    private void SpawnHero(string name, int team, int role, int lane, TilePos pos)
    {
        var n = SpawnGlb("res://assets/models/kits/player_default.glb", new Vector3(pos.X + 0.5f, 0, pos.Y + 0.5f))
                ?? new Node3D { Position = new Vector3(pos.X + 0.5f, 0, pos.Y + 0.5f) };
        _units.Add(new Unit
        {
            Name = name,
            Team = team,
            Role = role,
            IsHero = true,
            Lane = lane,
            WaypointIdx = team == 0 ? 1 : MapLayout.Lanes[lane].Length - 2,
            Walk = new Walker(_field, pos),
            Hp = 99,
            MaxHp = 99,
            Node = n,
        });
    }

    private void SpawnWave()
    {
        for (int lane = 0; lane < 3; lane++)
        {
            SpawnCreep(0, lane, MapLayout.Bases[0]);
            SpawnCreep(1, lane, MapLayout.Bases[1]);
        }
    }

    private void SpawnCreep(int team, int lane, TilePos pos)
    {
        var n = new Node3D { Position = new Vector3(pos.X + 0.5f, 0, pos.Y + 0.5f) };
        n.AddChild(new MeshInstance3D
        {
            Mesh = new BoxMesh { Size = new Vector3(0.55f, 0.9f, 0.55f) },
            Position = new Vector3(0, 0.45f, 0),
            MaterialOverride = new StandardMaterial3D { AlbedoColor = team == 0 ? new Color("58a6ff") : new Color("ff5555") },
        });
        AddChild(n);
        _units.Add(new Unit
        {
            Name = team == 0 ? "Saradomin Creep" : "Zamorak Creep",
            Team = team,
            IsHero = false,
            Lane = lane,
            WaypointIdx = team == 0 ? 1 : MapLayout.Lanes[lane].Length - 2,
            Walk = new Walker(_field, pos),
            Hp = 35,
            MaxHp = 35,
            Node = n,
        });
    }

    private Node3D? SpawnGlb(string resPath, Vector3 pos)
    {
        if (!ResourceLoader.Exists(resPath)) return null;
        var packed = GD.Load<PackedScene>(resPath);
        if (packed?.Instantiate() is not Node3D n) return null;
        n.Position = pos;
        AddChild(n);
        return n;
    }

    private void BuildMinimap()
    {
        int sz = MapHalf * 2;
        var img = Image.CreateEmpty(sz, sz, false, Image.Format.Rgb8);
        for (int x = -MapHalf; x < MapHalf; x++)
        {
            for (int y = -MapHalf; y < MapHalf; y++)
            {
                var p = new TilePos(x, y);
                Color c = !MapLayout.Inside(p) ? new Color(0.08f, 0.10f, 0.08f)
                    : !_field.Open(p) ? new Color(0.18f, 0.36f, 0.58f)
                    : IsOnLane(x, y) ? new Color(0.50f, 0.44f, 0.32f)
                    : new Color(0.24f, 0.40f, 0.19f);
                img.SetPixel(x + MapHalf, y + MapHalf, c);
            }
        }
        _minimapTex = ImageTexture.CreateFromImage(img);
    }

    public override void _Process(double delta)
    {
        if (_inLobby) { _hud.QueueRedraw(); return; }

        float rotSpeed = 2.0f * (float)delta;
        if (Input.IsKeyPressed(Key.Left)) _yaw -= rotSpeed;
        if (Input.IsKeyPressed(Key.Right)) _yaw += rotSpeed;
        if (Input.IsKeyPressed(Key.Up)) _pitch = Mathf.Clamp(_pitch + rotSpeed * 0.7f, 0.22f, 0.96f);
        if (Input.IsKeyPressed(Key.Down)) _pitch = Mathf.Clamp(_pitch - rotSpeed * 0.7f, 0.22f, 0.96f);

        _tickElapsed += delta;
        while (_tickElapsed >= TickSeconds)
        {
            _tickElapsed -= TickSeconds;
            StepTick();
        }

        // Smooth interpolation for all living units
        foreach (var u in _units)
        {
            if (u.RespawnTicks > 0) continue;
            var (ix, iy) = u.Walk.InterpolatedPosition();
            var targetPos = new Vector3(ix + 0.5f, 0, iy + 0.5f);
            var d = targetPos - u.Node.Position;
            if (d.LengthSquared() > 0.0001f)
            {
                u.Node.Rotation = new Vector3(0, MathF.Atan2(d.X, d.Z), 0);
                if (u.IsPlayer)
                {
                    _walkBob += (float)delta * (_running ? 14f : 8f);
                    targetPos.Y += MathF.Abs(MathF.Sin(_walkBob)) * 0.06f;
                }
            }
            u.Node.Position = targetPos;
        }

        _destMarker.Visible = _player.Walk.Destination.HasValue;
        if (_player.Walk.Destination is { } dest)
            _destMarker.Position = new Vector3(dest.X + 0.5f, 0.04f, dest.Y + 0.5f);

        UpdateCamera();
        _hud.QueueRedraw();
    }

    private void StepTick()
    {
        if (_matchOver) return;
        _tickCount++;
        if (_tickCount % 35 == 0) SpawnWave();

        if (_activePrayer >= 0 && _prayer > 0) _prayer = Math.Max(0, _prayer - 1);
        if (_prayer == 0) _activePrayer = -1;

        for (int i = _hitsplats.Count - 1; i >= 0; i--)
            if (--_hitsplats[i].Ticks <= 0) _hitsplats.RemoveAt(i);

        // Player auto-attack
        if (_player.RespawnTicks == 0 && _attackTarget is not null)
        {
            if (_attackTarget.RespawnTicks > 0 || _attackTarget.Hp <= 0) _attackTarget = null;
            else
            {
                int range = _player.Role == 0 ? 1 : 7;
                if (_player.Walk.Tile.Chebyshev(_attackTarget.Walk.Tile) <= range && _player.Cooldown == 0)
                {
                    int dmg = Random.Shared.Next(4, 18 + _player.BonusDmg);
                    ApplyDamage(_attackTarget, dmg, _player);
                    _player.Cooldown = 4;
                }
                else if (_player.Walk.Tile.Chebyshev(_attackTarget.Walk.Tile) > range)
                {
                    _player.Walk.MoveTo(_attackTarget.Walk.Tile);
                }
            }
        }

        // Units tick
        foreach (var u in _units.ToList())
        {
            if (u.RespawnTicks > 0)
            {
                if (--u.RespawnTicks == 0)
                {
                    u.Hp = u.MaxHp;
                    var spawn = MapLayout.Bases[u.Team];
                    u.Walk = new Walker(_field, spawn);
                    u.Node.Visible = true;
                }
                continue;
            }
            if (u.Cooldown > 0) u.Cooldown--;
            if (u.FreezeTicks > 0) { u.FreezeTicks--; continue; }

            u.Walk.Running = u.IsPlayer ? _running : u.IsHero;
            u.Walk.Advance(TickSeconds * 1000.0);

            if (u.IsPlayer) continue;

            // AI combat / lane push
            int range = u.Role == 0 ? 1 : 6;
            var foe = _units.FirstOrDefault(o => o.Team != u.Team && o.RespawnTicks == 0 && o.Walk.Tile.Chebyshev(u.Walk.Tile) <= range + 3);
            var foeTower = foe is null ? _towers.FirstOrDefault(t => t.Team != u.Team && t.Hp > 0 && t.Tile.Chebyshev(u.Walk.Tile) <= range + 2) : null;

            if (foe is not null)
            {
                if (foe.Walk.Tile.Chebyshev(u.Walk.Tile) <= range)
                {
                    if (u.Cooldown == 0)
                    {
                        int dmg = u.IsHero ? Random.Shared.Next(2, 12) : Random.Shared.Next(1, 5);
                        if (foe.IsPlayer && _activePrayer == u.Role) dmg = 0;
                        ApplyDamage(foe, dmg, u);
                        u.Cooldown = 4;
                    }
                }
                else u.Walk.MoveTo(foe.Walk.Tile);
            }
            else if (foeTower is not null)
            {
                if (foeTower.Tile.Chebyshev(u.Walk.Tile) <= range && u.Cooldown == 0)
                {
                    int dmg = Random.Shared.Next(3, 10);
                    foeTower.Hp = Math.Max(0, foeTower.Hp - dmg);
                    _hitsplats.Add(new Hitsplat { Pos = foeTower.Node.Position + Vector3.Up * 2.5f, Damage = dmg });
                    u.Cooldown = 4;
                    if (foeTower.Hp == 0) HandleTowerDestroyed(foeTower);
                }
                else if (foeTower.Tile.Chebyshev(u.Walk.Tile) > range) u.Walk.MoveTo(foeTower.Tile);
            }
            else if (!u.Walk.Destination.HasValue)
            {
                var lane = MapLayout.Lanes[u.Lane];
                var wp = lane[Math.Clamp(u.WaypointIdx, 0, lane.Length - 1)];
                if (u.Walk.Tile.Chebyshev(wp) <= 2)
                    u.WaypointIdx = Math.Clamp(u.WaypointIdx + (u.Team == 0 ? 1 : -1), 0, lane.Length - 1);
                u.Walk.MoveTo(lane[u.WaypointIdx]);
            }
        }

        // Towers tick
        foreach (var tw in _towers)
        {
            if (tw.Hp <= 0) continue;
            if (tw.Cooldown > 0) { tw.Cooldown--; continue; }
            var target = _units.FirstOrDefault(u => u.Team != tw.Team && u.RespawnTicks == 0 && u.Walk.Tile.Chebyshev(tw.Tile) <= 6);
            if (target is not null)
            {
                int dmg = Random.Shared.Next(4, 14);
                ApplyDamage(target, dmg, null);
                tw.Cooldown = 4;
            }
        }
    }

    private void ApplyDamage(Unit target, int dmg, Unit? attacker)
    {
        target.Hp = Math.Max(0, target.Hp - dmg);
        _hitsplats.Add(new Hitsplat { Pos = target.Node.Position + Vector3.Up * 1.4f, Damage = dmg });
        if (target.Hp > 0) return;

        if (attacker?.IsPlayer == true)
        {
            _gp += target.IsHero ? 250 : 35;
            if (target.IsHero) _kills++;
            LogChat($"You defeated {target.Name}! (+{(target.IsHero ? 250 : 35)} GP)");
        }
        if (target.IsPlayer)
        {
            _deaths++;
            LogChat("Oh dear, you are dead! Respawning at Saradomin base...");
        }

        if (target.IsHero)
        {
            target.RespawnTicks = 10;
            target.Node.Visible = false;
        }
        else
        {
            target.Node.QueueFree();
            _units.Remove(target);
        }
    }

    private void HandleTowerDestroyed(Tower tw)
    {
        tw.Node.Visible = false;
        LogChat($"{tw.Name} has been destroyed!");
        if (tw.IsNexus)
        {
            _matchOver = true;
            _winner = tw.Team == 1 ? "Saradomin Wins!" : "Zamorak Wins!";
            LogChat($"MATCH OVER — {_winner}");
        }
    }

    private void LogChat(string msg)
    {
        _chat.Add(msg);
        if (_chat.Count > 6) _chat.RemoveAt(0);
    }

    public override void _UnhandledInput(InputEvent @event)
    {
        if (@event is InputEventMouseButton mb && mb.Pressed)
        {
            var size = _hud.Size;
            if (_inLobby && mb.ButtonIndex == MouseButton.Left)
            {
                for (int i = 0; i < 3; i++)
                {
                    var r = new Rect2(size.X / 2 - 160, size.Y / 2 - 40 + i * 44, 320, 36);
                    if (r.HasPoint(mb.Position)) { _selectedClass = i; return; }
                }
                var playBtn = new Rect2(size.X / 2 - 110, size.Y / 2 + 110, 220, 44);
                if (playBtn.HasPoint(mb.Position)) StartMatch();
                return;
            }
            if (_inLobby) return;

            if (_menuOpen && mb.ButtonIndex == MouseButton.Left)
            {
                for (int i = 0; i < _menuItems.Count; i++)
                {
                    var r = new Rect2(_menuPos + new Vector2(0, i * 20), new Vector2(190, 20));
                    if (r.HasPoint(mb.Position)) { _menuItems[i].Fn(); break; }
                }
                _menuOpen = false;
                return;
            }

            var invRect = new Rect2(size.X - 220, size.Y - 300, 208, 290);
            var tabBar = new Rect2(invRect.Position.X, invRect.Position.Y - 28, 208, 28);
            if (mb.ButtonIndex == MouseButton.Left && tabBar.HasPoint(mb.Position))
            {
                _activeTab = Math.Clamp((int)((mb.Position.X - tabBar.Position.X) / (208f / 6f)), 0, 5);
                return;
            }

            if (mb.ButtonIndex == MouseButton.Left && invRect.HasPoint(mb.Position))
            {
                HandlePanelClick(invRect, mb.Position);
                return;
            }

            if (mb.ButtonIndex == MouseButton.Middle) { _rotating = true; _lastMouse = mb.Position; }
            else if (mb.ButtonIndex == MouseButton.WheelUp) _distance = Mathf.Max(8f, _distance * 0.9f);
            else if (mb.ButtonIndex == MouseButton.WheelDown) _distance = Mathf.Min(48f, _distance * 1.1f);
            else if (mb.ButtonIndex == MouseButton.Left || mb.ButtonIndex == MouseButton.Right)
            {
                var hit = RaycastTile(mb.Position);
                if (!hit.HasValue) return;
                var enemy = _units.FirstOrDefault(u => u.Team == 1 && u.RespawnTicks == 0 && u.Walk.Tile.Chebyshev(hit.Value) <= 1);
                var tower = _towers.FirstOrDefault(t => t.Team == 1 && t.Hp > 0 && t.Tile.Chebyshev(hit.Value) <= 1);

                if (mb.ButtonIndex == MouseButton.Left)
                {
                    _menuOpen = false;
                    if (enemy is not null && _selectedSpell >= 0)
                    {
                        int dmg = _selectedSpell == 1 ? Random.Shared.Next(12, 30) : Random.Shared.Next(10, 24);
                        if (_selectedSpell == 1) enemy.FreezeTicks = 16;
                        ApplyDamage(enemy, dmg, _player);
                        _selectedSpell = -1;
                    }
                    else if (enemy is not null)
                    {
                        _attackTarget = enemy;
                        _player.Walk.MoveTo(enemy.Walk.Tile);
                    }
                    else if (tower is not null)
                    {
                        _attackTarget = null;
                        _player.Walk.MoveTo(tower.Tile);
                        if (_player.Walk.Tile.Chebyshev(tower.Tile) <= 2 && _player.Cooldown == 0)
                        {
                            int dmg = Random.Shared.Next(8, 20 + _player.BonusDmg);
                            tower.Hp = Math.Max(0, tower.Hp - dmg);
                            _hitsplats.Add(new Hitsplat { Pos = tower.Node.Position + Vector3.Up * 2.5f, Damage = dmg });
                            _player.Cooldown = 4;
                            if (tower.Hp == 0) HandleTowerDestroyed(tower);
                        }
                    }
                    else
                    {
                        _attackTarget = null;
                        _player.Walk.MoveTo(hit.Value);
                    }
                }
                else
                {
                    _menuOpen = true;
                    _menuPos = mb.Position;
                    _menuItems.Clear();
                    if (enemy is not null) _menuItems.Add(($"Attack {enemy.Name}", new Color("ffff00"), () => { _attackTarget = enemy; _player.Walk.MoveTo(enemy.Walk.Tile); }));
                    if (tower is not null) _menuItems.Add(($"Attack {tower.Name}", new Color("ffff00"), () => _player.Walk.MoveTo(tower.Tile)));
                    _menuItems.Add(("Walk here", Colors.White, () => { _attackTarget = null; _player.Walk.MoveTo(hit.Value); }));
                    _menuItems.Add(($"Toggle Run ({(_running ? "Off" : "On")})", new Color("ffff00"), () => _running = !_running));
                    _menuItems.Add(("Cancel", Colors.White, () => { }));
                }
            }
        }
        else if (@event is InputEventMouseButton mbUp && !mbUp.Pressed && mbUp.ButtonIndex == MouseButton.Middle) _rotating = false;
        else if (@event is InputEventMouseMotion mm && _rotating)
        {
            var diff = mm.Position - _lastMouse;
            _lastMouse = mm.Position;
            _yaw -= diff.X * 0.007f;
            _pitch = Mathf.Clamp(_pitch + diff.Y * 0.006f, 0.22f, 0.96f);
        }
        else if (@event is InputEventKey ek && ek.Pressed && !ek.Echo && !_inLobby)
        {
            if (ek.Keycode >= Key.Key1 && ek.Keycode <= Key.Key6) _activeTab = (int)(ek.Keycode - Key.Key1);
        }
    }

    private void HandlePanelClick(Rect2 invRect, Vector2 pos)
    {
        if (_activeTab == 1) // Bag: click Shark to heal +20
        {
            for (int s = 0; s < 28; s++)
            {
                var r = new Rect2(invRect.Position.X + 14 + (s % 4) * 46, invRect.Position.Y + 14 + (s / 4) * 38, 38, 34);
                if (r.HasPoint(pos) && _bag[s] == 385)
                {
                    _bag[s] = 0;
                    _player.Hp = Math.Min(_player.MaxHp, _player.Hp + 20);
                    LogChat("You eat the shark and heal 20 HP.");
                    return;
                }
            }
        }
        else if (_activeTab == 2) // Prayers
        {
            for (int p = 0; p < 3; p++)
            {
                var r = new Rect2(invRect.Position.X + 14, invRect.Position.Y + 40 + p * 34, 180, 28);
                if (r.HasPoint(pos)) { _activePrayer = _activePrayer == p ? -1 : p; return; }
            }
        }
        else if (_activeTab == 3) // Spells
        {
            for (int sp = 0; sp < 2; sp++)
            {
                var r = new Rect2(invRect.Position.X + 14, invRect.Position.Y + 40 + sp * 34, 180, 28);
                if (r.HasPoint(pos)) { _selectedSpell = sp; LogChat($"Selected {(sp == 0 ? "Fire Blast" : "Ice Barrage")}."); return; }
            }
        }
        else if (_activeTab == 4) // Shop
        {
            var r1 = new Rect2(invRect.Position.X + 14, invRect.Position.Y + 40, 180, 32);
            var r2 = new Rect2(invRect.Position.X + 14, invRect.Position.Y + 80, 180, 32);
            if (r1.HasPoint(pos) && _gp >= 100)
            {
                for (int i = 0; i < 28; i++) if (_bag[i] == 0) { _bag[i] = 385; _gp -= 100; LogChat("Bought Shark (-100 GP)."); return; }
            }
            if (r2.HasPoint(pos) && _gp >= 300)
            {
                _gp -= 300; _player.BonusDmg += 8; LogChat("Bought Abyssal Whip upgrade (+8 max hit, -300 GP).");
            }
        }
    }

    private TilePos? RaycastTile(Vector2 screenPos)
    {
        var from = _camera.ProjectRayOrigin(screenPos);
        var dir = _camera.ProjectRayNormal(screenPos);
        if (Mathf.Abs(dir.Y) < 0.001f) return null;
        float t = -from.Y / dir.Y;
        if (t <= 0) return null;
        var p = from + dir * t;
        var tp = new TilePos(Mathf.FloorToInt(p.X), Mathf.FloorToInt(p.Z));
        return MapLayout.Inside(tp) ? tp : null;
    }

    private void UpdateCamera()
    {
        var target = _inLobby ? Vector3.Zero : _playerNode.Position + Vector3.Up * 0.9f;
        var offset = new Vector3(
            Mathf.Sin(_yaw) * Mathf.Cos(_pitch),
            Mathf.Sin(_pitch),
            Mathf.Cos(_yaw) * Mathf.Cos(_pitch)
        ) * _distance;
        _camera.Position = target + offset;
        _camera.LookAt(target, Vector3.Up);
    }

    private void DrawHud()
    {
        var size = _hud.Size;
        var font = ThemeDB.FallbackFont;

        if (_inLobby)
        {
            _hud.DrawRect(new Rect2(Vector2.Zero, size), new Color(0.08f, 0.07f, 0.06f, 0.85f));
            var box = new Rect2(size.X / 2 - 200, size.Y / 2 - 140, 400, 320);
            _hud.DrawRect(box, new Color("2f271e"));
            _hud.DrawRect(box, new Color("ff981f"), false, 2);
            _hud.DrawString(font, new Vector2(size.X / 2 - 140, size.Y / 2 - 96), "RUNECLASH — SELECT YOUR CLASS", HorizontalAlignment.Left, -1, 18, new Color("ff981f"));

            for (int i = 0; i < 3; i++)
            {
                var r = new Rect2(size.X / 2 - 160, size.Y / 2 - 40 + i * 44, 320, 36);
                _hud.DrawRect(r, _selectedClass == i ? new Color("635036") : new Color("1f1912"));
                _hud.DrawRect(r, new Color("ff981f"), false, 1);
                _hud.DrawString(font, r.Position + new Vector2(14, 24), _classNames[i], HorizontalAlignment.Left, -1, 14, Colors.White);
            }

            var playBtn = new Rect2(size.X / 2 - 110, size.Y / 2 + 110, 220, 44);
            _hud.DrawRect(playBtn, new Color("2e6b34"));
            _hud.DrawRect(playBtn, Colors.White, false, 1);
            _hud.DrawString(font, playBtn.Position + new Vector2(56, 28), "ENTER MATCH", HorizontalAlignment.Left, -1, 16, Colors.White);
            return;
        }

        // Top-left Match Scoreboard
        var sb = new Rect2(12, 12, 270, 58);
        _hud.DrawRect(sb, new Color(0.14f, 0.11f, 0.08f, 0.9f));
        _hud.DrawRect(sb, new Color("ff981f"), false, 1);
        _hud.DrawString(font, new Vector2(22, 32), $"GP: {_gp}   K/D: {_kills}/{_deaths}", HorizontalAlignment.Left, -1, 14, new Color("ffff00"));
        _hud.DrawString(font, new Vector2(22, 54), _matchOver ? _winner : $"Sara Nexus: {_towers[0].Hp} | Zam Nexus: {_towers[1].Hp}", HorizontalAlignment.Left, -1, 13, new Color("58a6ff"));

        // Hitsplats
        foreach (var h in _hitsplats)
        {
            if (_camera.IsPositionBehind(h.Pos)) continue;
            var sp = _camera.UnprojectPosition(h.Pos);
            _hud.DrawCircle(sp, 11, h.Damage > 0 ? new Color("b81414") : new Color("1a4fb8"));
            _hud.DrawString(font, sp + new Vector2(-4, 4), h.Damage.ToString(), HorizontalAlignment.Left, -1, 12, Colors.White);
        }

        // Minimap
        var mmRect = new Rect2(size.X - 168, 12, 152, 152);
        _hud.DrawRect(new Rect2(mmRect.Position - new Vector2(4, 4), mmRect.Size + new Vector2(8, 8)), new Color("3b3226"));
        if (_minimapTex is not null) _hud.DrawTextureRect(_minimapTex, mmRect, false);
        foreach (var u in _units)
        {
            if (u.RespawnTicks > 0) continue;
            var mx = mmRect.Position.X + ((u.Walk.Tile.X + MapHalf) / (float)(MapHalf * 2)) * mmRect.Size.X;
            var my = mmRect.Position.Y + ((u.Walk.Tile.Y + MapHalf) / (float)(MapHalf * 2)) * mmRect.Size.Y;
            _hud.DrawCircle(new Vector2(mx, my), u.IsPlayer ? 3.5f : 2.2f, u.IsPlayer ? Colors.White : (u.Team == 0 ? new Color("58a6ff") : new Color("ff5555")));
        }

        _hud.DrawString(font, new Vector2(size.X - 245, 34), $"HP: {_player.Hp}/{_player.MaxHp}", HorizontalAlignment.Left, -1, 13, new Color("72ff45"));
        _hud.DrawString(font, new Vector2(size.X - 245, 56), $"Pray: {_prayer}", HorizontalAlignment.Left, -1, 13, new Color("55ddff"));

        // Chatbox
        var chatRect = new Rect2(8, size.Y - 150, 512, 142);
        _hud.DrawRect(chatRect, new Color(0.84f, 0.76f, 0.60f, 0.92f));
        _hud.DrawRect(chatRect, new Color("3b3226"), false, 2);
        for (int i = 0; i < _chat.Count; i++)
            _hud.DrawString(font, new Vector2(18, size.Y - 128 + i * 19), _chat[i], HorizontalAlignment.Left, -1, 13, Colors.Black);

        // Tabs & Panel
        var invRect = new Rect2(size.X - 220, size.Y - 300, 208, 290);
        string[] tabNames = { "Cmb", "Bag", "Pry", "Mag", "Shp", "Skl" };
        for (int t = 0; t < 6; t++)
        {
            var tr = new Rect2(invRect.Position.X + t * (208f / 6f), invRect.Position.Y - 26, 208f / 6f - 2, 24);
            _hud.DrawRect(tr, t == _activeTab ? new Color("5d503e") : new Color("2e261c"));
            _hud.DrawString(font, tr.Position + new Vector2(4, 17), tabNames[t], HorizontalAlignment.Left, -1, 11, t == _activeTab ? new Color("ff981f") : Colors.White);
        }

        _hud.DrawRect(invRect, new Color("3e3529"));
        _hud.DrawRect(invRect, new Color("221c14"), false, 2);
        if (_activeTab == 1)
        {
            for (int s = 0; s < 28; s++)
            {
                var slot = new Rect2(invRect.Position.X + 14 + (s % 4) * 46, invRect.Position.Y + 14 + (s / 4) * 38, 38, 34);
                _hud.DrawRect(slot, new Color(0.20f, 0.17f, 0.13f, 0.8f));
                if (_bag[s] == 385) _hud.DrawString(font, slot.Position + new Vector2(3, 21), "Shark", HorizontalAlignment.Left, -1, 11, new Color("ff981f"));
            }
        }
        else if (_activeTab == 2)
        {
            string[] prayers = { "Protect from Magic", "Protect from Missiles", "Protect from Melee" };
            for (int p = 0; p < 3; p++)
            {
                var r = new Rect2(invRect.Position.X + 14, invRect.Position.Y + 40 + p * 34, 180, 28);
                _hud.DrawRect(r, _activePrayer == p ? new Color("756233") : new Color("2a2219"));
                _hud.DrawString(font, r.Position + new Vector2(8, 19), prayers[p], HorizontalAlignment.Left, -1, 12, Colors.White);
            }
        }
        else if (_activeTab == 3)
        {
            string[] spells = { "Fire Blast", "Ice Barrage (Freeze)" };
            for (int sp = 0; sp < 2; sp++)
            {
                var r = new Rect2(invRect.Position.X + 14, invRect.Position.Y + 40 + sp * 34, 180, 28);
                _hud.DrawRect(r, _selectedSpell == sp ? new Color("355d75") : new Color("2a2219"));
                _hud.DrawString(font, r.Position + new Vector2(8, 19), spells[sp], HorizontalAlignment.Left, -1, 12, Colors.White);
            }
        }
        else if (_activeTab == 4)
        {
            var r1 = new Rect2(invRect.Position.X + 14, invRect.Position.Y + 40, 180, 32);
            var r2 = new Rect2(invRect.Position.X + 14, invRect.Position.Y + 80, 180, 32);
            _hud.DrawRect(r1, new Color("2a2219")); _hud.DrawString(font, r1.Position + new Vector2(8, 21), "Buy Shark (100 GP)", HorizontalAlignment.Left, -1, 12, Colors.White);
            _hud.DrawRect(r2, new Color("2a2219")); _hud.DrawString(font, r2.Position + new Vector2(8, 21), "Whip +8 Dmg (300 GP)", HorizontalAlignment.Left, -1, 12, Colors.White);
        }

        if (_menuOpen && _menuItems.Count > 0)
        {
            var bg = new Rect2(_menuPos, new Vector2(190, _menuItems.Count * 20 + 6));
            _hud.DrawRect(bg, new Color("5d5447"));
            _hud.DrawRect(bg, Colors.Black, false, 1);
            for (int i = 0; i < _menuItems.Count; i++)
                _hud.DrawString(font, _menuPos + new Vector2(8, 16 + i * 20), _menuItems[i].Label, HorizontalAlignment.Left, -1, 13, _menuItems[i].Col);
        }
    }
}
