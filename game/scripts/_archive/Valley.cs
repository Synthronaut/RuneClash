using Godot;
using RuneClash.Sim;
using System;
using System.Collections.Generic;
using System.Linq;
namespace RuneClash;

internal class Valley
{
    Settlement game;
    Battle b=>game.B;
    public static Vector3 At(TilePos p)=>new(p.X,0,p.Y);
    public static Vector3 Center(Place p)=>At(p.Pos)+new Vector3(p.Width-1,0,p.Depth-1)*.5f;
    readonly Dictionary<string,CacheMesh> models=new();
    readonly Dictionary<Place,(Node3D node,int key)> places=new();
    readonly Dictionary<Pawn,MeshInstance3D> actors=new();
    public readonly Image Sight=Image.CreateEmpty(128,128,false,Image.Format.R8);
    readonly ImageTexture fog;
    public Vector3 Position(Pawn a)=>actors.TryGetValue(a,out var n)?n.Position:At(a.At);
    ArrayMesh MeshOf(string name,int clip=0,double time=0)
    {
        if(!models.TryGetValue(name,out var cache))models[name]=cache=new CacheMesh(name);
        return cache.Pose(clip,time);
    }
    public Valley(Settlement g)
    {
        game=g;fog=ImageTexture.CreateFromImage(Sight);
        Ground();
        foreach(var (p,id) in b.Cover){
            Prop(g,id,At(p));if(id==724)Light(g,At(p)+Vector3.Up*1.45f);
        }
        var rng=new Random(664);
        var groups=new Dictionary<int,List<Transform3D>>();
        for(int i=0;i<6500;i++){
            float x=rng.NextSingle()*126-63,y=rng.NextSingle()*122-61;
            TilePos p=new((int)x,(int)y);
            if(Math.Abs(x-y)<5||Battle.DistanceToLane(x,y)<2.2)continue;
            int id=new[]{1173,1253,1253,1253,1124,1125,1192,1193,1189,174,175}[rng.Next(11)];
            if(!MapLayout.Inside(p))id=i%2==1?10820:10822;
            else if(MapLayout.Bases.Any(l=>l.Chebyshev(p)<7)||!b.Field.Open(p))continue;
            if(!groups.ContainsKey(id))groups[id]=new();
            groups[id].Add(new Transform3D(new Basis(Vector3.Up,rng.NextSingle()*6.28f).Scaled(Vector3.One*(.65f+rng.NextSingle()*.58f)),new(x,0,y)));
        }
        foreach(var (id,list) in groups){
            var batch=new MultiMesh{TransformFormat=MultiMesh.TransformFormatEnum.Transform3D,Mesh=MeshOf("obj"+id),InstanceCount=list.Count};
            for(int i=0;i<list.Count;i++)batch.SetInstanceTransform(i,list[i]);
            g.AddChild(new MultiMeshInstance3D{Multimesh=batch,CastShadow=GeometryInstance3D.ShadowCastingSetting.Off});
        }
        foreach(int n in new[]{-36,0,36})foreach(int side in new[]{-1,1}){
            var bridge=new Node3D{Position=new Vector3(n,0,n),RotationDegrees=new Vector3(0,45,0)};g.AddChild(bridge);
            Box(bridge,new Vector3(0,.14f,side*2.25f),new Vector3(6,.22f,.14f),22);
            for(int i=-3;i<=3;i+=3)Prop(bridge,i==0?362:724,new Vector3(i,0,side*2.25f));
        }
        Refresh();
    }
    void Ground()
    {
        var sh=new Shader{Code="""
shader_type spatial;
render_mode cull_disabled;
uniform sampler2D grass : source_color,filter_linear_mipmap,repeat_enable;
uniform sampler2D rock : source_color,filter_linear_mipmap,repeat_enable;
uniform sampler2D water : source_color,filter_linear_mipmap,repeat_enable;
uniform sampler2D wood : source_color,filter_linear_mipmap,repeat_enable;
uniform sampler2D sight : filter_linear,repeat_disable;
void fragment(){
    vec2 p=UV;
    float r=abs(p.x-p.y);
    float s=abs(p.x+p.y);
    float bridge=min(s,abs(s-72.0));
    vec3 g=texture(grass,p*.39).rgb;
    vec3 soil=texture(rock,p*.33).rgb;
    float v=texture(grass,p*.043).g;
    vec3 moss=g*vec3(.87,.94,.92)*(.61+v*.87);
    moss=mix(moss,moss.bgr*vec3(.86,.78,.84),smoothstep(12.,64.,p.x-p.y)*.53);
    vec3 dirt=soil*vec3(1.39,1.29,1.01)+vec3(.034,.026,.021);
    float path=smoothstep(.14,.85,COLOR.r+(g.g-.46)*1.23);
    vec3 col=mix(moss,dirt,path);
    col=mix(col,soil*vec3(1.14,1.09,.94),smoothstep(.1,.96,COLOR.b));
    col*=.86+COLOR.g*.24;
    col=mix(col,dirt,1.0-smoothstep(3.7,5.3,r+v*.45));
    if(r<3.55){
        vec3 w=texture(water,p*.24+vec2(-.025,-.012)*TIME).rgb;
        col=w*vec3(.41,.86,.91)+pow(texture(water,p*.46+TIME*.021).r,4.)*.32;
        col+=.12*smoothstep(2.5,3.55,r);
    }
    if(r<4.1 && bridge<3.15)col=texture(wood,vec2(p.x+p.y,p.y-p.x)*.50).rgb*1.3;
    float f=texture(sight,(p+64.5)/128.).r;
    ALBEDO=mix(col*vec3(.25,.30,.41),col,f);
    ROUGHNESS=.94;
}
"""};
        var m=new ShaderMaterial{Shader=sh};
        foreach(var (name,id) in new[]{("grass",129),("rock",11),("water",1),("wood",22)})
            m.SetShaderParameter(name,GD.Load<Texture2D>("res://assets/preview/tex"+id+".png"));
        m.SetShaderParameter("sight",fog);
        var st=new SurfaceTool();st.Begin(Mesh.PrimitiveType.Triangles);
        var rng=new Random(51);
        for(int x=-64;x<=64;x++)for(int y=-64;y<=64;y++){
            float home=Math.Min(new Vector2(x+42,y-32).Length(),new Vector2(x-42,y+32).Length());
            float d=(float)Battle.DistanceToLane(x,y);
            float path=Math.Clamp((2.7f-d)*.8f,0,1);
            if(home<7)path=Math.Max(path,.45f+rng.NextSingle()*.5f);
            st.SetColor(new Color(path,rng.NextSingle(),Math.Clamp((4.5f-home)*.6f,0,1)));
            st.SetNormal(Vector3.Up);st.SetUV(new(x,y));st.AddVertex(new(x,0,y));
            if(x<64&&y<64){int j=(x+64)*129+y+64;foreach(int k in new[]{j,j+129,j+1,j+1,j+129,j+130})st.AddIndex(k);}
        }
        game.AddChild(new MeshInstance3D{Mesh=st.Commit(),MaterialOverride=m,CastShadow=GeometryInstance3D.ShadowCastingSetting.Off});
    }
    void Box(Node3D parent,Vector3 v,Vector3 size,int id)
    {
        var mat=new StandardMaterial3D{AlbedoTexture=GD.Load<Texture2D>("res://assets/preview/tex"+id+".png"),Uv1Scale=new(Math.Max(1,size.X),Math.Max(1,size.Z),1)};
        parent.AddChild(new MeshInstance3D{Position=v,Mesh=new BoxMesh{Size=size,Material=mat}});
    }
    void Light(Node3D parent,Vector3 v)=>parent.AddChild(new OmniLight3D{Position=v,LightColor=new Color("ff9a36"),LightEnergy=1.45f,OmniRange=3.8f});
    void Prop(Node3D parent,int id,Vector3 v,float rot=0,float size=1)
    {
        parent.AddChild(new MeshInstance3D{Mesh=MeshOf("obj"+id),Position=v,RotationDegrees=new Vector3(0,rot,0),Scale=Vector3.One*size});
    }
    void Model(Place p,bool ready)
    {
        var n=new Node3D{Position=Center(p)};
        game.AddChild(n);places[p]=(n,(p.Built?1:0)+(ready?2:0));
        if(p.Kind==Site.Drop)return;
        if(p.Kind==Site.Fire){n.AddChild(new MeshInstance3D{Mesh=MeshOf("campfire")});Light(n,new(0,.7f,0));return;}
        if(p.Kind==Site.Catch){
            n.AddChild(new MeshInstance3D{Mesh=MeshOf("npc"+p.Model),Scale=Vector3.One*(p.Model==234?1.65f:1.15f)});
            return;
        }
        if(p.Plot){
            Box(n,new(0,.008f,0),new(p.Width-.05f,.04f,p.Depth-.05f),p.Built?22:11);
            if(!p.Built){
                if(p.Kind==Site.Wall)Prop(n,309,new(),p.Width>1?0:90);
                else if(p.Kind==Site.Farm)Prop(n,8132,new(0,.05f,0));
                else{
                    Prop(n,744,new(0,.05f,-.36f),0,.88f);
                    Prop(n,309,new(-.36f,0,.39f));
                }
                return;
            }
            if(p.Kind==Site.Wall){
                for(int j=-2;j<=2;j++)Prop(n,4421,p.Width>1?new(j,0,0):new(0,0,j),p.Width>1?0:90);
                return;
            }
            if(p.Kind==Site.Forge){
                Prop(n,p.Model,new(-.4f,.03f,0));Prop(n,2097,new(.94f,.03f,.72f));Prop(n,366,new(.92f,.03f,-.6f));Light(n,new(.3f,1,0));return;
            }
            if(p.Kind==Site.Kitchen)Prop(n,362,new(.62f,0,.51f));
            if(p.Kind==Site.Workshop)Prop(n,1095,new(.45f,0,.68f));
        }
        int id=p.Model;
        if(!ready){
            if(p.Kind==Site.Tree)id=1341;
            if(p.Kind==Site.Ore)id=11360;
            if(p.Kind==Site.Herb)id=8132;
            if(p.Kind==Site.Beacon){id=11018;Light(n,new(0,1,0));}
        }
        Prop(n,id,new(0,p.Plot?.044f:.008f,0),p.Kind==Site.Tower?(p.Team==0?135:-45):p.Kind==Site.Tree?p.Pos.X*90:0,p.Kind==Site.Drop?.6f:1);
    }
    public void Refresh()
    {
        Sight.Fill(Colors.Black);
        foreach(var p in b.Vision)Sight.SetPixel(p.X+64,p.Y+64,Colors.White);
        fog.Update(Sight);
        foreach(var a in actors.Keys.Where(x=>x.Dead>0||!b.Units.Contains(x)).ToArray()){actors[a].QueueFree();actors.Remove(a);}
        foreach(var p in places.Keys.Where(x=>!b.Sites.Contains(x)).ToArray()){places[p].node.QueueFree();places.Remove(p);}
        foreach(var p in b.Sites){
            bool ready=b.Tick>=p.Ready;
            if(places.TryGetValue(p,out var old)&&old.key!=(p.Built?1:0)+(ready?2:0)){old.node.QueueFree();places.Remove(p);}
            if(!places.ContainsKey(p))Model(p,ready);
            places[p].node.Visible=p.Kind==Site.Catch?ready&&b.CanSee(p.Pos):p.Team!=1&&p.Kind is not (Site.Drop or Site.Fire)||b.CanSee(p.Pos);
        }
    }
    public void DrawActors(float t,double seconds)
    {
        foreach(var (p,entry) in places){
            if(p.Kind==Site.Fire){entry.node.GetChild<MeshInstance3D>(0).Mesh=MeshOf("campfire",0,seconds);continue;}
            if(p.Kind!=Site.Catch||!entry.node.Visible)continue;
            var obj=entry.node.GetChild<MeshInstance3D>(0);
            obj.Mesh=MeshOf("npc"+p.Model,0,seconds);
            obj.Position=new Vector3(.27f*Mathf.Sin((float)seconds+p.Pos.X),.15f,.25f*Mathf.Cos((float)seconds));
            obj.Rotation=new(0,(float)seconds,0);
        }
        foreach(var a in b.Units){
            if(a.Dead>0)continue;
            bool visible=b.CanSee(a.At);
            if(!actors.TryGetValue(a,out var n)){
                if(!visible)continue;
                actors[a]=n=new MeshInstance3D();game.AddChild(n);
            }
            n.Visible=visible;if(!visible)continue;
            bool local=a==b.Player,walking=a.Walk.Moving;
            var (x,y)=a.Walk.InterpolatedPosition(t);
            var face=a.Face;
            if(local&&game.MovementLead>0){
                float progress=t+game.MovementLead;
                if(game.NewRoute||progress>=1){
                    (x,y)=a.Walk.PredictedPosition(progress-1);
                    if(a.Walk.NextStep is {} next)face=next;
                    walking=a.Walk.NextStep!=null;
                }else (x,y)=a.Walk.InterpolatedPosition(progress);
            }
            n.Position=new(x,.035f,y);
            if(face!=a.At)n.Rotation=new(0,Mathf.Atan2(face.X-a.At.X,face.Y-a.At.Y),0);
            int clip=walking?((local?a.Walk.Running:a.Walk.Striding)?2:1):b.Tick-a.Act<2?3:0;
            string key=a.Creep?(a.Team==0?"npc2214":"npc7418"):a.Team==2?a.Suit:a.Suit+"_"+(clip==3&&a.Tool!=0?a.Tool:a.Weapon);
            n.Mesh=MeshOf(key,clip,clip==3?(b.Tick-a.Act+t)*.6:seconds+a.Id*.095);
            if(a.Creep)n.Scale=Vector3.One*(a.Siege?.96f:.8f);
        }
    }
}
