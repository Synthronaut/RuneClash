import com.displee.cache.CacheLibrary;
import java.nio.file.*;

public class Pack {
    public static void main(String[] args) throws Exception {
        Path source = Path.of("../alter/data/cache");
        Path target = source.resolveSibling("castle-cache-v8");
        Files.createDirectories(target);
        if (Files.isSameFile(source,target)) throw new IllegalStateException("Source must stay separate");
        try (var files = Files.newDirectoryStream(source,"main_file_cache.*")) {
            for (Path file: files) Files.copy(file,target.resolve(file.getFileName()),StandardCopyOption.REPLACE_EXISTING);
        }
        CacheLibrary lib = new CacheLibrary(target.toString(),false,null);
        try {
            for (String file : Files.readAllLines(Path.of("overlay/files.txt"))) {
                if (!file.matches("[2357]-[0-9]+-[0-9]+\\.bin")) throw new IllegalArgumentException(file);
                String[] ids = file.replace(".bin","").split("-");
                lib.put(Integer.parseInt(ids[0]),Integer.parseInt(ids[1]),Integer.parseInt(ids[2]),Files.readAllBytes(Path.of("overlay",file)));
            }
            lib.update();
        } finally { lib.close(); }
    }
}
