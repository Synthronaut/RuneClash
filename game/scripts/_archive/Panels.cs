using System;
using System.Linq;
using Godot;
using RuneClash.Sim;
namespace RuneClash;
internal partial class BattleHud
{
    public string Verb(Place p){
        if(p.Kind==Site.Catch)return "Catch "+p.Name;
        if(p.Kind==Site.Chest)return "Pick lock  "+p.Name;
        if(p.Team==1)return p.Built?"Attack "+p.Name+"  "+p.Hp+" / "+p.Max:p.Name;
        if(p.Plot&&!p.Built)return "Build "+p.Name+"  /  "+p.Timber+" logs, "+p.Ore+" iron ore";
        if(p.Plot&&p.Hp<p.Max)return "Repair "+p.Name+"  /  1 log, 1 iron ore";
        return (p.Kind switch{Site.Tree=>"Chop down ",Site.Ore=>"Mine ",Site.Herb=>"Pick ",Site.Pool=>"Net ",Site.Drop=>"Take ",Site.Beacon=>p.Ready>b.Tick?"Extinguish ":"Light ",_=>"Use "})+p.Name;
    }
    void WorldHud()
    {
        Vector2 S(Vector3 v)=>Game.Screen(v);
        void Ring(TilePos p,Color color){
            var v=Valley.At(p)+Vector3.Up*.03f;
            var points=new[]{new Vector3(-.5f,0,-.5f),new(.5f,0,-.5f),new(.5f,0,.5f),new(-.5f,0,.5f),new(-.5f,0,-.5f)};
            if(!Game.Cam.IsPositionBehind(v))DrawPolyline(points.Select(q=>S(v+q)).ToArray(),color,1.7f);
        }
        void Health(Vector2 v,int hp,int max,int w=34){
            DrawRect(new(v.X-w/2,v.Y,w,5),Colors.Red);
            DrawRect(new(v.X-w/2,v.Y,w*Math.Clamp((float)hp/max,0,1),5),Colors.Lime);
        }
        Ring(b.Player.At,new Color(.3f,.98f,.95f,.8f));
        if(b.Player.Walk.Destination is {} dest)Ring(dest,gold);
        if(Game.Hover is TilePos pt&&Game.Started&&b.Field.Open(pt))Ring(pt,new Color(1,1,1,.45f));
        foreach(var p in b.Sites){
            if(!b.CanSee(p.Pos)||Game.Cam.IsPositionBehind(Valley.Center(p)))continue;
            Vector2 v=S(Valley.Center(p)+Vector3.Up*(p.Kind==Site.Standard?3:p.Kind==Site.Wall?.85f:1.6f));
            if(p.Plot&&!p.Built&&p.Team==0){
                Item(2347,v.X,v.Y,.62f);
                if(!Game.Started||p==Game.Hover)Text(p.Name,v.X,v.Y-24,yellow,true,true);
            }
            if(p.Kind==Site.Bank&&p.Team==0)Text("Bank",v.X,v.Y-15,yellow,true,true);
            if(p.Built&&(p.Hp<p.Max||p==Game.Hover))Health(v,p.Hp,p.Max,48);
            if(p.Kind==Site.Drop)Text("Loot",v.X,v.Y,yellow,true);
        }
        foreach(var a in b.Units){
            if(a.Dead!=0||!b.CanSee(a.At))continue;
            var pos=Game.World.Position(a);if(Game.Cam.IsPositionBehind(pos))continue;
            var v=S(pos+Vector3.Up*(a.Boss?3:a.Hero?1.76f:1.45f));
            if(a==b.Player&&b.Active>=3)Ui(4400+5-b.Active,v.X-12,v.Y-35,24,24);
            if(b.Tick-a.Hit<9||a==Game.Hover||a==b.Player.Target)Health(v,a.Hp,a.Max);
            if(a==Game.Hover||a==b.Hunt)Text(a.Name,v.X,v.Y-17,a.Team==1?Colors.OrangeRed:yellow,true,true);
            if(b.Tick-a.Hit<2){
                var q=S(pos+Vector3.Up*.83f);
                Ui(a.Damage==0?1358:1359,q.X-12,q.Y-12);Text(a.Damage.ToString(),q.X,q.Y-8,Colors.White,true,true);
            }
        }
        foreach(var shot in b.Shots){
            float t=Game.Progress;
            var p=Valley.At(shot.From).Lerp(Valley.At(shot.To),t)+Vector3.Up*(1+4*t*(1-t));
            if(!b.CanSee(new(Mathf.RoundToInt(p.X),Mathf.RoundToInt(p.Z)))||Game.Cam.IsPositionBehind(p))continue;
            var pos=S(p);Color c=shot.Kind==2?Colors.Cyan:shot.Kind==3?green:gold;
            DrawCircle(pos,6,new(c,.4f));DrawCircle(pos,3,c);
        }
        if(b.Player.Dead>0)Text("Returning to the guild chest in "+Math.Ceiling((b.Player.Dead-b.Tick)*.6)+"s",Size.X/2,80,yellow,true,true);
    }
    void Sidebar()
    {
        float x=X+26,y=Y+37;
        Ui(1031,x,y);Ui(1175,X,y);Ui(1176,x+190,y);Ui(1173,X,Y);Ui(1174,X,Y+298);
        int[] icons=[168,898,776,900,901,779,780],tabs=[0,5,7,1,4,2,3];
        string[] titles=["Combat (1)","Inventory (2)","Prayer (3)","Magic (4)","Equipment (5)","Skills (6)","Guild chest","Settlement","Craft"];
        for(int i=0;i<7;i++){
            int t=tabs[i];float sx=X+5+33*i;
            if(b.Tab==t)Ui(1028,sx-2,Y);
            Ui(icons[i],sx,Y);
            Button(new(sx,Y,33,36),titles[t],_=>b.Tab=t);
            int j=i;
            if(i==0&&b.Tab==6||i==2&&b.Tab==8)Ui(1028,sx-2,Y+298);
            if(i<3)Item(new[]{6199,2347,2351}[i],sx+16,Y+316,.89f);
            else if(i==3)Ui(1070,sx+4,Y+304);
            else if(i==4)Ui(169,sx+3,Y+303,28,28);
            else Text(i==5?(Game.Muted?"Off":"On"):"II",sx+16,Y+308,gold,true,true);
            Button(new(sx,Y+299,33,36),new[]{"Bank","Construction","Recipes",b.Player.Walk.Running?"Walk":"Run","Follow player","Toggle sound","Pause"}[j],_=>{
                switch(j){
                    case 0:b.Tab=6;b.Page=0;break;case 1:b.Tab=7;break;case 2:b.Tab=8;b.Filter=null;b.Page=0;break;
                    case 3:b.Player.Walk.Running=!b.Player.Walk.Running;break;case 4:Game.Center();break;
                    case 5:Game.Muted=!Game.Muted;break;case 6:if(Game.Started)Game.Paused=!Game.Paused;break;
                }
            });
        }
        void Title(string s)=>Text(s,x+95,y+10,gold,true,true);
        void Pages(int n){
            if(n==1)return;
            Btn(x+9,y+228,41,"<",()=>b.Page=(b.Page+n-1)%n);
            Btn(x+140,y+228,41,">",()=>b.Page=(b.Page+1)%n);
            Text((b.Page+1)+" / "+n,x+95,y+232,yellow,true);
        }
        switch(b.Tab){
            case 1:
                for(int i=0;i<28;i++){
                    int j=i,id=b.Bag[i];if(id==0)continue;
                    float cx=x+32+i%4*42,cy=y+23+i/4*36;
                    Item(id,cx,cy);
                    if(Battle.Stack(id))Text(b.Count(id).ToString(),cx-16,cy-16,yellow);
                    string verb=Battle.Weapon(id)?"Wield ":Battle.Suit(id)!=""?"Wear ":id is 315 or 333 or 385?"Eat ":id is 2434 or 6685?"Drink ":id==526?"Bury ":"Use ";
                    Button(new(cx-19,cy-16,39,33),verb+names[id]+(b.Home?"  /  Right-click to bank":""),right=>{if(!Game.Started||Game.Paused)return;if(right)b.Deposit(j);else b.Use(j);});
                }
                break;
            case 0:
                Title(names[b.Player.Weapon]);
                Text("Combat Lvl: "+b.Combat,x+95,y+29,Colors.White,true);
                var styles=b.Player.Style switch{1=>new[]{"Accurate","Rapid","Longrange"},2=>new[]{"Bash","Defensive","Spell"},_=>new[]{"Chop","Slash","Block"}};
                for(int i=0;i<3;i++){
                    int j=i;float xx=x+12+i%2*85,yy=y+55+i/2*56;
                    Ui(b.Stance==i?654:653,xx,yy,80,52);Item(b.Player.Weapon,xx+40,yy+17,.75f);
                    Text(styles[i],xx+40,yy+30,gold,true);Button(new(xx,yy,80,52),styles[i],_=>b.Stance=j);
                }
                Btn(x+13,y+170,164,"Auto Retaliate ("+(b.Retaliate?"On":"Off")+")",()=>b.Retaliate=!b.Retaliate,b.Retaliate);
                Ui(657,x+20,y+207);DrawRect(new(x+24,y+211,142*b.Spec/100,18),new Color(b.Armed?"4a9c1b":"267220"));
                Text("Special Attack: "+b.Spec+"%",x+95,y+212,b.Armed?yellow:Colors.White,true,true);
                Button(new(x+20,y+207,150,26),"Toggle special attack",_=>b.Special());
                break;
            case 2:
                Title("Prayer");
                for(int i=0;i<6;i++){
                    int j=i;float cx=x+23+i%3*56,cy=y+46+i/3*67;
                    if(b.Active==i)DrawCircle(new(cx+15,cy+15),20,gold);
                    Ui(new[]{115,116,117,127,128,129}[j],cx,cy);
                    int lvl=Battle.PrayerLevels[i];Text("Lvl "+lvl,cx+15,cy+33,b.Levels[4]>=lvl?yellow:Colors.LightGray,true);
                    Button(new(cx,cy,32,33),new[]{"Thick Skin","Burst of Strength","Clarity of Thought","Protect from Magic","Protect from Missiles","Protect from Melee"}[i],_=>b.Prayer(j));
                }
                Text("Prayer  "+b.Pray+" / "+b.Levels[4],x+95,y+209,yellow,true,true);break;
            case 3:
                Title("Spellbook");
                for(int i=0;i<3;i++){
                    int j=i;float cy=y+40+60*i;
                    Ui(new[]{17,320,38}[i],x+14,cy,26,26);Btn(x+48,cy,130,new[]{"Water Strike","Snare","Water Blast"}[i],()=>{
                        if(b.Player.Weapon!=1381){b.Note("Equip your staff first.");return;}b.Spell=j;
                    },b.Spell==j&&b.Player.Style==2);
                    Text(i==0?"1 water rune":"1 death rune",x+111,cy+26,yellow,true);
                }
                Text("Select spell, then attack",x+95,y+226,Colors.White,true);break;
            case 4:
                Title("Worn equipment");Item(Battle.Outfit(b.Player.Suit),x+95,y+72,1.4f);
                Item(b.Player.Weapon,x+39,y+93);Item(4041,x+151,y+93);
                Text(names[Battle.Outfit(b.Player.Suit)],x+95,y+133,yellow,true,true);
                Text(names[b.Player.Weapon],x+95,y+155,Colors.White,true);
                Text(b.Bound==b.Player.Weapon?"Weapon protected":"Tier "+Battle.Tier(b.Player.Suit),x+95,y+179,gold,true);
                Btn(x+17,y+214,156,"Switch in inventory",()=>b.Tab=1);break;
            case 5:
                for(int i=0;i<23;i++){
                    int j=i;float cx=x+4+61*(i%3),cy=y+5+31*(i/3);
                    Ui(293,cx,cy,61,31);Ui(i<21?197+i:i==21?220:221,cx+3,cy+3,24,24);
                    Text(b.Levels[i].ToString(),cx+32,cy+7,yellow,false,true);
                    Button(new(cx,cy,60,30),Battle.Skills[i]+"  "+b.Xp[i]+" / 10000 xp",_=>{
                        if(b.Count(2528)>0){b.Gain(j,1500);b.Bag[Array.IndexOf(b.Bag,2528)]=0;}
                    });
                }break;
            case 6:
                Title("Guild chest");
                var supplies=b.Banks[0].Where(k=>k.Value>0).ToArray();
                int pages=Math.Max(1,(supplies.Length+15)/16);b.Page%=pages;
                int k=0;
                foreach(var (id,n) in supplies.Skip(b.Page*16).Take(16)){
                    float cx=x+32+k%4*42,cy=y+53+k/4*37;k++;
                    Item(id,cx,cy);Text(n.ToString(),cx-15,cy-15,yellow);
                    Button(new(cx-17,cy-16,36,32),"Withdraw "+names[id],_=>{if(Game.Started)b.Withdraw(id);});
                }
                Btn(x+15,y+186,160,"Take basic tools",()=>{if(Game.Started)b.Craft(Battle.Recipes[0]);});
                Text("Right-click bag items to bank",x+95,y+211,Colors.White,true);Pages(pages);break;
            case 7:
                Title("Settlement");int row=0;
                foreach(var plot in b.Sites.Where(p=>p.Plot&&p.Team==0)){
                    Btn(x+10,y+31+24*row++,170,plot.Name+(plot.Built?"  "+plot.Hp:"  +"),()=>{if(Game.Started)b.Order(plot);},plot.Built,Verb(plot),24);
                }
                Text("Standard "+b.Standards[0].Hp+" / "+b.Standards[0].Max,x+95,y+230,yellow,true);
                break;
            case 8:
                Title(b.Filter?.ToString()??"Recipes");
                var recipes=Battle.Recipes.Where(r=>b.Filter==null||r.Station==b.Filter).ToArray();
                int count=Math.Max(1,(recipes.Length+5)/6);b.Page%=count;
                int m=0;
                foreach(var r in recipes.Skip(b.Page*6).Take(6)){
                    string cost=string.Join(", ",Enumerable.Range(0,r.Cost.Length/2).Select(i=>r.Cost[2*i+1]+" "+names[r.Cost[2*i]]));
                    Btn(x+10,y+34+m++*31,170,r.Label,()=>{if(Game.Started)b.Craft(r);},false,r.Station+"  "+cost,30);
                }
                Pages(count);break;
        }
    }
}
