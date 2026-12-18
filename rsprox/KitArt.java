import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import net.runelite.cache.*;
import net.runelite.cache.definitions.loaders.ModelLoader;
import net.runelite.cache.definitions.providers.ModelProvider;
import net.runelite.cache.fs.Store;
import net.runelite.cache.item.ItemSpriteFactory;

// Build small inventory icons directly from the local revision used in game.
public class KitArt {
 public static void main(String[] args) throws Exception {
  try(Store store=new Store(new File("../alter/data/cache"))){
   store.load();
   ItemManager items=new ItemManager(store);
   items.load();items.link();
   ModelProvider models=id->{
    var archive=store.getIndex(IndexType.MODELS).getArchive(id);
    return new ModelLoader().load(id,archive.decompress(store.getStorage().loadArchive(archive)));
   };
   SpriteManager sprites=new SpriteManager(store);sprites.load();
   TextureManager textures=new TextureManager(store);textures.load();
   Files.createDirectories(Path.of("kit-art"));
   var ids=new TreeSet<Integer>();
   for(String line:Files.readAllLines(Path.of("kits.txt"))){
    var f=line.split("[|]");
    for(int i:new int[]{4,5}) for(String part:f[i].split(","))ids.add(Integer.valueOf(part.split("x")[0]));
   }
   var index=new ArrayList<String>();
   for(int id:ids){
    var item=items.getItem(id);
    index.add(id+" "+item.name);
    try { ImageIO.write(ItemSpriteFactory.createSprite(items,models,sprites,textures,id,1,1,3153952,false),"PNG",new File("kit-art/"+id+".png")); } catch(RuntimeException e){if(id!=303)throw e;System.out.println("Net uses a text label.");}
   }
   Files.write(Path.of("kit-art/items.txt"),index);
  }
 }
}
