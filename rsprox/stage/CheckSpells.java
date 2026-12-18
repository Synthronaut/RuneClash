import net.runelite.cache.*;
import net.runelite.cache.fs.Store;
public class CheckSpells{
 public static void main(String[] args)throws Exception{
 try(Store store=new Store(new java.io.File("../alter/data/cache"))){
  store.load();var items=new ItemManager(store);items.load();
  for(var i:items.getItems()){
    var p=i.params;
    if(p!=null&&p.get(596) instanceof Integer v && (v>>16)==218 && (Integer.valueOf(2).equals(p.get(605))||(""+p.get(601)).toLowerCase().contains("tele"))){
      System.out.println((v&65535)+" "+i.id+" "+p.get(605)+" "+p.get(601));
    }
  }
 }
 }
}
