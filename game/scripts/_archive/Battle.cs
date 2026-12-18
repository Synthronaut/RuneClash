using System;
using System.Collections.Generic;
using System.Linq;
namespace RuneClash.Sim;

internal enum Site { Standard,Bank,Forge,Kitchen,Altar,Tower,Wall,Workshop,Farm,Tree,Ore,Pool,Herb,Beacon,Drop,Genie,Chest,Catch,Fire }
internal class Place
{
    public Site Kind;
    public TilePos Pos;
    public int Team, Model, Hp, Max, Timber, Ore, Width, Depth, Ready,Owner=-1,FireLevel;
    public string Name="";
    public List<int> Loot=new();
    public bool Built=>Max>0&&Hp>0;
    public bool Plot=>Kind>=Site.Forge&&Kind<=Site.Farm;
    public int Gap(TilePos p)=>Math.Max(Math.Max(Pos.X-p.X,p.X-Pos.X-Width+1),Math.Max(Pos.Y-p.Y,p.Y-Pos.Y-Depth+1));
}
internal class Pawn
{
    public Walker Walk;
    public TilePos At=>Walk.Tile;
    public TilePos Home;
    public string Name, Suit;
    public int Team,Id,Weapon,Hp,Max,Dead,Next,Hit=-20,Damage,Act=-20,Tool,Route,Waypoint,Freeze,Guard;
    public bool Creep,Siege,Hero,Boss,Worker;
    public object? Target;
    public TilePos Face;
    public int Style=>Weapon==861?1:Weapon==1381?2:0;
    public int Range=>Siege?6:Style>0?7:Boss?5:1;
    public Pawn(Field f,string name,int team,TilePos home,int hp,int id,string suit,int weapon)
    {
        Name=name;Team=team;Home=home;Hp=Max=hp;Id=id;Suit=suit;Weapon=weapon;
        Walk=new(f,home); Face=new(home.X,home.Y+1);
    }
}
internal record Kit(string Name,string Suit,int Weapon,int[] Skills,int[] Gear);
internal record Recipe(string Label,Site Station,int Skill,int Product,int Qty,params int[] Cost);
internal partial class Battle
{
    public static readonly string[] Skills={"Attack","Strength","Defence","Ranged","Prayer","Magic","Hitpoints","Agility","Herblore","Thieving","Crafting","Fletching","Mining","Smithing","Fishing","Cooking","Firemaking","Woodcutting","Runecraft","Slayer","Farming","Hunter","Construction"};
    public static readonly string[] Teams={"Saradomin","Zamorak"};
    public static readonly Kit[] Kits={
        new("Pioneer","black",1327,[22,12,13,17,16],[2347,1359,1275,590,1511,1511,440,440,861,882]),
        new("Vanguard","black",1327,[0,1,2,4,19],[2347,1359,1275,861,882,2434,526,385,385]),
        new("Ranger","range",861,[3,11,17,7,21],[1359,946,882,1327,2347,1275,590,2434]),
        new("Mystic","mystic",1381,[5,18,4,10,8],[556,555,560,554,1327,1275,2347,1359,2434]),
        new("Provisioner","range",861,[14,15,8,20,16],[303,590,317,317,1511,1511,2347,1359,1275,882]),
        new("Chaplain","mystic",1381,[4,5,2,19,18],[555,556,560,554,526,526,526,1359,1275,2347,2434])
    };
    public static readonly Recipe[] Recipes={
        new("Basic tools",Site.Bank,22,-1,1),
        new("Cook shrimps",Site.Kitchen,15,315,4,317,1),
        new("Cook trout",Site.Kitchen,15,333,3,317,2),
        new("Smelt iron",Site.Forge,13,2351,2,440,2),
        new("Forge arrows",Site.Forge,11,882,45,1511,1,440,1),
        new("Make shortbow",Site.Workshop,11,861,1,1511,2),
        new("Make staff",Site.Workshop,10,1381,1,1511,1,440,1),
        new("Make mind runes",Site.Altar,18,558,40,440,1),
        new("Make water runes",Site.Altar,18,555,50,440,1),
        new("Make death runes",Site.Altar,18,560,20,451,1),
        new("Prayer potion",Site.Farm,8,2434,2,249,2),
        new("Brew (81 Herblore)",Site.Farm,8,6685,2,249,3,1513,1),
        new("Adamant set",Site.Forge,13,1123,1,2351,2,440,2),
        new("Adamant scimitar",Site.Forge,13,1331,1,2351,2),
        new("Rune set",Site.Forge,13,1127,1,451,3,2351,2),
        new("Rune scimitar",Site.Forge,13,1333,1,451,2),
        new("Bind held weapon",Site.Workshop,10,-2,1,1511,3,440,2)
    };
    public readonly Field Field=new();
    public readonly List<Place> Sites=new();
    public readonly List<Pawn> Units=new();
    public readonly List<(TilePos Pos,int Model)> Cover=new();
    public readonly List<(TilePos From,TilePos To,int Kind,int Tick)> Shots=new();
    public readonly Place[] Standards=new Place[2];
    public readonly Dictionary<int,int>[] Banks={new(),new()};
    public readonly int[] Kills=new int[2],Bag=new int[28],Levels=new int[23],Xp=new int[23];
    public readonly Dictionary<int,int> Stacks=new();
    public readonly List<(string Channel,string Message)> Log=new();
    public readonly HashSet<TilePos> Vision=new();
    public readonly Random Rng=new(2746);
    public Pawn Player=>Units[0];
    public int Tick,Winner=-1,Tab=1,Pray,Active=-1,Quick=0,Spec=100,Spell=15,Stance,Bound,EatAt,Energy=100;
    public bool Armed,Retaliate=true;
    public int NextId;
    public Action<int>? Sound;
    public Pawn? Hunt;
    public void Note(string text,string channel="Events")
    {
        Log.Add((channel,text)); if(Log.Count>180)Log.RemoveAt(0);
    }
    public static TilePos Plus(TilePos p,int x,int y)=>new(p.X+x,p.Y+y);
    public static TilePos Local(int team,int x,int y)=>Plus(MapLayout.Bases[team],team==0?x:-x,team==0?y:-y);
    public static TilePos Flip(TilePos p)=>new(-p.X,-p.Y);
    public static bool Weapon(int id)=>id is 1327 or 1331 or 1333 or 4587 or 4151 or 861 or 1381 or 4718;
    public static bool Tool(int id)=>id is 2347 or 1359 or 1275 or 590 or 946 or 303;
    public static bool Stack(int id)=>id is 557 or 21880 or 882 or 556 or 555 or 554 or 558 or 560 or 565;
    public static int Outfit(string s)=>s switch{"addy"=>1123,"rune"=>1127,"mystic"=>4091,"range"=>2503,"dharok"=>4720,"armadyl"=>11828,_=>1125};
    public static string Suit(int id)=>id switch{1123=>"addy",1127=>"rune",4091=>"mystic",2503=>"range",4720=>"dharok",11828=>"armadyl",1125=>"black",_=>""};
    public static int Tier(string s)=>s switch{"addy"=>2,"rune"=>3,"armadyl" or "dharok"=>4,_=>1};
    public bool Home=>Player.At.Chebyshev(MapLayout.Bases[0])<=11;
    public bool CanSee(TilePos p)=>Vision.Contains(p);
    public int Combat=>(10*(Levels[2]+Levels[6]+Levels[4]/2)+13*Math.Max(Levels[0]+Levels[1],Math.Max(Levels[3]*3/2,Levels[5]*3/2)))/40;
    public void Gain(int skill,int n)
    {
        int old=Levels[skill];if(old==99)return;
        Xp[skill]=Math.Min(10000,Xp[skill]+n);
        int lvl=Levels[skill]=Math.Max(old,Math.Min(99,1+(int)Math.Sqrt(Xp[skill]*.9704)));
        if(lvl==old)return;
        if(skill==6){Player.Max=lvl;Player.Hp+=lvl-old;}
        if(skill==4)Pray+=lvl-old;
        if(lvl>=99||lvl/10>old/10||lvl-old>=4)Note(Skills[skill]+" is now level "+lvl+".");
    }
    public Battle(int kit=0)
    {
        Generate();
        StartKit(kit);
        for(int i=0;i<10;i++){
            int team=i/5,j=i%5;
            var spawn=Local(team,new[]{2,-1,4,0,-3}[j],new[]{1,-2,2,3,2}[j]);
            var a=Spawn(i==0?"You":new[]{"","Bran","Wren","Iona","Ned","Silas","Rowan","Edwin","Mae","Finn"}[i],team,spawn,i==0?10:14,team==0?new[]{"black","mystic","range","addy","black"}[j]:"white",new[]{1327,1381,861,1327,1327}[j]);
            a.Hero=true;a.Worker=j==4;a.Route=new[]{1,0,2,1,1}[j];
        }
        Player.Suit=Kits[kit].Suit;Player.Weapon=Kits[kit].Weapon;
        SeedWilds();
        UpdateVision();
    }
    public void StartKit(int index)
    {
        var k=Kits[index];
        Array.Clear(Bag);Stacks.Clear();Array.Fill(Levels,1);
        Levels[6]=10;
        for(int i=0;i<5;i++)Levels[k.Skills[i]]=i==0?25:15;
        Levels[4]=k.Skills[0]==4?43:Levels[4];
        for(int i=0;i<23;i++)Xp[i]=(int)Math.Ceiling(Math.Pow(Levels[i]-1,2)/.9704);
        Pray=Levels[4];Quick=Levels[4]>=43?5:0;
        BankOpen=false;Selected=-1;Spell=15;Active=-1;
        foreach(int id in k.Gear)Give(id,Stack(id)?60:1);
        if(k.Weapon==1381){Give(558,60);Give(557,60);}
        for(int i=0;i<5;i++)Give(333);
        if(Units.Count>0){Player.Suit=k.Suit;Player.Weapon=k.Weapon;}
    }
    private Place AddSite(Site kind,string name,TilePos p,int model,int team=-1,int w=1,int d=1,int hp=0,int wood=0,int ore=0)
    {
        var o=new Place{Kind=kind,Name=name,Pos=p,Team=team,Model=model,Max=hp,Hp=wood+ore==0?hp:0,Width=w,Depth=d,Timber=wood,Ore=ore};
        Sites.Add(o);
        if(kind is not (Site.Genie or Site.Drop or Site.Catch or Site.Fire))
            for(int x=0;x<w;x++)for(int y=0;y<d;y++)Field.Block(Plus(p,x,y));
        return o;
    }
    private Pawn Spawn(string name,int team,TilePos p,int hp,string suit,int weapon=0)
    {
        if(!Field.Open(p))p=Closest(p,p,5);
        var a=new Pawn(Field,name,team,p,hp,NextId++,suit,weapon);
        Units.Add(a);return a;
    }
    private TilePos Closest(TilePos p,TilePos from,int limit=3)
    {
        var best=from;int score=int.MaxValue;
        for(int dx=-limit;dx<=limit;dx++)for(int dy=-limit;dy<=limit;dy++){
            var q=Plus(p,dx,dy);int cost=q.Chebyshev(p)*1000+q.Chebyshev(from);
            if(cost<score&&Field.Open(q)){score=cost;best=q;}
        }
        return best;
    }
    private void Generate()
    {
        for(int x=-55;x<=55;x++)for(int y=-51;y<=51;y++){
            var p=new TilePos(x,y);
            if(MapLayout.River(p)&&!MapLayout.Crossing(p))Field.Block(p);
        }
        for(int t=0;t<2;t++){
            TilePos L(int x,int y)=>Local(t,x,y);
            Standards[t]=AddSite(Site.Standard,Teams[t]+" standard",L(0,0),4902+t,t,1,1,320);
            AddSite(Site.Bank,"Guild chest",L(-2,0),4483,t);
            void Plot(Site k,string name,int x,int y,int model,int w,int d,int hp,int wood,int ore){
                AddSite(k,name,L(x,y),model,t,w,d,hp,wood,ore);
            }
            Plot(Site.Forge,"Forge",1,-5,24009,3,3,105,3,2);
            Plot(Site.Workshop,"Workshop",-5,-3,609,2,2,85,4,1);
            Plot(Site.Kitchen,"Kitchen",-5,1,114,2,2,90,3,1);
            Plot(Site.Altar,"Altar",-2,5,409,2,2,95,2,3);
            Plot(Site.Farm,"Herb garden",3,5,8135,2,2,78,3,1);
            Plot(Site.Tower,"Catapult",6,-3,4382-t,3,3,125,6,4);
            Plot(Site.Wall,"North barricade",-2,-8,4421,5,1,150,5,2);
            Plot(Site.Wall,"East barricade",10,1,4421,1,5,150,5,2);
            foreach(var (x,y) in new[]{(-7,-4),(-6,4),(0,8),(7,6),(5,-8),(11,-7),(-4,-11)})
                AddSite(Site.Tree,"Tree",L(x,y),1276,-1,2,2);
            foreach(var (x,y) in new[]{(6,2),(7,3),(7,2),(4,-7),(-3,4),(-4,5),(-7,0)})
                AddSite(Site.Ore,"Iron rocks",L(x,y),11364);
            foreach(var (x,y,model) in new[]{(-1,0,362),(-3,0,366),(-3,-1,362),(-3,1,309),(1,0,724),(0,1,724),(-7,2,307),(3,-1,1173),(-6,-6,1192),(-6,6,1193),(5,4,1189),(4,4,1189)})
                Cover.Add((L(x,y),model));
            foreach(var (id,n) in new[]{(1511,4),(440,2),(1327,6),(1125,6),(861,2),(1381,2),(333,25),(882,200),(554,120),(557,120),(556,120),(565,40),(21880,25),(555,120),(558,80),(560,40),(2434,4)})Banks[t][id]=n;
        }
        foreach(int side in new[]{1,-1}){
            TilePos L(int x,int y)=>new(side*x,side*y);
            foreach(var (x,y) in new[]{(-15,-2),(-31,-18),(-3,21),(15,28),(29,44),(-45,-34)}){
                AddSite(Site.Ore,"Runite rocks",L(x,y),11376);
                AddSite(Site.Tree,"Magic tree",L(x+2,y-2),10834,-1,2,2);
                AddSite(Site.Herb,"Wild herbs",L(x-2,y+1),8135);
            }
            foreach(var (x,y) in new[]{(-7,1),(-30,-23),(23,30)})AddSite(Site.Beacon,"Beacon",L(x,y),11017);
            foreach(int x in new[]{-40,-21,-11,8,19,27})AddSite(Site.Pool,"Fishing spot",L(x,x+4),42);
            foreach(var (x,y) in new[]{(-30,20),(-23,35),(-35,0),(-15,17),(-10,36)})
                AddSite(Site.Chest,"Supply chest",L(x+1,y),375);
            foreach(var (x,y) in new[]{(-38,27),(-35,34),(-24,29),(-20,4),(-19,32),(-2,33),(-12,-28)})
                AddSite(Site.Catch,"Butterfly",L(x,y),234);
            foreach(var (x,y) in new[]{(-21,13),(-31,-19),(-3,23),(-42,-8),(-12,3)})
                AddSite(Site.Catch,"Gourmet impling",L(x,y),1637);
        }
        var rng=new Random(4312);
        for(int i=0;i<500;i++){
            var p=new TilePos(rng.Next(-51,51),rng.Next(-47,47));
            if(!Field.Open(p)||Math.Abs(p.X-p.Y)<8||MapLayout.Bases.Any(b=>p.Chebyshev(b)<13)||Sites.Any(o=>o.Gap(p)<3)||DistanceToLane(p.X,p.Y)<3.8)continue;
            if(i%5==0)AddSite(Site.Ore,"Iron rocks",p,11364);
            else{
                int id=new[]{1276,1276,10819,10820,10822}[rng.Next(5)],size=id is 10822 or 10820?3:2;
                AddSite(Site.Tree,id==10820?"Oak tree":id==10822?"Yew tree":id==10819?"Willow tree":"Tree",p,id,-1,size,size);
            }
        }
    }
    public static double DistanceToLane(float x,float y)
    {
        double min=1e6;
        foreach(var lane in MapLayout.Lanes)for(int i=1;i<lane.Length;i++){
            var a=lane[i-1];var b=lane[i];int dx=b.X-a.X,dy=b.Y-a.Y;
            float t=Math.Clamp(((x-a.X)*dx+(y-a.Y)*dy)/(dx*dx+dy*dy),0,1);
            min=Math.Min(min,Math.Pow(x-a.X-t*dx,2)+Math.Pow(y-a.Y-t*dy,2));
        }
        return Math.Sqrt(min);
    }
    private void SeedWilds()
    {
        foreach(var b in Sites.Where(p=>p.Kind==Site.Beacon)){
            var a=Spawn("Beacon warden",2,Plus(b.Pos,-1,0),26,"npc2090");
            b.Owner=-1;a.Guard=Sites.IndexOf(b)+1;
        }
        foreach(int sign in new[]{1,-1}){
            TilePos L(int x,int y)=>new(x*sign,y*sign);
            foreach(var (x,y) in new[]{(-15,-2),(-31,-18),(-3,21),(15,28),(29,44),(-45,-34)})
                Spawn("Blue dragon",2,L(x+1,y),54,"npc265");
            foreach(var (x,y) in new[]{(-30,20),(-41,18),(-23,35),(-35,0),(-15,17),(-10,36),(21,43),(-45,-15),(-18,-29)})
                Spawn("Goblin",2,L(x,y),9,"npc3028");
            Spawn("Giant spider",2,L(-29,13),18,"npc3017");
            Spawn("Lesser demon",2,L(-9,17),32,"npc2005");
        }
        Spawn("Moss giant",2,new(-11,5),65,"npc2090").Boss=true;
        Spawn("Black dragon",2,new(10,-6),98,"npc258").Boss=true;
    }
}
