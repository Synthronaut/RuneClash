using System;
using System.Collections.Generic;
using System.Linq;
namespace RuneClash.Sim;

internal partial class Battle
{
    public static readonly int[] PrayerLevels=[1,4,7,37,40,43];
    public int Count(int id)=>Stack(id)?Stacks.GetValueOrDefault(id):Bag.Count(x=>x==id);
    public bool Give(int id,int qty=1)
    {
        if(qty<=0)return true;
        if(Stack(id)){
            if(Count(id)==0){int slot=Array.IndexOf(Bag,0);if(slot<0)return false;Bag[slot]=id;}
            Stacks[id]=Count(id)+qty;
        }else{
            if(Bag.Count(x=>x==0)<qty)return false;
            for(int i=0;i<qty;i++)Bag[Array.IndexOf(Bag,0)]=id;
        }
        return true;
    }
    private void Take(int id,int n=1)
    {
        if(Stack(id)){Stacks[id]-=n;if(Stacks[id]==0)Bag[Array.IndexOf(Bag,id)]=0;}
        else while(n-->0)Bag[Array.IndexOf(Bag,id)]=0;
    }
    public int Stock(int id,int team=0)=>Banks[team].GetValueOrDefault(id);
    private void Store(int team,int id,int n)=>Banks[team][id]=Stock(id,team)+n;
    private int Available(int id,int team=0)=>Stock(id,team)+(team==0?Count(id):0);
    private void Pay(int id,int n,int t=0){
        int bank=Math.Min(Stock(id,t),n);Store(t,id,-bank);
        if(n>bank)Take(id,n-bank);
    }
    public int Selected=-1,BankQty=1;
    public bool BankOpen;
    public Place Chest=>Sites.First(x=>x.Team==0&&x.Kind==Site.Bank);
    public bool AtBank=>BankOpen&&Player.Dead==0&&Chest.Gap(Player.At)<=1;
    public void Withdraw(int id,int qty=1)
    {
        if(!AtBank)return;
        int n=Math.Min(Stock(id),qty);
        if(!Stack(id))n=Math.Min(n,Bag.Count(x=>x==0));
        if(n>0&&Give(id,n))Store(0,id,-n);else Note("Your inventory is full.");
    }
    public void Deposit(int slot,int qty=1)
    {
        if(!AtBank)return;
        int id=Bag[slot];if(id==0)return;
        int n=Math.Min(qty,Count(id));
        Store(0,id,n);
        if(Stack(id))Take(id,n);
        else{Bag[slot]=0;if(n>1)Take(id,n-1);}
    }
    public void CloseBank(){BankOpen=false;Selected=-1;}
    public void ToggleRun(){
        if(!Player.Walk.Running&&Energy==0){Note("You need to rest before running.");return;}
        Player.Walk.Running=!Player.Walk.Running;
    }
    Place PileAt(TilePos tile){
        var p=Sites.FirstOrDefault(x=>x.Kind==Site.Drop&&x.Pos==tile)??AddSite(Site.Drop,"",tile,0);
        p.Ready=Tick+130;return p;
    }
    public void Drop(int slot){
        if(Player.Dead!=0||AtBank||Bag[slot]==0)return;
        int id=Bag[slot];int n=Stack(id)?Count(id):1;
        PileAt(Player.At).Loot.AddRange(Enumerable.Repeat(id,n));
        Bag[slot]=0;if(Stack(id))Stacks[id]=0;Selected=-1;
    }
    int pickup;
    public void PickUp(Place pile,int id){
        if(!Sites.Contains(pile)||!pile.Loot.Contains(id)||Player.Dead!=0)return;
        Order(pile);pickup=id;
        if(pile.Gap(Player.At)<=1)Work(Player,pile);
    }
    void Combine(int first,int second){
        int a=Bag[first],z=Bag[second];
        if(first==second)return;
        if((a==590&&z is 1511 or 1513)||(z==590&&a is 1511 or 1513)){
            int log=a==590?second:first;
            if(Bag[log]==1513&&Levels[16]<90){Note("You need level 90 Firemaking.");return;}
            if(Sites.Any(p=>p.Kind==Site.Fire&&p.Pos==Player.At)||MapLayout.River(Player.At)){
                Note("You can't light a fire here.");return;
            }
            Player.Target=null;Player.Walk.MoveTo(Player.At);
            var flame=AddSite(Site.Fire,"Fire",Player.At,5249);
            flame.Ready=Tick+(Bag[log]==1513?250:100);
            Bag[log]=0;Gain(16,320);Sound?.Invoke(2735);Note("The fire catches and the logs begin to burn.");
            foreach(int dx in new[]{-1,1})if(Field.Open(Plus(Player.At,dx,0))){Player.Walk.MoveTo(Plus(Player.At,dx,0));break;}
            return;
        }
        Note("Nothing interesting happens.");
    }
    public void Use(int slot)
    {
        if(Player.Dead>0)return;
        int id=Bag[slot];if(id==0)return;
        if(AtBank){Deposit(slot,BankQty);return;}
        if(Selected>=0){int source=Selected;Selected=-1;Combine(source,slot);return;}
        if(Weapon(id)){Bag[slot]=Player.Weapon;Player.Weapon=id;Stance=0;Sound?.Invoke(2393);}
        else if(Suit(id)!=""){Bag[slot]=Outfit(Player.Suit);Player.Suit=Suit(id);Sound?.Invoke(2393);}
        else if(id is 333 or 315 or 385 or 6685 or 2434){
            if(Tick<EatAt)return;
            if(id==2434)Pray=Math.Min(Levels[4],Pray+12+Levels[4]/4);
            else{
                if(Player.Hp==Player.Max&&id!=6685){Note("You are already at full health.");return;}
                Player.Hp=Math.Min(Player.Max+(id==6685?5:0),Player.Hp+(id==385?20:id==315?4:id==333?7:16));
                Player.Next=Math.Max(Player.Next,Tick+3);
            }
            Bag[slot]=0;EatAt=Tick+3;Sound?.Invoke(2398);
        }else if(id==526){Bag[slot]=0;Gain(4,500);}
        else if(id==2528){Tab=5;Note("Choose a skill to use the lamp.");}
        else Selected=slot;
    }
    public void Prayer(int i)
    {
        if(Active==i){Active=-1;return;}
        if(Pray<=0||Levels[4]<PrayerLevels[i]){Note("You need prayer points and level "+PrayerLevels[i]+" Prayer.");return;}
        Active=Quick=i;
    }
    public void Special(){if(Spec>=50)Armed=!Armed;else Note("You need 50% special attack energy.");}
    public void Craft(Recipe r)
    {
        if((r.Station==Site.Bank?!AtBank:!Home)||Player.Dead>0){Note("Craft inside your settlement.");return;}
        var station=Sites.First(x=>x.Kind==r.Station&&x.Team==0);
        if(r.Station!=Site.Bank&&!station.Built){Note("Build the "+station.Name+" first.");return;}
        if(r.Product==-1){
            foreach(int id in new[]{1359,1275,2347,590,303,946})if(Count(id)==0)Give(id);
            Note("You collect basic tools from the guild chest.");return;
        }
        if(r.Product==6685&&Levels[8]<81){Note("You need 81 Herblore.");return;}
        for(int i=0;i<r.Cost.Length;i+=2)if(Available(r.Cost[i])<r.Cost[i+1]){Note("Check the recipe. You need more materials.");return;}
        if(r.Product==-2&&Bound!=0){Note("You already have a protected weapon.");return;}
        for(int i=0;i<r.Cost.Length;i+=2)Pay(r.Cost[i],r.Cost[i+1]);
        if(r.Product==-2){Bound=Player.Weapon;Note("Your weapon is protected for one death.");}
        else if(!Give(r.Product,r.Qty)){Store(0,r.Product,r.Qty);Note("Your items went to the bank.");}
        else Note(r.Label+" completed.");
        Gain(r.Skill,250);Sound?.Invoke(3790);Player.Act=Tick;Player.Tool=2347;
    }
    public void Order(object target)
    {
        if(Player.Dead>0||Winner>=0)return;
        Player.Target=null;pickup=0;
        CloseBank();
        if(target==Chest&&Chest.Gap(Player.At)<=1){Player.Walk.MoveTo(Player.At);BankOpen=true;Tab=1;return;}
        if(target is TilePos tile){
            if(!Player.Walk.MoveTo(tile))Note("You can't reach that tile.");
        }else if(target is Pawn a&&a.Team==0)Note(a.Name+" is on your team.");
        else{Player.Target=target;Player.Walk.MoveTo(Player.At);}
    }
    void Work(Pawn a,Place p)
    {
        int t=a.Team;
        a.Face=p.Pos;a.Target=null;
        if(p.Plot){
            if(p.Team!=t)return;
            if(p.Hp<p.Max){
                if(a==Player&&Count(2347)==0){Note("Take a hammer from the chest.");return;}
                int logs=p.Built?1:p.Timber,ore=p.Built?1:p.Ore;
                bool enough=a==Player?Available(1511)>=logs&&Available(440)>=ore:Stock(1511,t)>=logs&&Stock(440,t)>=ore;
                if(!enough){if(a==Player)Note("Requires "+logs+" logs and "+ore+" iron ore from bag or bank.");return;}
                Pay(1511,logs,t);Pay(440,ore,t);
                Note(a.Name+(p.Built?" repaired the ":" built the ")+p.Name+".","Team");
                p.Hp=p.Built?Math.Min(p.Max,p.Hp+35):p.Max;
                a.Act=Tick;a.Next=Tick+(a==Player?4:22);a.Tool=2347;
                if(a==Player){Gain(22,450);Sound?.Invoke(3790);}
            }else if(a==Player){
                if(p.Kind==Site.Altar)Pray=Levels[4];
                if(p.Kind is Site.Wall or Site.Tower)Note("The "+p.Name+" is at full strength.");
                else {Tab=8;Filter=p.Kind;Page=0;}
            }
            return;
        }
        if(p.Kind==Site.Bank){BankOpen=true;Tab=1;Selected=-1;return;}
        if(p.Kind==Site.Fire){
            if(Count(317)==0){Note("You need raw shrimps to cook here.");return;}
            Take(317);Give(315);Gain(15,210);Note("You cook the shrimps.");return;
        }
        if(p.Kind==Site.Standard){Tab=7;return;}
        if(p.Kind==Site.Chest){
            if(p.Ready>Tick){Note("This chest is empty.");return;}
            if(Units.Any(x=>x.Team==2&&x.Dead==0&&p.Gap(x.At)<=3)){Note("Defeat the guard before picking this lock.");return;}
            if(!Give(Levels[9]>40?2528:2434)){Note("Your inventory is full.");return;}
            Gain(9,680);p.Ready=Tick+95;Note("You pick the lock and take the supplies.");return;
        }
        if(p.Kind==Site.Catch){
            if(p.Ready>Tick)return;
            if(!Give(p.Model==234?249:385)){Note("Your inventory is full.");return;}
            Gain(21,p.Model==234?350:800);p.Ready=Tick+70;Note("You catch the "+p.Name+".");return;
        }
        if(p.Kind==Site.Drop){
            int idToTake=pickup==0?p.Loot.FirstOrDefault():pickup;pickup=0;
            if(idToTake==0||!p.Loot.Contains(idToTake))return;
            int amount=Stack(idToTake)?p.Loot.Count(x=>x==idToTake):1;
            if(!Give(idToTake,amount)){Note("Your inventory is full.");return;}
            if(Stack(idToTake))p.Loot.RemoveAll(x=>x==idToTake);else p.Loot.Remove(idToTake);
            if(p.Loot.Count==0)Sites.Remove(p);
            return;
        }
        if(p.Kind==Site.Genie){if(Give(2528)){Sites.Remove(p);Note("You receive a lamp!");}return;}
        if(p.Kind==Site.Beacon){
            if(Units.Any(x=>x.Guard>0&&Sites[x.Guard-1]==p&&x.Dead==0)){Note("Defeat the beacon warden first.");return;}
            if(p.Owner>=0&&p.Ready>Tick){
                if(Levels[16]<p.FireLevel){Note("You need "+p.FireLevel+" Firemaking.");return;}
                p.Ready=0;p.Owner=-1;Note("The beacon goes dark.");return;
            }
            int log=Count(1513)>0&&Levels[16]>=90?1513:1511;
            if(Count(590)==0||Count(log)==0){Note("Bring logs and a tinderbox.");return;}
            Take(log);p.Owner=t;p.FireLevel=log==1513?90:1;p.Ready=Tick+(log==1513?800:300);Gain(16,650);Note("Beacon lit. Your team has vision.");return;
        }
        if(Tick<p.Ready)return;
        var (id,skill,tool)=p.Kind switch{
            Site.Tree=>(p.Model==10834?1513:1511,17,1359),Site.Ore=>(p.Model==11376?451:440,12,1275),
            Site.Pool=>(317,14,303),_=>(249,20,0)};
        if(a==Player){
            if(tool!=0&&Count(tool)==0){Note("Collect basic tools at the guild chest.");return;}
            if(!Give(id)){Note("Your inventory is full.");return;}
            Gain(skill,140);Sound?.Invoke(skill==12?3220:2735);

        }else Store(t,id,2);
        a.Tool=tool;a.Act=Tick;a.Next=Tick+(a==Player?3:12);
        if(++p.FireLevel==4){p.FireLevel=0;p.Ready=Tick+22;}
        else if(a==Player)a.Target=p;
    }
    public Site? Filter;
    public int Page;
}
