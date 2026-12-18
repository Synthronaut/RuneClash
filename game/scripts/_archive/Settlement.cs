using Godot;
using RuneClash.Sim;
using System;
using System.Linq;
namespace RuneClash;

public partial class Settlement:Node3D
{
    internal Battle B=new();
    internal Valley World=null!;
    internal Camera3D Cam=null!;
    internal BattleHud Hud=null!;
    internal bool Started,Paused,Muted,Following=true;
    internal float MovementLead;
    internal bool NewRoute;
    internal float Yaw=-.27f,Pitch=.81f,Distance=14.25f,Progress;
    internal int Kit;
    internal Vector3 Focus;
    internal object? Hover;
    bool rotate,drag,edge,verify,controls,freeDrag;
    double seconds;
    int frames;
    AudioStreamPlayer sound=null!;
    public override void _Ready()
    {
        verify=OS.GetCmdlineUserArgs().Contains("--verify-match");
        controls=OS.GetCmdlineUserArgs().Contains("--verify-controls");
        Cam=GetNode<Camera3D>("Camera");
        World=new Valley(this);
        sound=new AudioStreamPlayer{VolumeDb=-12,MaxPolyphony=5};AddChild(sound);
        B.Sound=id=>{if(!Muted){sound.Stream=GD.Load<AudioStream>("res://assets/preview/sound"+id+".wav");sound.Play();}};
        Hud=new BattleHud{Game=this,MouseFilter=Control.MouseFilterEnum.Ignore,TextureFilter=CanvasItem.TextureFilterEnum.Nearest};
        AddChild(Hud);
        B.Note("RuneClash   /   Old School cache "+FileAccess.GetFileAsString("res://assets/preview/version.txt").Trim()+"   /   You fight for Saradomin.");
        B.Note("Choose a starting kit. Your team has four allied bots.");
        B.Note("Destroy Zamorak's standard in the north-east to win.");
        B.Note("Right-click to move. Left-click plots, resources, enemies and items.");
        B.Note("Pan at the edges or drag the map. Middle-drag rotates. Compass follows you.");
        B.Note("1 Combat   2 Inventory   3 Prayer   4 Magic   5 Equipment   6 Skills");
        Focus=Valley.At(B.Player.At);
        if(verify&&OS.GetCmdlineUserArgs().Contains("--in-game")){
            Start();for(int i=0;i<480;i++)B.Step();World.Refresh();
        }
    }
    internal void Start(){Started=true;B.Note("Build the forge at the scaffold north of your standard. Extra materials are in the bank.");}
    internal void Select(int index){Kit=index;B.StartKit(index);}
    internal void Center(){Following=true;Yaw=0;Focus=World.Position(B.Player);}
    internal void Pan(Vector3 v){Following=false;Focus=new(Math.Clamp(v.X,-53,53),0,Math.Clamp(v.Z,-49,49));}
    internal Vector2 Screen(Vector3 v)=>Cam.UnprojectPosition(v)/Hud.Scale.X;
    internal TilePos Tile(Vector2 mouse)
    {
        var origin=Cam.ProjectRayOrigin(mouse);var dir=Cam.ProjectRayNormal(mouse);
        var v=origin-dir*origin.Y/Math.Min(-.001f,dir.Y);
        return new(Mathf.RoundToInt(v.X),Mathf.RoundToInt(v.Z));
    }
    internal object? Pick(Vector2 mouse)
    {
        if(Hud.Over(mouse/Hud.Scale.X))return null;
        var tile=Tile(mouse);
        float score=2;object? best=tile;
        void Check(Vector3 bottom,float height,float radius,object thing)
        {
            if(Cam.IsPositionBehind(bottom))return;
            var start=Cam.UnprojectPosition(bottom);var end=Cam.UnprojectPosition(bottom+Vector3.Up*height);
            float scale=GetViewport().GetVisibleRect().Size.Y*1.2f/Cam.Position.DistanceTo(bottom);
            float d=Geometry2D.GetClosestPointToSegment(mouse,start,end).DistanceTo(mouse)/Math.Max(8,scale*radius);
            if(d<=1&&d<score){score=d;best=thing;}
        }
        foreach(var p in B.Sites){
            if(p.Kind==Site.Fire&&!B.CanSee(p.Pos))continue;
            if(p.Kind==Site.Catch&&(p.Ready>B.Tick||!B.CanSee(p.Pos)))continue;
            if((p.Team==1||p.Kind==Site.Drop)&&!B.CanSee(p.Pos))continue;
            if(p.Gap(tile)<=0){best=p;score=1;if(p.Kind==Site.Drop)return p;}
            if(p.Gap(tile)<=6)Check(Valley.Center(p),p.Kind==Site.Tree?2:p.Kind==Site.Standard?2.8f:p.Kind==Site.Ore?.42f:1,p.Kind==Site.Tree?.72f:.47f,p);
        }
        foreach(var a in B.Units)
            if(a!=B.Player&&a.Dead==0&&B.CanSee(a.At)&&a.At.Chebyshev(tile)<8)
                Check(World.Position(a),a.Boss?2.2f:1.13f,a.Boss?1f:.4f,a);
        return best;
    }
    internal void Move(TilePos pos){
        if(!Started||Paused||B.Player.Dead!=0)return;
        var walker=B.Player.Walk;
        bool moving=walker.Moving||walker.Destination!=null;
        B.Order(pos);
        if(!moving&&walker.NextStep!=null&&B.Player.Freeze<=B.Tick){MovementLead=1-Progress;NewRoute=true;}
    }
    internal void EdgePan(Vector2 mouse,Vector2 size,float dt){
        const float zone=30;
        if(!new Rect2(-55,-55,size.X+110,size.Y+110).HasPoint(mouse))return;
        float Axis(float x,float extent)=>Math.Clamp(x<zone?(x-zone)/zone:x>extent-zone?(x-extent+zone)/zone:0,-1,1);
        var delta=new Vector3(Axis(mouse.X,size.X),0,Axis(mouse.Y,size.Y));
        if(delta.LengthSquared()>.001f)Pan(Focus+delta.LimitLength().Rotated(Vector3.Up,Yaw)*Math.Max(12,Distance)*Math.Min(.05f,dt));
    }
    public override void _Input(InputEvent e)
    {
        if(Hud==null)return;
        if(e is InputEventKey key&&key.Pressed&&!key.Echo){
            if(Hud.Keys(key))return;
            int i=(int)key.Keycode-(int)Key.Key1;
            if(i>=0&&i<6){B.CloseBank();B.Tab=i;}
            if(key.Keycode==Key.Escape&&Started)Paused=!Paused;
        }
        if(e is InputEventMouseMotion motion){
            edge=true;
            if(freeDrag)Pan(Focus-new Vector3(motion.Relative.X,0,motion.Relative.Y).Rotated(Vector3.Up,Yaw)*Distance/GetViewport().GetVisibleRect().Size.Y);
            if(rotate){Yaw-=motion.Relative.X*.008f;Pitch=Math.Clamp(Pitch+motion.Relative.Y*.006f,.34f,1.44f);}
            if(drag)Hud.MapClick(motion.Position/Hud.Scale.X,false);
        }
        if(e is not InputEventMouseButton m)return;
        if(m.ButtonIndex==MouseButton.Middle){freeDrag=m.Pressed&&m.ShiftPressed;rotate=m.Pressed&&!freeDrag;return;}
        if(!m.Pressed){if(m.ButtonIndex==MouseButton.Left)drag=false;return;}
        if(m.ButtonIndex==MouseButton.WheelUp||m.ButtonIndex==MouseButton.WheelDown){
            if(Hud.Scroll(m.ButtonIndex==MouseButton.WheelUp?-1:1))return;
            Distance=Math.Clamp(Distance*(m.ButtonIndex==MouseButton.WheelUp?.88f:1.1364f),4,42);return;
        }
        bool right=m.ButtonIndex==MouseButton.Right;
        if(m.ButtonIndex!=MouseButton.Left&&!right)return;
        var pt=m.Position/Hud.Scale.X;
        if(Hud.Click(pt,right))return;
        if(Hud.OnMap(pt)){drag=!right;Hud.MapClick(pt,right);return;}
        if(!Started||Paused||Hud.Over(pt)||B.Winner>=0)return;
        var target=Pick(m.Position);
        if(right&&Hud.WorldOptions(pt,target))return;
        if(right){
            var tile=Tile(m.Position);
            Hud.Cross(pt,false);
            if(B.Field.Open(tile))Move(tile);else B.Note("You can't walk there.");
            return;
        }
        if(target is TilePos or null){B.Selected=-1;return;}
        Hud.Cross(pt,true);
        MovementLead=0;NewRoute=false;
        if(target is Place {Kind:Site.Drop} pile)B.PickUp(pile,pile.Loot.First());else B.Order(target);
    }
    public override void _Process(double delta)
    {
        var size=GetViewport().GetVisibleRect().Size;
        float scale=Math.Clamp(Math.Min(size.X/1060f,size.Y/680f),.65f,2.5f);
        if(scale>1&&scale<1.18)scale=1;
        Hud.Scale=Vector2.One*scale;Hud.Size=size/scale;
        if(!Paused)seconds+=delta;
        if(Started&&!Paused&&B.Winner<0){
            Progress+=(float)delta/.6f;
            while(Progress>=1){Progress-=1;B.Step();NewRoute=false;if(B.Player.Dead>0||!B.Player.Walk.Moving&&B.Player.Walk.NextStep==null)MovementLead=0;World.Refresh();}
        }
        World.DrawActors(Progress,seconds);
        var mouse=GetViewport().GetMousePosition();
        if(edge&&Started&&!rotate&&!drag&&!freeDrag&&!Paused&&!B.BankOpen&&!Hud.MenuOpen&&GetWindow().HasFocus()&&B.Winner<0)
            EdgePan(mouse,size,(float)delta);
        if(Following)Focus=World.Position(B.Player);
        var center=Focus+new Vector3(1.1f,.42f,.62f).Rotated(Vector3.Up,Yaw)*(Distance/12f);
        if(!Started)center+=new Vector3(-1.8f,0,-1.55f);
        Cam.Position=center+new Vector3(0,Mathf.Sin(Pitch),Mathf.Cos(Pitch)).Rotated(Vector3.Up,Yaw)*Distance;
        Cam.LookAt(center,Vector3.Up);
        Hover=Pick(mouse);
        Hud.QueueRedraw();
        if(controls)CheckInput(++frames);
        else if(verify&&++frames==7){
            if(DisplayServer.GetName()!="headless")GetViewport().GetTexture().GetImage().SavePng(ProjectSettings.GlobalizePath("user://match-check.png"));
            GD.Print("MATCH_RENDER_OK");GetTree().Quit();
        }
    }
    void CheckInput(int frame)
    {
        void Click(Vector2 p,MouseButton button=MouseButton.Left){
            _Input(new InputEventMouseButton{ButtonIndex=button,Position=p*Hud.Scale.X,Pressed=true});
            _Input(new InputEventMouseButton{ButtonIndex=button,Position=p*Hud.Scale.X,Pressed=false});
        }
        void Require(bool ok,string what){if(!ok)throw new InvalidOperationException(what);}
        float x=Hud.Size.X-241,y=Hud.Size.Y-335;
        switch(frame){
            case 3: Click(new(110,325));Require(Started,"Start");break;
            case 4:
                Click(new(x+58,y+132));
                Require(B.Player.Weapon==861,"Inventory swap");
                Click(new(x+58,y+132));break;
            case 5:
                var forge=B.Sites.First(p=>p.Kind==Site.Forge);
                Click(Screen(Valley.Center(forge)+Vector3.Up*.6f));
                Require(B.Player.Target==forge,"World click");
                for(int i=0;i<9;i++)B.Step();World.Refresh();
                Require(forge.Built,"Construction");break;
            case 6:
                var end=Battle.Local(0,2,2);
                Click(Screen(Valley.At(end)),MouseButton.Right);
                Require(B.Player.Walk.Destination==end,"Walk");break;
            case 7:
                Click(new(Hud.Size.X-82,83));
                Require(!Following&&Focus.Length()<1,"Map pan");break;
            case 8:
                Click(new(Hud.Size.X-163,20));
                Require(Following,"Follow");break;
            case 9:
                Click(new(x+122,y+256));Require(B.Armed,"Spec bar");break;
            case 18: GD.Print("MATCH_CONTROLS_OK");GetTree().Quit();break;
        }
        if(frame>=8&&frame<=16)B.Tab=frame-8;
    }
}
