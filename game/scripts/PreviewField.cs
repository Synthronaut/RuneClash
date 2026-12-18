using Godot;
using System;
using System.Collections.Generic;
using RuneClash.Sim;

namespace RuneClash;

internal sealed class PreviewField
{
    private readonly Dictionary<int,CacheMesh> _objects = new();
    private readonly Node3D _parent;
    private readonly Field _field;
    public readonly List<(TilePos tile, int id)> Objects = new();

    private static float LaneDistance(Vector2 p)
    {
        float dist = float.MaxValue;
        foreach (var lane in MapLayout.Lanes)
        {
            for(int i=1;i<lane.Length;i++)
            {
                var start = new Vector2(lane[i-1].X,lane[i-1].Y);
                var end = new Vector2(lane[i].X,lane[i].Y);
                var line = end-start;
                float t = Math.Clamp((p-start).Dot(line)/line.LengthSquared(),0,1);
                dist = Math.Min(dist,p.DistanceTo(start+line*t));
            }
        }
        return dist;
    }
    public PreviewField(Node3D parent, Field field)
    {
        _parent=parent;
        _field=field;
        Ground();
        Place(1276,-3,-2,2,2);
        Place(10820,3,-4,3,3);
        Place(10822,-8,2,3,3);
        Place(10834,7,3,2,2);
        Place(11364,3,1);
        Place(11360,4,1);
        Place(11364,4,2);
        Place(2097,-1,-3);
        Place(24009,0,-6,2,3);
        Place(10583,-6,-2);
        Place(10583,-7,-2);
        foreach (var b in MapLayout.Bases)
        {
            Place(24009,b.X+1,b.Y+1,2,3);
            Place(2097,b.X,b.Y+2);
            Place(10583,b.X-1,b.Y-2);
        }
        var random=new Random(241);
        for(int i=0;i<370;i++)
        {
            var p=new TilePos(random.Next(-83,84),random.Next(-83,84));
            if(!MapLayout.Inside(p)||p.Chebyshev(default)<9||
                LaneDistance(new Vector2(p.X,p.Y))<4)continue;
            int id=new[]{1276,1276,10820,10822,11364,11360}[random.Next(6)];
            int size=id==1276?2:id==10820||id==10822?3:1;
            Place(id,p.X,p.Y,size,size);
        }
    }
    private void Place(int id,int x,int y,int width=1,int depth=1)
    {
        for(int dx=0;dx<width;dx++)
            for(int dy=0;dy<depth;dy++)
                if(!_field.Open(new TilePos(x+dx,y+dy)))return;
        for(int dx=0;dx<width;dx++)
            for(int dy=0;dy<depth;dy++)
                _field.Block(new TilePos(x+dx,y+dy));
        if(!_objects.TryGetValue(id,out var source))_objects[id]=source=new CacheMesh("obj"+id);
        _parent.AddChild(new MeshInstance3D{
            Mesh=source.Pose(),Position=new Vector3(x+(width-1)*.5f,0,y+(depth-1)*.5f),
            VisibilityRangeEnd=62
        });
        Objects.Add((new TilePos(x,y),id));
    }

    private void Ground()
    {
        var mesh=new SurfaceTool();
        mesh.Begin(Mesh.PrimitiveType.Triangles);
        var noise=new FastNoiseLite { Seed=241, Frequency=.21f };
        var colors=new Dictionary<Vector2,Color>();
        void Corner(float x,float z)
        {
            Vector2 p=new(x,z);
            if(!colors.TryGetValue(p,out var color))
            {
                float variation=noise.GetNoise2D(x,z);
                float lane=Mathf.SmoothStep(.65f,2.35f,LaneDistance(p)+variation*.64f);
                color=new Color(lane,variation*.5f+.5f,0);
                colors.Add(p,color);
            }
            mesh.SetColor(color);
            mesh.SetUV(p/2.7f);
            mesh.SetNormal(Vector3.Up);
            mesh.AddVertex(new Vector3(x,0,z));
        }
        for(int z=-84;z<=84;z++)for(int x=-84;x<=84;x++)
        {
            if(!MapLayout.Inside(new TilePos(x,z)))continue;
            Corner(x-.5f,z-.5f);Corner(x+.5f,z-.5f);Corner(x+.5f,z+.5f);
            Corner(x-.5f,z-.5f);Corner(x+.5f,z+.5f);Corner(x-.5f,z+.5f);
        }
        mesh.Index();
        var mat=new ShaderMaterial { Shader=new Shader { Code="""
            shader_type spatial;
            uniform sampler2D turf : source_color, repeat_enable, filter_linear_mipmap_anisotropic;
            void fragment(){
                vec3 grass = texture(turf,UV).rgb;
                float grit = dot(grass,vec3(.3,.58,.12));
                vec3 path = vec3(.28,.207,.137) * (.60+grit*2.2);
                ALBEDO = mix(path,grass, COLOR.r) * (.52+COLOR.g*.68);
                if (OUTPUT_IS_SRGB) {
                    ALBEDO = mix(vec3(.422,.325,.201)*(.6+grit), grass, COLOR.r) * (.45+COLOR.g*.51);
                }
                ROUGHNESS = .92;
            }
            """ } };
        mat.SetShaderParameter("turf",GD.Load<Texture2D>("res://assets/preview/tex129.png"));
        _parent.AddChild(new MeshInstance3D{Mesh=mesh.Commit(),MaterialOverride=mat,
            CastShadow=GeometryInstance3D.ShadowCastingSetting.Off});
    }
}
