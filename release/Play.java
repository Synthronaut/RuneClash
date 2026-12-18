import java.io.*;
import java.nio.file.*;
import java.nio.channels.*;
import java.security.*;
import java.security.interfaces.*;
import java.util.*;
import javax.swing.JOptionPane;

public final class Play {
    static void prepare(Path base, Path home)throws Exception{
        Path profile=Files.createDirectories(home.resolve(".rsprox"));
        Path config=profile.resolve("proxy.properties");
        Files.writeString(config,"app.target=1\nproxy.port.min=43701\napp.client=1\napp.capture.automatic=false\nrunelite.rsprox.connection=false\nendpoints.worldlist=worldlist.ws\nendpoints.javconfig=javconfig.ws\n");
        Path pem=Files.createDirectories(base.resolve("alter/data/rsa")).resolve("key.pem");
        Path publicKey=base.resolve("alter/modulus");
        if(!Files.exists(pem)||!Files.exists(publicKey)){
            // Disposable guest protocol identity for this local installation.
            KeyPairGenerator keys=KeyPairGenerator.getInstance("RSA");
            keys.initialize(1024);
            KeyPair key=keys.generateKeyPair();
            String privateText=Base64.getMimeEncoder(64,new byte[]{10}).encodeToString(key.getPrivate().getEncoded());
            Files.writeString(pem,"-----BEGIN PRIVATE KEY-----\n"+privateText+"\n-----END PRIVATE KEY-----\n");
            Files.writeString(publicKey,((RSAPublicKey)key.getPublic()).getModulus().toString(16));
        }
        Files.writeString(profile.resolve("proxy-targets.yaml"),"config:\n  - id: 1\n    name: RuneClash (Alter)\n    jav_config_url: https://client.blurite.io/jav_local_228.ws\n    varp_count: 15000\n    revision: 228.2\n    modulus: "+Files.readString(publicKey).trim()+"\n");
    }
    public static void main(String[] args){
        try{
            Path base=Path.of(System.getProperty("jpackage.app-path")).getParent();
            Path home=Files.createDirectories(base.resolve("profile"));
            Path game=base.resolve("rsprox");
            try(FileChannel lock=FileChannel.open(home.resolve("session.lock"),StandardOpenOption.WRITE,StandardOpenOption.CREATE);
                FileLock claim=lock.tryLock()){
                if(claim==null)throw new IOException("RuneClash is already running.");
                prepare(base,home);
                var builder=new ProcessBuilder(base.resolve("runtime/bin/javaw.exe").toString(),"-Xmx1g","-cp",".;../lib/*","CastleClient");
                builder.directory(game.toFile()).redirectErrorStream(true).redirectOutput(game.resolve("client.log").toFile());
                builder.environment().put("RUNECLASH_LAUNCH_DIR",game.toString());
                builder.environment().put("JAVA_TOOL_OPTIONS","-Duser.home=\""+home+"\"");
                builder.environment().put("PATH",base.resolve("runtime/bin")+";"+System.getenv("PATH"));
                if(builder.start().waitFor()!=0)throw new IOException("Client closed. See rsprox/client.log.");
            }
        }catch(Exception ex){
            JOptionPane.showMessageDialog(null,"Extract the complete ZIP to a writable folder first.\n"+ex.getMessage(),"RuneClash",JOptionPane.ERROR_MESSAGE);
        }
    }
}
