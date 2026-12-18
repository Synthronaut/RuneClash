using Godot;
using System;
using System.Collections.Generic;
using System.Linq;
using System.Text.Json;
using RuneClash.Sim;
namespace RuneClash;

internal partial class BattleHud:Control
{
    public Settlement Game=null!;
    Battle b=>Game.B;
    const string Path="res://assets/preview/";
    readonly Dictionary<string,Texture2D> art=new();
    readonly Dictionary<int,string> names=JsonSerializer.Deserialize<Dictionary<int,string>>(FileAccess.GetFileAsString(Path+"items.json"))!;
    readonly byte[][] widths={FileAccess.GetFileAsBytes(Path+"font495.bin"),FileAccess.GetFileAsBytes(Path+"font496.bin")};
    readonly List<(Rect2 area,string label,Action<bool> fn)> buttons=new();
    readonly Color gold=new("ff981f"),yellow=new("ffff00"),ink=new("241e16"),green=new("72ff45");
    readonly string[] channels={"All","Team","Global","Events"};
    int channel,logOffset;
    bool typing;
    string input="";
    Vector2 Mouse=>GetLocalMousePosition();
    Vector2 MapCenter=>new(Size.X-82,83);
    float X=>Size.X-241;
    float Y=>Size.Y-335;
    ImageTexture? map;
    int last=-1;
    Texture2D Tex(string key)
    {
        if(!art.TryGetValue(key,out var texture))art[key]=texture=GD.Load<Texture2D>(Path+key+".png");
        return texture;
    }
    void Ui(int id,float x,float y,float w=0,float h=0){
        var tex=Tex("ui"+id);
        if(w==0)DrawTexture(tex,new(x,y));else DrawTextureRect(tex,new(x,y,w,h),false);
    }
    void Item(int id,float x,float y,float size=1){
        if(id!=0)DrawTextureRect(Tex("item"+id),new(x-18*size,y-16*size,36*size,32*size),false);
    }
    int Width(string text,bool bold=false)=>text.Sum(c=>widths[bold?1:0][Math.Min((int)c,255)]);
    void Text(string text,float x,float y,Color col,bool center=false,bool bold=false,bool shadow=true)
    {
        var atlas=Tex(bold?"ui496":"ui495");var font=widths[bold?1:0];
        if(center)x-=Width(text,bold)/2;
        x=Mathf.Round(x);y=Mathf.Round(y);
        foreach(char c in text){
            int i=c<=255?c:63;
            var src=new Rect2(i%16*16,i/16*16,16,16);
            if(shadow)DrawTextureRectRegion(atlas,new(x+1,y+1,16,16),src,Colors.Black);
            DrawTextureRectRegion(atlas,new(x,y,16,16),src,col);
            x+=font[i];
        }
    }
    void Button(Rect2 r,string label,Action<bool> action)
    {
        buttons.Add((r,label,action));
        if(r.HasPoint(Mouse))DrawRect(r,new Color(1,.92f,.6f,.115f));
    }
    void Btn(float x,float y,float w,string label,Action fn,bool on=false,string? hint=null,float h=25){
        Ui(on?294:293,x,y,w,h);
        Text(label,x+w/2,y+(h-16)/2,on?yellow:gold,true,true);
        Button(new(x,y,w,h),hint??label,_=>fn());
    }
    public bool OnMap(Vector2 p)=>p.DistanceTo(MapCenter)<77;
    public bool Over(Vector2 p)=>p.X>=X&&p.Y>=Y||p.X<519&&p.Y>Size.Y-165||OnMap(p)||buttons.Any(q=>q.area.HasPoint(p));
    public bool Click(Vector2 p,bool right)
    {
        var button=buttons.LastOrDefault(q=>q.area.HasPoint(p));
        if(button.fn==null)return false;
        button.fn(right);return true;
    }
    public bool Keys(InputEventKey key){
        if(key.Keycode is Key.Enter or Key.KpEnter){
            if(typing&&input.Length>0)b.Note("You: "+input,channel==2?"Global":"Team");
            typing=!typing;input="";logOffset=0;return true;
        }
        if(!typing)return false;
        if(key.Keycode==Key.Escape)typing=false;
        else if(key.Keycode==Key.Backspace&&input.Length>0)input=input[..^1];
        else if(key.Unicode>=32&&key.Unicode<256&&input.Length<66)input+=(char)key.Unicode;
        return true;
    }
    public void MapClick(Vector2 p,bool right){
        var v=(p-MapCenter)/1.07f;var tile=new TilePos(Mathf.RoundToInt(v.X),Mathf.RoundToInt(v.Y));
        if(right&&Game.Started&&!Game.Paused)b.Order(tile);else if(!right)Game.Pan(Valley.At(tile));
    }
    void MiniMap()
    {
        if(map==null||last!=b.Tick){
            var img=Image.CreateEmpty(149,149,false,Image.Format.Rgba8);
            Color earth=new("5f7937"),dirt=new("ae9767"),water=new("487ba6");
            for(int x=-74;x<=74;x++)for(int z=-74;z<=74;z++){
                if(x*x+z*z>74*74)continue;
                var p=new TilePos(Mathf.RoundToInt(x/1.07f),Mathf.RoundToInt(z/1.07f));
                Color c=Battle.DistanceToLane(p.X,p.Y)<2.4?dirt:earth;
                if(MapLayout.River(p))c=MapLayout.Crossing(p)?dirt:water;
                if(!MapLayout.Inside(p))c=new("151612");
                else if(!b.Field.Open(p)&&!MapLayout.River(p))c=new("324421");
                if(!b.CanSee(p))c=c.Darkened(.51f);
                img.SetPixel(x+74,z+74,c);
            }
            if(map==null)map=ImageTexture.CreateFromImage(img);else map.Update(img);last=b.Tick;
        }
        var m=MapCenter;
        DrawCircle(m,80,Colors.Black);DrawTexture(map,m-new Vector2(74,74));
        Vector2 To(TilePos p)=>m+new Vector2(p.X,p.Y)*1.07f;
        foreach(var p in b.Sites){
            if(p.Kind==Site.Standard)DrawCircle(To(p.Pos),4,p.Team==0?Colors.Cyan:Colors.OrangeRed);
            if(p.Kind==Site.Beacon||p.Kind==Site.Genie)DrawCircle(To(p.Pos),2,p.Ready>b.Tick?gold:Colors.LightGray);
        }
        foreach(var a in b.Units)if(a.Dead==0&&(b.CanSee(a.At)||a.Boss||a==b.Hunt))
            DrawCircle(To(a.At),a==b.Player||a.Boss?3:a.Hero?2:1.3f,a==b.Player?Colors.White:a.Team==0?green:a.Team==1?Colors.Red:a.Boss?Colors.Orchid:yellow);
        DrawRect(new(m+new Vector2(Game.Focus.X,Game.Focus.Z)*1.07f-new Vector2(8,5),new(16,10)),Colors.White,false);
        Ui(1177,Size.X-182,0);Ui(169,Size.X-181,2,39,39);
        Button(new(Size.X-182,0,42,42),"Face north and follow player",_=>Game.Center());
        void Orb(int i,int fill,int icon,int value,int max,string hint,Action fn){
            float x=Size.X-new[]{231,240,230,208}[i],y=16+i*36;
            Ui(1071,x,y);Ui(1059,x+27,y+4);
            float v=Math.Clamp((float)value/max,0,1),off=Mathf.Round(26*(1-v));
            if(v>0)DrawTextureRectRegion(Tex("ui"+fill),new(x+27,y+4+off,26,26-off),new(0,off,26,26-off));
            Ui(icon,x+27,y+4);
            Text(value.ToString(),x+14,y+9,v>.54f?green:v>.22f?yellow:Colors.Red,true,true);
            Button(new(x,y,57,34),hint,_=>fn());
        }
        Orb(0,1060,1067,Math.Max(0,b.Player.Hp),b.Player.Max,"Hitpoints",()=>b.Tab=5);
        Orb(1,1063,1068,b.Pray,b.Levels[4],"Toggle quick prayer",()=>b.Prayer(b.Active>=0?b.Active:b.Quick));
        Orb(2,1062,1070,b.Energy,100,"Toggle run",()=>b.Player.Walk.Running=!b.Player.Walk.Running);
        Orb(3,1607,1610,b.Spec,100,"Toggle special attack",b.Special);
    }
    void Chat()
    {
        float y=Size.Y-165;
        Ui(1017,0,y);Ui(1018,0,y+142);
        var log=b.Log.Where(x=>channel==0||channels[channel]==x.Channel).Reverse().Skip(logOffset).Take(8).Reverse();
        int i=0;
        foreach(var entry in log){
            var msg=entry.Message;
            while(Width(msg)>478)msg=msg[..^1];
            Text(msg,10,y+6+14*i++,entry.Channel=="Events"?ink:entry.Channel=="Team"?new("103970"):new("8c1923"),false,false,false);
        }
        DrawLine(new(9,y+119),new(505,y+119),new Color("7f7159"));
        Text((channel==2?"Global":"Team")+"  You: "+(typing?input+"*":"Press Enter to chat"),10,y+121,new("132485"),false,false,false);
        Button(new(0,y+120,510,20),"Chat  (local match)",_=>typing=true);
        for(int j=0;j<4;j++){
            int k=j;
            Ui(channel==j?3052:3051,j*65,y+142,65,23);Text(channels[j],j*65+32,y+145,Colors.White,true,true);
            Button(new(j*65,y+142,65,23),channels[j],_=>{channel=k;logOffset=0;});
        }
        Btn(494,y+8,17,"+",()=>logOffset=Math.Min(b.Log.Count-1,logOffset+3),false,"Older messages",20);
        Btn(494,y+94,17,"-",()=>logOffset=Math.Max(0,logOffset-3),false,"Recent messages",20);
        Text($"{b.Tick/100:00}:{b.Tick*6/10%60:00}     Saradomin  {b.Kills[0]}  -  {b.Kills[1]}  Zamorak",389,y+145,Colors.White,true,true);
    }
    void Draft(){
        float x=15,y=42;
        Ui(1031,x,y,217,312);
        DrawRect(new(x,y,217,312),new Color("352919"),false,3);
        DrawRect(new(x+3,y+3,211,306),new Color("8d7b5d"),false);
        Text("Choose a starting kit",x+108,y+12,gold,true,true);
        for(int j=0;j<6;j++){
            int k=j;var kit=Battle.Kits[j];
            Btn(x+13,y+37+j*31,191,kit.Name,()=>Game.Select(k),Game.Kit==k,"Preview "+kit.Name,30);
            Item(new[]{2347,1327,861,1381,333,2434}[j],x+36,y+52+j*31,.82f);
        }
        int l=0;var skills=Battle.Kits[Game.Kit].Skills;
        foreach(int i in skills){int dx=19+37*l++;Ui(i<21?197+i:i==21?220:221,x+dx,y+226,24,24);Text(b.Levels[i].ToString(),x+dx+12,y+248,yellow,true);Button(new(x+dx,y+226,30,36),Battle.Skills[i]+" "+b.Levels[i],_=>{});}
        Btn(x+13,y+268,191,"Enter battle",Game.Start,false,"Start the local 5v5 match",33);
    }
    public override void _Draw()
    {
        buttons.Clear();WorldHud();MiniMap();Sidebar();Chat();
        if(!Game.Started)Draft();
        if(Game.Paused||b.Winner>=0){
            buttons.Clear();
            DrawRect(new(0,0,Size.X,Size.Y),new Color(0,0,0,.42f));
            float x=Size.X/2-113,y=Size.Y/2-60;
            Ui(1031,x,y,226,120);
            Text(b.Winner<0?"Match paused":Battle.Teams[b.Winner]+" wins!",x+113,y+10,yellow,true,true);
            if(b.Winner<0)Btn(x+13,y+38,200,"Resume",()=>Game.Paused=false);
            Btn(x+13,y+74,200,"New match",()=>GetTree().ReloadCurrentScene());
        }
        string? hint=buttons.LastOrDefault(q=>q.area.HasPoint(Mouse)).label;
        if(hint==null&&Game.Started)hint=Game.Hover switch{
            Pawn a=>(a.Team==0?"Ally ":"Attack ")+a.Name+"  ("+a.Hp+"/"+a.Max+")",
            Place p=>Verb(p),TilePos=>"Walk here",_=>""};
        Text(hint??"RuneClash",11,9,Colors.White,false,true);
    }
}
