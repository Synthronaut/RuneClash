import net.runelite.cache.definitions.loaders.InterfaceLoader;
import java.nio.file.*;
import java.util.*;

public class CheckWidgets {
    public static void main(String[] args) throws Exception {
        var decoder = new InterfaceLoader().configureForRevision(228);
        int count = 0, buttons = 0;
        for (String file : Files.readAllLines(Path.of("overlay/files.txt"))) {
            if (!file.startsWith("3-")) continue;
            String[] ids = file.replace(".bin","").split("-");
            int group = Integer.parseInt(ids[1]), id = Integer.parseInt(ids[2]);
            var w = decoder.load((group << 16) + id, Files.readAllBytes(Path.of("overlay", file)));
            count++;
            if(group==162 && id<567){if(!w.isHidden)throw new AssertionError(file);continue;}
            if (group==116 || group==629) {
                if (group==116 && id!=30 && !w.isHidden) throw new AssertionError(file);
                continue;
            }
            if (id!=0 && w.parentId!=((group << 16)+(group==162?1:0))) throw new AssertionError(file);
            if (w.actions!=null && w.actions.length>0) {
                if ((w.clickMask & 2)==0 || w.isHidden) throw new AssertionError(file);
                buttons++;
            }
        }
        if (buttons!=25) throw new AssertionError("Active buttons: "+buttons);
        System.out.println("RuneLite 228 decoded "+count+" components and verified "+buttons+" active buttons.");
    }
}
