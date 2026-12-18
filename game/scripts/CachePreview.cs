using Godot;
using RuneClash.Sim;
using System;
using System.Linq;

namespace RuneClash;

public partial class CachePreview : Node3D
{
    private readonly Field _field=new();
    private Walker _walker=null!;
    private Camera3D _camera=null!;
    private PreviewMap _map=null!;
    private MeshInstance3D _avatar=null!,_tile=null!,_goal=null!;
    private CacheMesh[] _looks=null!;
    private Label _caption=null!;
    private Vector3 _focus;
    private float _yaw=-.28f,_pitch=.53f,_distance=6.8f;
    private int _kit,_clip;
    private double _time;
    private bool _drag,_edgeEnabled;
    private bool _verify;
    private int _frame;

    public override void _Ready()
    {
        _verify=OS.GetCmdlineUserArgs().Contains("--verify-preview");
        _camera=GetNode<Camera3D>("Camera");
        _walker=new Walker(_field,new TilePos(0,0));
        var scene=new PreviewField(this,_field);
        _looks=new[]{"rune","armadyl","dharok"}.Select(name=>new CacheMesh(name)).ToArray();
        _avatar=new MeshInstance3D();
        AddChild(_avatar);
        _tile=Ring(new Color(.62f,.97f,1,.64f));
        _goal=Ring(new Color(1,.83f,.16f,.96f));
        _map=new PreviewMap { FieldData=scene, Player=_walker, Camera=_camera, Pan=Focus,
            Size=new Vector2(192,192), TooltipText="Left drag to pan · Right-click to move" };
        AddChild(_map);
        var bar=new HBoxContainer();
        AddChild(bar);
        bar.SetAnchorsAndOffsetsPreset(Control.LayoutPreset.BottomLeft);
        bar.OffsetLeft=12;bar.OffsetTop=-50;bar.OffsetBottom=-12;
        void Button(string name,Action action)
        {
            var b=new Button {Text=name, FocusMode=Control.FocusModeEnum.None};
            b.Pressed+=action;
            bar.AddChild(b);
        }
        Button("Rune",()=>Wear(0));
        Button("Armadyl",()=>Wear(1));
        Button("Dharok",()=>Wear(2));
        Button("Walk / Run",()=>{_walker.Running=!_walker.Running;Caption();});
        Button("Centre",()=>Focus(_avatar.Position));
        _caption=new Label {Position=new Vector2(15,12),MouseFilter=Control.MouseFilterEnum.Ignore};
        _caption.AddThemeColorOverride("font_color",new Color("ffdd86"));
        _caption.AddThemeConstantOverride("outline_size",5);
        AddChild(_caption);
        Wear(0);
        Focus(Vector3.Zero);
        if(_verify)
        {
            foreach(var look in _looks)
                for(int i=0;i<3;i++)for(int j=0;j<310;j++)look.Pose(i,j*.02);
            if(_walker.MoveTo(new TilePos(3,1)))throw new Exception("Walked through a rock");
            if(!_walker.MoveTo(new TilePos(2,0)))throw new Exception("No route");
            _walker.Advance(600);
            if(_walker.Tile!=new TilePos(2,0)||!_walker.Striding)throw new Exception("Run tick failed");
            _walker.Running=false;
            _walker.MoveTo(new TilePos(0,0));
            _walker.Advance(600);
            if(_walker.Tile!=new TilePos(1,0))throw new Exception("Walk tick failed");
            _walker.Advance(1200);_walker.Running=true;
            if(OS.GetCmdlineUserArgs().Contains("--armadyl"))Wear(1);
            if(OS.GetCmdlineUserArgs().Contains("--dharok"))Wear(2);
            GD.Print("CACHE_PREVIEW_OK: 3 outfits, 3 clips each, blocked rock, run and walk ticks");
        }
    }
    private void Wear(int kit)
    {
        _kit=kit;
        _avatar.Mesh=_looks[_kit].Pose();
        Caption();
    }
    private void Caption()
    {
        _caption.Text=_looks[_kit].Names[0]+"   /   "+_looks[_kit].Names[7]+"   /   "+(_walker.Running?"Run":"Walk");
    }
    private MeshInstance3D Ring(Color color)
    {
        var mat=new StandardMaterial3D {ShadingMode=BaseMaterial3D.ShadingModeEnum.Unshaded,
            Transparency=BaseMaterial3D.TransparencyEnum.Alpha,AlbedoColor=color};
        var mesh=new ImmediateMesh();
        mesh.SurfaceBegin(Mesh.PrimitiveType.LineStrip,mat);
        foreach(var a in new[]{new Vector2(-.5f,-.5f),new(.5f,-.5f),new(.5f,.5f),new(-.5f,.5f),new(-.5f,-.5f)})
            mesh.SurfaceAddVertex(new Vector3(a.X,.011f,a.Y));
        mesh.SurfaceEnd();
        var node=new MeshInstance3D{Mesh=mesh,CastShadow=GeometryInstance3D.ShadowCastingSetting.Off};
        AddChild(node);return node;
    }
    private void Focus(Vector3 p)
    {
        var a=Math.Clamp(4*p.X-3*p.Z,-300,300);
        var b=Math.Clamp(3*p.X+4*p.Z,-300,300);
        _focus=new Vector3((4*a+3*b)/25,.73f,(4*b-3*a)/25);
        var offset=new Vector3(Mathf.Sin(_yaw)*Mathf.Cos(_pitch),Mathf.Sin(_pitch),Mathf.Cos(_yaw)*Mathf.Cos(_pitch));
        _camera.Position=_focus+offset*_distance;
        _camera.LookAt(_focus,Vector3.Up);
        _map.QueueRedraw();
    }
    public override void _Process(double dt)
    {
        var viewport=GetViewport();
        var size=viewport.GetVisibleRect().Size;
        _map.Position=new Vector2(size.X-202,8);
        if(!_drag&&_edgeEnabled&&GetWindow().HasFocus()&&viewport.GuiGetHoveredControl()==null)
        {
            var p=viewport.GetMousePosition();
            if(new Rect2(Vector2.Zero,size).HasPoint(p))
            {
                var dx=p.X<10?-1:p.X>size.X-10?1:0;
                var dz=p.Y<10?-1:p.Y>size.Y-10?1:0;
                if(dx!=0||dz!=0)Focus(_focus+new Vector3(dx,0,dz).Normalized().Rotated(Vector3.Up,_yaw)*Math.Min(.05f,(float)dt)*_distance);
            }
        }
        _walker.Advance(dt*1000);
        var (x,z)=_walker.InterpolatedPosition();
        var pos=new Vector3(x,.052f,z);
        var change=pos-_avatar.Position;
        if(_walker.Moving&&change.LengthSquared()>0.00000001f)
            _avatar.Rotation=new Vector3(0,Mathf.Atan2(change.X,change.Z),0);
        _avatar.Position=pos;
        int clip=_walker.Striding?2:_walker.Moving?1:0;
        if(clip!=_clip){_clip=clip;_time=0;}
        _time+=dt;
        var mesh=_looks[_kit].Pose(clip,_time);
        if(_avatar.Mesh!=mesh)_avatar.Mesh=mesh;
        _tile.Position=new Vector3(_walker.Tile.X,0,_walker.Tile.Y);
        _goal.Visible=_walker.Destination!=null;
        if(_walker.Destination is {} d)_goal.Position=new Vector3(d.X,0,d.Y);
        if(_walker.Moving||_goal.Visible)_map.QueueRedraw();
        if(_verify&&++_frame==5)
        {
            if(DisplayServer.GetName()!="headless")
                viewport.GetTexture().GetImage().SavePng(ProjectSettings.GlobalizePath("user://cache-check.png"));
            GetTree().Quit();
        }
    }
    public override void _Input(InputEvent e)
    {
        if(e is InputEventMouseButton { ButtonIndex:MouseButton.Middle,Pressed:false })_drag=false;
    }
    public override void _UnhandledInput(InputEvent e)
    {
        if(e is InputEventMouseMotion mm)
        {
            _edgeEnabled=true;
            if(_drag)
            {
                _yaw-=mm.Relative.X*.007f;
                _pitch=Math.Clamp(_pitch+mm.Relative.Y*.006f,.37f,1.47f);
                Focus(_focus);
            }
        }
        if(e is not InputEventMouseButton {Pressed:true} mb)return;
        switch(mb.ButtonIndex)
        {
            case MouseButton.Middle:_drag=true;break;
            case MouseButton.WheelUp:case MouseButton.WheelDown:
                _distance=Math.Clamp(_distance*(mb.ButtonIndex==MouseButton.WheelUp?.89f:1.12f),3.5f,64);
                Focus(_focus);break;
            case MouseButton.Right:
                var ray=_camera.ProjectRayNormal(mb.Position);
                if(ray.Y>=-.001f)return;
                var hit=_camera.Position+ray*(-_camera.Position.Y/ray.Y);
                _walker.MoveTo(new TilePos(Mathf.RoundToInt(hit.X),Mathf.RoundToInt(hit.Z)));
                break;
        }
    }
}
