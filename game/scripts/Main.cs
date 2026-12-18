using Godot;
using RuneClash.Sim;

namespace RuneClash;

public partial class Main : Node3D
{
    private readonly Field _field = new();
    private Walker _player = null!;
    private Node3D _playerMarker = null!;
    private Camera3D _camera = null!;

    private float _yaw = 0.0f;
    private float _pitch = 0.95f;
    private float _distance = 24.0f;
    private bool _rotating;
    private Vector2 _lastMouse;

    public override void _Ready()
    {
        _player = new Walker(_field, new TilePos(0, 0));
        _camera = GetNode<Camera3D>("Camera3D");
        _playerMarker = GetNode<Node3D>("PlayerMarker");

        // Load starter OSRS Tree & Weapon if present in res://assets/models/
        TrySpawnGlb("res://assets/models/objects/obj_1276.glb", new Vector3(4, 0, -4));
        TrySpawnGlb("res://assets/models/objects/obj_10822.glb", new Vector3(-5, 0, 3));
        TrySpawnGlb("res://assets/models/items/item_4587_inv.glb", new Vector3(0, 1.2f, 0), _playerMarker);

        UpdateCamera();
    }

    private void TrySpawnGlb(string path, Vector3 pos, Node3D? parent = null)
    {
        if (!ResourceLoader.Exists(path)) return;
        var scene = GD.Load<PackedScene>(path);
        if (scene?.Instantiate() is Node3D node)
        {
            node.Position = pos;
            (parent ?? this).AddChild(node);
        }
    }

    public override void _Process(double delta)
    {
        _player.Advance(delta * 1000.0);
        var (x, y) = _player.InterpolatedPosition();
        _playerMarker.Position = new Vector3(x, 0, y);
        UpdateCamera();
    }

    public override void _UnhandledInput(InputEvent @event)
    {
        if (@event is InputEventMouseButton mb)
        {
            if (mb.ButtonIndex == MouseButton.Middle)
            {
                _rotating = mb.Pressed;
                _lastMouse = mb.Position;
            }
            else if (mb.ButtonIndex == MouseButton.WheelUp && mb.Pressed)
            {
                _distance = Mathf.Max(6.0f, _distance * 0.9f);
            }
            else if (mb.ButtonIndex == MouseButton.WheelDown && mb.Pressed)
            {
                _distance = Mathf.Min(64.0f, _distance * 1.1f);
            }
            else if (mb.ButtonIndex == MouseButton.Right && mb.Pressed)
            {
                var from = _camera.ProjectRayOrigin(mb.Position);
                var dir = _camera.ProjectRayNormal(mb.Position);
                if (Mathf.Abs(dir.Y) > 0.001f)
                {
                    float t = -from.Y / dir.Y;
                    if (t > 0)
                    {
                        var hit = from + dir * t;
                        _player.MoveTo(new TilePos(Mathf.RoundToInt(hit.X), Mathf.RoundToInt(hit.Z)));
                    }
                }
            }
        }
        else if (@event is InputEventMouseMotion mm && _rotating)
        {
            var diff = mm.Position - _lastMouse;
            _lastMouse = mm.Position;
            _yaw -= diff.X * 0.007f;
            _pitch = Mathf.Clamp(_pitch + diff.Y * 0.006f, 0.37f, 1.47f);
        }
    }

    private void UpdateCamera()
    {
        var target = _playerMarker.Position;
        var offset = new Vector3(
            Mathf.Sin(_yaw) * Mathf.Cos(_pitch),
            Mathf.Sin(_pitch),
            Mathf.Cos(_yaw) * Mathf.Cos(_pitch)
        ) * _distance;
        _camera.Position = target + offset;
        _camera.LookAt(target, Vector3.Up);
    }
}
