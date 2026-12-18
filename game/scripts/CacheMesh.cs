using Godot;
using System;
using System.Collections.Generic;
using System.Text.Json;

namespace RuneClash;

// Indexed legacy cache poses, resolved by cachelab/export-preview.mjs.
// Geometry and materials are shared across scenery instances and animation loops.
internal sealed class CacheMesh
{
    private record Surface(int tex, int[] indices, int[] colors, float[] uv);
    private record Clip(int[] ms, int[][] points);
    private record Data(string[] names, int[] ids, Surface[] surfaces, Clip[] poses);
    private readonly Data _data;
    private readonly Dictionary<(int,int), ArrayMesh> _frames = new();
    private readonly Dictionary<int, StandardMaterial3D> _materials = new();
    public string[] Names => _data.names;

    public CacheMesh(string file)
    {
        var content = FileAccess.GetFileAsString($"res://assets/preview/{file}.json");
        _data = JsonSerializer.Deserialize<Data>(content) ?? throw new InvalidOperationException(file);
    }

    private StandardMaterial3D Material(int id)
    {
        if (_materials.TryGetValue(id, out var cached)) return cached;
        var material = new StandardMaterial3D {
            CullMode = BaseMaterial3D.CullModeEnum.Disabled,
            VertexColorUseAsAlbedo = true,
            Roughness = .93f,
            TextureFilter = BaseMaterial3D.TextureFilterEnum.LinearWithMipmapsAnisotropic
        };
        if (id >= 0)
        {
            material.AlbedoTexture = GD.Load<Texture2D>($"res://assets/preview/tex{id}.png");
            material.Transparency = BaseMaterial3D.TransparencyEnum.AlphaScissor;
            material.AlphaScissorThreshold = .38f;
            if (id == 40)
            {
                material.EmissionEnabled = true;
                material.EmissionTexture = material.AlbedoTexture;
                material.Emission = new Color(.48f,.32f,.19f);
            }
        }
        return _materials[id] = material;
    }

    private static Color Palette(int packed)
    {
        float hue = ((packed >> 10) + .5f) / 64;
        float saturation = (((packed >> 7) & 7) + .5f) / 8;
        float light = (packed & 127) / 128f;
        float amplitude = saturation * Math.Min(light,1-light);
        float Channel(int n)
        {
            float k = (n + hue*12) % 12;
            float srgb = light - amplitude * Math.Clamp(Math.Min(k-3,9-k),-1,1);
            return MathF.Pow(Math.Clamp(srgb,0,1),.8f);
        }
        var color = new Color(Channel(0),Channel(8),Channel(4));
        return RenderingServer.GetCurrentRenderingMethod()=="gl_compatibility" ? color : color.SrgbToLinear();
    }

    public ArrayMesh Pose(int clip = 0, double time = 0)
    {
        var c = _data.poses[clip];
        int cycle = 0;
        foreach (int length in c.ms) cycle += length;
        double cursor = time * 1000 % cycle;
        int i = 0;
        while (i+1<c.ms.Length && cursor>=c.ms[i]) cursor -= c.ms[i++];
        if (_materials.TryGetValue(40,out var cape)) cape.Uv1Offset = new Vector3(0,(float)(time*.34%1),0);
        if (_frames.TryGetValue((clip,i),out var mesh)) return mesh;
        mesh = new ArrayMesh();
        var xyz = c.points[i];
        Vector3 Point(int j) => new Vector3(xyz[j*3],xyz[j*3+1],xyz[j*3+2])/128;
        foreach(var s in _data.surfaces)
        {
            int count = s.indices.Length;
            var vertices = new Vector3[count];
            var normals = new Vector3[count];
            var colors = new Color[count];
            var uv = new Vector2[count];
            for(int k=0;k<count;k+=3)
            {
                var a=Point(s.indices[k]); var b=Point(s.indices[k+1]); var d=Point(s.indices[k+2]);
                var normal = (b-a).Cross(d-a).Normalized();
                var color = s.tex<0 ? Palette(s.colors[k/3]) : Colors.White;
                for(int j=0;j<3;j++)
                {
                    int dst=k+j, src=k+2-j;
                    vertices[dst]=Point(s.indices[src]);
                    normals[dst]=normal;
                    colors[dst]=color;
                    if(s.tex>=0)uv[dst]=new Vector2(s.uv[src*2],s.uv[src*2+1]);
                }
            }
            var arrays=new Godot.Collections.Array();
            arrays.Resize((int)Mesh.ArrayType.Max);
            arrays[(int)Mesh.ArrayType.Vertex]=vertices;
            arrays[(int)Mesh.ArrayType.Normal]=normals;
            arrays[(int)Mesh.ArrayType.Color]=colors;
            arrays[(int)Mesh.ArrayType.TexUV]=uv;
            mesh.AddSurfaceFromArrays(Mesh.PrimitiveType.Triangles,arrays);
            mesh.SurfaceSetMaterial(mesh.GetSurfaceCount()-1,Material(s.tex));
        }
        return _frames[(clip,i)]=mesh;
    }
}
