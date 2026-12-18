using RuneClash.Sim;
using System;
using System.Linq;
void Check(bool ok,string msg){if(!ok)throw new Exception(msg);}
var b=new Battle();
Check(b.Combat==3,"combat");
foreach(int i in Enumerable.Range(0,Battle.Kits.Length)){
 b.StartKit(i); Check(b.Levels[6]==10,"HP");
}
b.StartKit(0);
var forge=b.Sites.First(x=>x.Kind==Site.Forge);
b.Order(forge);
for(int i=0;i<10;i++)b.Step();
Check(forge.Built,"build");
b.Use(Array.IndexOf(b.Bag,861));Check(b.Player.Style==1,"equip");
b.Player.Hp=1;b.Use(Array.IndexOf(b.Bag,333));Check(b.Player.Hp==8,"eat");
b.Order(b.Sites.First(x=>x.Kind==Site.Tree));
for(int i=0;i<24;i++)b.Step();
Check(b.Count(1511)>2,"gather");
Console.WriteLine("Build / equip / eat / harvest OK");
for(int i=0;i<6200&&b.Winner<0;i++){
 b.Step();
 if(i%1000==0)Console.WriteLine($"{i} hp {b.Standards[0].Hp} / {b.Standards[1].Hp} kills {b.Kills[0]} / {b.Kills[1]} units {b.Units.Count} plots {b.Sites.Count(x=>x.Plot&&x.Built)}");
}
Console.WriteLine($"Tick {b.Tick} winner {b.Winner}");
foreach(var a in b.Units.Where(x=>x.Hero))Console.WriteLine($"{a.Name} {a.At} {a.Walk.Destination} {a.Target}");
