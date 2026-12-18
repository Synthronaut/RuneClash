using Godot;
using RuneClash.Sim;
using System;

namespace RuneClash;

internal partial class PreviewMap : Control
{
    internal PreviewField FieldData=null!;
    internal Walker Player=null!;
    internal Camera3D Camera=null!;
    internal Action<Vector3> Pan=null!;
    private static Vector2 MapPoint(float x,float z)=>new Vector2(96+x,96+z);
    private static Vector2 From(TilePos t)=>MapPoint(t.X,t.Y);
    public override void _Draw()
    {
        var center=new Vector2(96,96);
        DrawCircle(center,94,new Color("1a160f"));
        DrawCircle(center,92,new Color("756244"));
        DrawCircle(center,89,new Color("201f18"));
        DrawColoredPolygon(new[]{MapPoint(-84,-12),MapPoint(12,-84),MapPoint(84,12),MapPoint(-12,84)},new Color("505d29"));
        foreach(var path in MapLayout.Lanes)
            for(int i=1;i<path.Length;i++) DrawLine(From(path[i-1]),From(path[i]),new Color("bc9b6b"),2.7f,true);
        foreach(var (t,id) in FieldData.Objects)
            DrawCircle(From(t),1.3f,id==11364||id==11360?new Color("b1ada2"):new Color("273818"));
        DrawCircle(From(MapLayout.Bases[0]),4,new Color("55b7dc"));
        DrawCircle(From(MapLayout.Bases[1]),4,new Color("db4e46"));
        if(Player.Destination is {} goal)DrawCircle(From(goal),2.5f,Colors.Gold);
        var size=GetViewportRect().Size;
        Vector2 Project(float x,float y)
        {
            var ray=Camera.ProjectRayNormal(new Vector2(x,y));
            var hit=Camera.Position+ray*(-Camera.Position.Y/Math.Min(-.07f,ray.Y));
            return center+new Vector2(hit.X,hit.Z).LimitLength(87);
        }
        DrawPolyline(new[]{Project(0,0),Project(size.X,0),Project(size.X,size.Y),Project(0,size.Y),Project(0,0)},
            new Color(1,1,1,.76f),1.2f,true);
        DrawCircle(From(Player.Tile),2.8f,Colors.White);
    }
    public override void _GuiInput(InputEvent e)
    {
        if(e is not InputEventMouse me)return;
        var t=me.Position-new Vector2(96,96);
        if(t.Length()>88)return;
        if(e is InputEventMouseButton {Pressed:true,ButtonIndex:MouseButton.Right})
            Player.MoveTo(new TilePos(Mathf.RoundToInt(t.X),Mathf.RoundToInt(t.Y)));
        if(e is InputEventMouseButton {Pressed:true,ButtonIndex:MouseButton.Left}
            || e is InputEventMouseMotion mm && mm.ButtonMask.HasFlag(MouseButtonMask.Left))
            Pan(new Vector3(t.X,0,t.Y));
        AcceptEvent();
    }
}
