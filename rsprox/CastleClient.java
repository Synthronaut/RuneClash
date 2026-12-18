import io.netty.buffer.PooledByteBufAllocator;
import net.rsprox.proxy.ProxyService;
import net.rsprox.proxy.target.ProxyTargetConfig;
import net.rsprox.proxy.binary.BinaryHeader;
import net.rsprox.shared.SessionMonitor;
import net.rsprox.shared.property.RootProperty;
import net.rsprox.cache.api.CacheProvider;
import java.nio.file.*;
import java.net.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
import javax.swing.*;

public class CastleClient {
    static final Path HERE = Path.of("").toAbsolutePath();
    static final Path ALTER = HERE.resolve("../alter").normalize();
    static final int PORT = 43596;
    static final Path PID = HERE.resolve("castle.pid");
    private static JWindow progress;
    private static void update(String message) {
        SwingUtilities.invokeLater(()->{
            if(message==null){
                if(progress!=null)progress.dispose();
                progress=null;
                return;
            }
            if(progress==null)progress=new JWindow();
            JLabel label=new JLabel("<html><font size=5 color='#e9bc67'>RuneClash</font><br><br>"+message+"</html>");
            label.setOpaque(true);
            label.setForeground(Draft.TEXT);
            label.setBackground(Draft.INK);
            label.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Draft.LINE),BorderFactory.createEmptyBorder(22,30,24,30)));
            progress.setContentPane(label);
            progress.pack();
            progress.setLocationRelativeTo(null);
            progress.setVisible(true);
        });
    }
    // The RuneLite bootstrapper may exit as soon as it hands off to the game JVM.
    // The local plugin identifies that JVM before requesting its draft.
    static void waitForGame(Path marker,String guest,ProxyService service) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(180);
        while(System.nanoTime()<deadline){
            if(Files.isRegularFile(marker)){
                String[] fields=Files.readString(marker).trim().split(" ");
                if(fields.length==2 && guest.equals(fields[0]) && fields[1].matches("[0-9]+")){
                    update(null);
                    var game=ProcessHandle.of(Long.parseLong(fields[1]));
                    if(game.isPresent()){
                        System.out.println("Keeping the local connection open for the game client.");
                        game.get().onExit().join();
                    }
                    Files.deleteIfExists(marker);
                    return;
                }
            }
            Thread.sleep(250);
        }
        while(service.hasAliveProcesses())Thread.sleep(1000);
        throw new IOException("The RuneClash client did not finish starting. Check client.log.");
    }
    static class Monitor implements SessionMonitor<BinaryHeader>{
        public void onLogin(BinaryHeader header){ System.out.println("Local player connected."); }
        public void onLogout(BinaryHeader header){}
        public void onCacheUpdate(CacheProvider provider){}
        public void onIncomingBytesPerSecondUpdate(long value){}
        public void onOutgoingBytesPerSecondUpdate(long value){}
        public void onNameUpdate(String ignored){}
        public void onUserInformationUpdate(long a,long b){}
        public void onTranscribe(int id,RootProperty value){}
    }
    static boolean ready() {
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress("127.0.0.1",PORT),300);
            return true;
        }catch(IOException e){ return false; }
    }
    static void server() throws Exception {
        if(ready()){
            if(!Files.exists(PID) || !ProcessHandle.of(Long.parseLong(Files.readString(PID).trim()))
                .filter(ProcessHandle::isAlive).isPresent() || !Files.readString(HERE.resolve("server.log")).contains("connections on port "+PORT))
                throw new IOException("Another program is using Castle Wars port "+PORT+".");
            return;
        }
        Process proc=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","javaw.exe").toString(),
            "-Xmx2600m","-Druneclash=true","-Druneclash.guest=true","-cp","build/libs/game-server-0.0.5-all.jar","org.alter.game.Launcher")
            .directory(ALTER.resolve("game-server").toFile()).redirectOutput(HERE.resolve("server.log").toFile())
            .redirectError(HERE.resolve("server.err").toFile()).start();
        if(Files.exists(HERE.resolve("../RuneClash.exe")))
            Runtime.getRuntime().addShutdownHook(new Thread(()->{if(proc.isAlive())proc.destroy();}));
        Files.writeString(PID,Long.toString(proc.pid()));
        for(int i=0;i<180&&proc.isAlive();i++){
            Thread.sleep(350);
            if(ready())return;
        }
        throw new IOException("Alter failed to start. Check rsprox/server.err.");
    }
    public static void main(String[] args){
        try{
            boolean check=args.length!=0;
            var draft = check ? null : Draft.choose(HERE);
            if (!check && draft==null) System.exit(0);
            if(!check){
                update("Preparing your local battlefield…");
                server();
                update("Starting the game client…<br>First launch downloads additional files.");
            }
            System.out.println("Loading local server configuration");
            var service=new ProxyService(PooledByteBufAllocator.DEFAULT);
            service.start(null,null,(progress,stage,detail,status)->{});
            var t=service.getProxyTargets().stream().filter(c->"228.2".equals(c.getRevision())&&
                "https://client.blurite.io/jav_local_228.ws".equals(c.getJavConfigUrl())&&
                c.getName().contains("RuneClash")).findFirst().orElseThrow(()->new IOException("Missing RuneClash revision 228.2 target"));
            if(!t.getModulus().matches("[0-9a-fA-F]{256}") || !Files.readString(ALTER.resolve("modulus")).toLowerCase().contains(t.getModulus().toLowerCase()))
                throw new IOException("This RuneClash target belongs to a different Alter installation.");
            var local=new ProxyTargetConfig(t.getId(),t.getName(),t.getJavConfigUrl(),t.getModulus(),t.getVarpCount(),
                t.getRevision(),t.getRuneliteBootstrapUrl(),t.getRuneliteBootstrapCommitHash(),t.getRuneliteGamepackUrl(),
                t.getBinaryFolder(),PORT,false);
            System.out.println("RuneClash configured for local play.");
            if(check)System.exit(0);
            int port=service.allocatePort();
            var target=service.initializeHttpServer(port,local);
            // The private client uses .rlcustom and loads the local plug-in in developer mode.
            Path plugin=Path.of(System.getProperty("user.home"),".rlcustom","sideloaded-plugins","RuneClashLocal.jar");
            Files.createDirectories(plugin.getParent());
            Path bundled=HERE.resolve("RuneClashLocal.jar");
            if(!Files.exists(plugin)||Files.mismatch(bundled,plugin)!=-1)
                Files.copy(bundled,plugin,StandardCopyOption.REPLACE_EXISTING);
            var random = new java.security.SecureRandom();
            byte[] seed = new byte[10];random.nextBytes(seed);
            String guest="Guest"+(100000+random.nextInt(900000));
            Path invite=HERE.resolve("local-play.ticket");
            Path marker=HERE.resolve("game-client.pid");
            Files.deleteIfExists(marker);
            Files.write(invite,java.util.List.of(Integer.toString(target.getHttpPort()),guest,java.util.HexFormat.of().formatHex(seed),Long.toString(System.currentTimeMillis()),""+draft.side(),""+draft.kit(),draft.name(),""+draft.mode()));
            invite.toFile().deleteOnExit();
            service.launchRuneLiteClient(new Monitor(),null,port,target);
            System.out.println("RuneLite started.");
            waitForGame(marker,guest,service);
            System.exit(0);
        }catch(Throwable e){
            update(null);
            e.printStackTrace();
            if(args.length==0)JOptionPane.showMessageDialog(null,"Could not open RuneClash. "+e.getMessage()+"\nDetails are in rsprox/client.log.","RuneClash",JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }
}
