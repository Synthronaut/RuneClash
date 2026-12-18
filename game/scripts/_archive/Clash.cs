using System;
using System.Linq;
using System.Collections.Generic;
namespace RuneClash.Sim;

internal partial class Battle
{
    void UpdateVision()
    {
        Vision.Clear();
        void Reveal(TilePos p,int radius)
        {
            for(int x=-radius;x<=radius;x++)for(int y=-radius;y<=radius;y++)
                if(x*x+y*y<=radius*radius)Vision.Add(Plus(p,x,y));
        }
        Reveal(MapLayout.Bases[0],14);
        foreach(var a in Units)if(a.Team==0&&a.Dead==0)Reveal(a.At,a.Creep?5:10);
        foreach(var p in Sites)if(p.Owner==0&&p.Ready>Tick)Reveal(p.Pos,17);
    }
    void Kill(Pawn a,int team)
    {
        a.Dead=Tick+(a.Hero?8:a.Boss?75:a.Guard!=0?340:48);a.Target=null;
        if(a.Hero||a.Boss){
            if(team<2&&a.Hero)Kills[team]++;
            Note((team<2?Teams[team]:"The wilds")+" defeated "+a.Name+".");
        }
        if(a.Creep)return;
        var pile=PileAt(a.At);
        if(a==Player){
            for(int i=0;i<28;i++){
                int id=Bag[i];if(id==0||Tool(id))continue;
                if(id==Bound){Bound=0;continue;}
                pile.Loot.AddRange(Enumerable.Repeat(id,Stack(id)?Count(id):1));Bag[i]=0;
            }
            Stacks.Clear();
            if(Bound==Player.Weapon){Bound=0;pile.Loot.AddRange([1511,440]);}
            else if(Player.Weapon is 4587 or 4151 or 4718 or 1333 or 1331){pile.Loot.Add(Player.Weapon);Player.Weapon=1327;}
            if(Tier(Player.Suit)==4){pile.Loot.Add(Outfit(Player.Suit));Player.Suit="black";}
            CloseBank();Active=-1;Armed=false;Note("You died. Tools and skill levels are safe.");
        }else if(a.Boss){
            pile.Loot.AddRange(a.Suit switch{"npc2090"=>[4587,385,2434],"npc258"=>[4151,451,451],"npc3127"=>[4720,4718,6685],_=>new[]{11828,861,6685}});
            (a.Suit,a.Name,a.Max)=a.Suit switch{"npc2090"=>("npc258","Black dragon",98),"npc258"=>("npc3127","TzTok-Jad",145),"npc3127"=>("npc3162","Kree'arra",175),_=>("npc2090","Moss giant",65)};
            Note(a.Name+" will appear in 45 seconds.");
        }else{pile.Loot.AddRange([526,333]);if(a.Hero)pile.Loot.Add(2434);if(a==Hunt)pile.Loot.Add(2528);}
        if(pile.Loot.Count==0)Sites.Remove(pile);
        if(a==Hunt)Hunt=null;
    }
    void Hurt(Pawn a,int dmg,int style,int team)
    {
        if(a==Player){
            if(Active==new[]{5,4,3}[style])dmg=team==2?0:dmg*3/5;
            if(Active==0&&dmg>0)dmg--;
        }
        a.Damage=dmg;a.Hp-=dmg;a.Hit=Tick;
        if(a.Hp<=0)Kill(a,team);
    }
    void Strike(Pawn a,Pawn? victim,Place? place)
    {
        int style=a.Style,max=a.Siege?8:a.Creep?2:a.Boss?15:a.Hero?4+Math.Min(12,Tick/90):a.Max>=50?11:a.Max>=20?5:2;
        int delay=style==0?4:5;int skill=style==0?Math.Min(2,Stance):style==1?3:5;
        bool spec=false;
        if(a==Player){
            if(style==1&&Count(882)==0||style==2&&Count(Spell==0?555:560)==0){
                Note("You have run out of ammunition or runes.");a.Target=null;return;
            }
            if(style==1)Take(882);if(style==2)Take(Spell==0?555:560);
            int strength=Levels[style==0?1:skill];
            max=4+strength/6+(a.Weapon switch{1331=>2,1333=>4,4587=>5,4151=>7,4718=>12,_=>0});
            if(style==2)max+=Spell*2;
            if(Active==1)max+=2;
            if(Armed){max*=2;Armed=false;Spec-=50;spec=true;}
            if(a.Weapon==4718)delay=7;
            if(style==1&&Stance==1)delay=3;
            Sound?.Invoke(2566);
        }
        a.Tool=0;a.Act=Tick;a.Next=Tick+delay;
        int damage=Rng.Next(0,max+1);
        if(victim!=null){
            a.Face=victim.At;
            if(victim.Hero&&Rng.Next(12)<Tier(victim.Suit))damage=0;
            if(a==Player){
                if(style==2&&Spell==1&&damage>0&&victim.Freeze<=Tick-4)victim.Freeze=Tick+6;
                Gain(skill,140+damage*22);Gain(6,100+damage*12);
                if(style==0&&Stance==0)Gain(1,80);
                if(style==0&&Stance==3){Gain(0,80);Gain(1,80);}
            }
            bool bounty=victim==Hunt;
            Hurt(victim,damage,style,a.Team);
            if(a==Player&&victim.Dead>0&&victim.Team==2)Gain(19,bounty?1200:victim.Boss?800:240);
            if(victim==Player&&Retaliate&&Player.Target==null&&Player.Walk.Destination==null)Player.Target=a;
        }else if(place!=null){
            a.Face=place.Pos;
            if(a.Siege)damage+=Tick/200;
            place.Hp=Math.Max(0,place.Hp-damage);
            if(!place.Built){
                Note(Teams[a.Team]+" destroyed the "+place.Name+"!");
                if(place.Kind==Site.Standard)Winner=a.Team;
            }
        }
        if(a.Range>1||spec)Shots.Add((a.At,a.Face,spec?3:style,Tick));
    }
    void Think(Pawn a)
    {
        if(a.Team==2){
            if(a.Target is Pawn e&&(e.Dead!=0||e.At.Chebyshev(a.Home)>8))a.Target=null;
            a.Target??=Units.Where(x=>x.Dead==0&&x.Team!=2&&!x.Creep&&x.At.Chebyshev(a.Home)<=(a.Boss?6:4)).MinBy(x=>a.At.Chebyshev(x.At));
            if(a.Target==null&&a.Walk.Destination==null&&a.Home!=a.At)a.Walk.MoveTo(a.Home);
            return;
        }
        int t=a.Team;
        if(a.Siege&&a.At.Chebyshev(Standards[1-t].Pos)<=12){
            a.Target=Standards[1-t];return;
        }
        var enemy=Units.Where(x=>x.Team==1-t&&x.Dead==0&&x.At.Chebyshev(a.At)<=(a.Creep?4:7)).MinBy(x=>x.At.Chebyshev(a.At));
        if(enemy!=null&&(!a.Siege||a.Target==null)){a.Target=enemy;return;}
        if(a.Target is Pawn opponent&&(opponent.Dead>0||opponent.At.Chebyshev(a.At)>9))a.Target=null;
        if(a.Target!=null)return;
        if(a.Worker){
            if(a.Next>Tick||Tick<25)return;
            var plot=Sites.Where(x=>x.Team==t&&x.Plot&&x.Hp<x.Max).OrderBy(x=>x.Kind is Site.Tower or Site.Wall?0:1).FirstOrDefault();
            if(plot!=null){
                bool wood=Stock(1511,t)<(plot.Built?1:plot.Timber);
                if(!wood&&Stock(440,t)>=(plot.Built?1:plot.Ore))a.Target=plot;
                else a.Target=Sites.Where(x=>x.Kind==(wood?Site.Tree:Site.Ore)&&x.Ready<=Tick&&x.Gap(MapLayout.Bases[t])<12).MinBy(x=>x.Gap(a.At));
                return;
            }
            if(a.At.Chebyshev(a.Home)>4&&a.Walk.Destination==null)a.Walk.MoveTo(a.Home);
            return;
        }
        var goal=Standards[1-t];
        var fort=Sites.Where(x=>x.Team==1-t&&x.Plot&&x.Built&&x.Gap(a.At)<=6).MinBy(x=>x.Gap(a.At));
        if(fort!=null||goal.Gap(a.At)<12){a.Target=fort??goal;return;}
        var lane=MapLayout.Lanes[a.Route];int n=lane.Length;
        if(a.Waypoint==0)a.Waypoint=1;
        TilePos Point()=>lane[t==0?a.Waypoint:n-1-a.Waypoint];
        if(a.At.Chebyshev(Point())<=3&&a.Waypoint<n-1)a.Waypoint++;
        if(a.Walk.Destination==null)a.Walk.MoveTo(Closest(Point(),a.At,5));
    }
    private void AdvanceUnit(Pawn a)
    {
        if(a.Dead>0){
            if(a.Creep||Tick<a.Dead)return;
            a.Dead=0;a.Walk=new(Field,a.Home);a.Hp=a.Max;a.Waypoint=0;a.Target=null;
            if(a==Player){Pray=Levels[4];Tab=1;Page=0;Note("Withdraw supplies from the guild chest.");}
        }
        if(a.Hero&&a!=Player&&Tick%18==0&&a.Max<95){a.Max++;a.Hp++;}
        if(Tick%12==0&&a.Hp<a.Max)a.Hp++;
        if(a!=Player)Think(a);
        object? target=a.Target;
        if(target is Pawn enemy&&(enemy.Dead>0||a==Player&&!CanSee(enemy.At))||target is Place p&&(!Sites.Contains(p)||p.Team>=0&&p.Team!=a.Team&&!p.Built))target=a.Target=null;
        var aim=target as Pawn;var site=target as Place;
        bool combat=aim!=null||site!=null&&site.Team>=0&&site.Team!=a.Team;
        int range=combat?a.Range:1;
        int Distance()=>aim!=null?a.At.Chebyshev(aim.At):site?.Gap(a.At)??0;
        if(target!=null){
            if(Distance()<=range){if(a.Walk.Destination!=null)a.Walk.MoveTo(a.At);}
            else if(aim!=null){if(a.Walk.Destination!=aim.At)a.Walk.MoveTo(aim.At);}
            else if(site!=null&&(a.Walk.Destination==null||site.Gap(a.Walk.Destination.Value)>1)){
                var spots=new List<TilePos>();
                for(int x=-1;x<=site.Width;x++)for(int y=-1;y<=site.Depth;y++){
                    var q=Plus(site.Pos,x,y);if(Field.Open(q))spots.Add(q);
                }
                if(!spots.OrderBy(q=>q.Chebyshev(a.At)).Any(q=>a.Walk.MoveTo(q))){
                    a.Target=null;if(a==Player)Note("You can't reach that.");return;
                }
            }
        }
        if(a.Freeze>Tick)a.Walk.MoveTo(a.At);
        var before=a.At;a.Walk.Tick();
        if(before!=a.At)a.Face=Plus(a.At,a.At.X-before.X,a.At.Y-before.Y);
        if(target!=null&&Distance()<=range&&Tick>=a.Next){
            if(combat)Strike(a,aim,site);
            else if(site!=null)Work(a,site);
        }
    }
    public void Step()
    {
        if(Winner>=0)return;
        Tick++;Shots.Clear();
        if(Tick%50==1){
            for(int t=0;t<2;t++)for(int i=0;i<3;i++){
                var a=Spawn("Guard",t,Local(t,2,-1),9+Tick/80,t==0?"black":"white",1327);
                a.Creep=true;a.Route=i;a.Walk.Running=false;a.Siege=Tick%150==101;a.Name=a.Siege?"Siege guard":"Guard";
                if(a.Siege){a.Max=a.Hp+=Tick/45;a.Walk.Running=true;}
            }
        }
        if(Tick%500==0){
            Hunt=Units.Where(x=>x.Team==2&&x.Dead==0&&x.Guard==0).MinBy(x=>Rng.Next());
            if(Hunt!=null)Note("Slayer task: "+Hunt.Name+" at "+Hunt.At.X+", "+Hunt.At.Y+".");
        }
        if(Tick%700==0){
            var p=AddSite(Site.Genie,"Genie's lamp",Closest(new(0,0),Player.At),2150);p.Ready=Tick+180;
            Note("A lamp appears at the central crossing.");
        }
        if(Tick%40==0){
            Spec=Math.Min(100,Spec+10);
            foreach(var p in Sites)if(p.Built){
                if(p.Kind==Site.Farm)Store(p.Team,249,1);
                if(p.Kind==Site.Kitchen)Store(p.Team,333,3);
            }
        }
        if(Active>=0&&Tick%5==0&&--Pray<=0)Active=-1;
        if(Active==2&&Player.Dead==0&&Player.Target is Pawn&&Tick%5==0)Gain(0,35);
        if(BankOpen&&!AtBank)CloseBank();
        if(Selected>=0&&Bag[Selected]==0)Selected=-1;
        if(Player.Walk.Striding){Gain(7,18);Energy=Math.Max(0,Energy-1);if(Energy==0)Player.Walk.Running=false;}
        else Energy=Math.Min(100,Energy+1);
        foreach(var a in Units){AdvanceUnit(a);if(Winner>=0)break;}
        foreach(var p in Sites.Where(x=>x.Built&&x.Kind==Site.Tower).ToArray()){
            if(Tick%4!=0)break;
            var enemy=Units.Where(x=>x.Team==1-p.Team&&x.Dead==0&&p.Gap(x.At)<=8).MinBy(x=>p.Gap(x.At));
            if(enemy!=null){Shots.Add((p.Pos,enemy.At,0,Tick));Hurt(enemy,Rng.Next(3,9),1,p.Team);}
        }
        Sites.RemoveAll(x=>x.Kind is Site.Drop or Site.Genie or Site.Fire&&x.Ready<=Tick);
        Units.RemoveAll(x=>x.Creep&&x.Dead>0);
        UpdateVision();
    }
}
