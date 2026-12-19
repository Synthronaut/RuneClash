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

public class ColonyClient {
    static final Path HERE = Path.of("").toAbsolutePath();
    static final Path ALTER = HERE.resolve("../../alter").normalize();
    static final int PORT = "1".equals(System.getenv("COLONY_TEST"))
        ? Integer.getInteger("colony.test.port",43597) : 43597;
    static final Path PID = HERE.resolve("colony.pid");
    private static JWindow progress;
    private static ColonyMenu menu;
    private static void update(String message) {
        if (menu != null) {
            if (message == null) {
                menu.closeMenu();
                menu = null;
            } else {
                menu.showLaunchProgress("Survival", message.replace("<br>", " — "));
            }
            return;
        }
        SwingUtilities.invokeLater(()->{
            if(message==null){
                if(progress!=null)progress.dispose();
                progress=null;
                return;
            }
            if(progress==null)progress=new JWindow();
            JLabel label=new JLabel("<html><font size=5 color='#e9bc67'>Survival</font><br><br>"+message+"</html>");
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
                        Thread.sleep(700);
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
        if(ready()) throw new IOException("The colony server is already running on port "+PORT);
        Process proc=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","javaw.exe").toString(),
            "-Xmx2600m","-Dcolony=true","-Druneclash.guest=true","-cp",HERE.resolve("game-server-0.0.5-all.jar").toString(),"org.alter.game.Launcher")
            .directory(ALTER.resolve("game-server").toFile()).redirectOutput(HERE.resolve("server.log").toFile())
            .redirectError(HERE.resolve("server.err").toFile()).start();
        
            Runtime.getRuntime().addShutdownHook(new Thread(()->{if(proc.isAlive())proc.destroy();}));
        Files.writeString(PID,Long.toString(proc.pid()));
        for(int i=0;i<180&&proc.isAlive();i++){
            Thread.sleep(350);
            if(ready())return;
        }
        throw new IOException("Alter failed to start. Check rsprox/server.err.");
    }
    private static java.nio.channels.FileLock lock;
    public static void main(String[] args){
        try{
            boolean check=args.length!=0;
            boolean qaTest="1".equals(System.getenv("COLONY_TEST"));
            if(args.length==1 && "--menu-check".equals(args[0])){
                final ColonyMenu[] box=new ColonyMenu[1];
                SwingUtilities.invokeAndWait(()->{ box[0]=new ColonyMenu(HERE); });
                var m=box[0];
                m.captureScreenshot(HERE.resolve("qa-menu.png"));
                String id="qa-menu-"+java.util.UUID.randomUUID();
                SwingUtilities.invokeAndWait(m::showFounder);
                m.captureScreenshot(HERE.resolve("qa-new-world.png"));
                SwingUtilities.invokeAndWait(m::checkFounder);
                m.captureScreenshot(HERE.resolve("qa-founder.png"));
                SwingUtilities.invokeAndWait(m::checkSmall);
                m.captureScreenshot(HERE.resolve("qa-founder-small.png"));
                SwingUtilities.invokeAndWait(()->{
                    if(m.createWorldRecord(id,"QA Menu Test","")==null)throw new AssertionError("Founder draft");
                    m.dispose();
                });
                Path dir=HERE.resolve("saves").resolve(id);
                var props=new java.util.Properties();
                try(var reader=Files.newBufferedReader(dir.resolve("meta.properties"))){props.load(reader);}
                if(!"Aster".equals(props.getProperty("founder.name")) || !"10/10".equals(props.getProperty("hpSummary")))
                    throw new AssertionError("Founder metadata");
                Files.copy(dir.resolve("meta.properties"),HERE.resolve("qa-founder.properties"),StandardCopyOption.REPLACE_EXISTING);
                Files.delete(dir.resolve("meta.properties"));
                Files.delete(dir);
                System.out.println("ColonyMenu PASS");
                System.exit(0);
            }
            var draft = new Draft.Pick("Survivor",0,0,0);
            Path activeWorld = HERE.resolve("active-world.txt");
            Files.deleteIfExists(activeWorld);
            String qaWorld = System.getenv("COLONY_WORLD_ID");
            if(qaWorld != null && qaWorld.matches("[A-Za-z0-9_-]{1,64}")){
                Files.write(activeWorld, java.util.List.of(qaWorld, qaWorld, ""));
            }
            
            if(!check){
                lock=java.nio.channels.FileChannel.open(HERE.resolve("launch.lock"), StandardOpenOption.CREATE,StandardOpenOption.WRITE).tryLock();
                if(lock==null)throw new IOException("Already open.");
                if(!qaTest){
                    final ColonyMenu[] holder=new ColonyMenu[1];
                    SwingUtilities.invokeAndWait(()->{ holder[0]=new ColonyMenu(HERE); });
                    menu=holder[0];
                    ColonyMenu.WorldPick pick=menu.awaitChoice();
                    if(pick==null)System.exit(0);
                    Files.write(activeWorld,java.util.List.of(pick.id(),pick.name(),pick.seed()));
                    menu.showLaunchProgress(pick.name(),"Starting local world server...");
                }else{
                    update("Preparing Lumbridge…");
                }
                server();
                if(menu!=null)menu.showLaunchProgress(Files.readAllLines(activeWorld).get(1),"Starting 3D client...");
                else update("Starting the game client…<br>First launch downloads additional files.");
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
            System.out.println("Survival configured for local play.");
            if(check)System.exit(0);
            int port=service.allocatePort();
            var target=service.initializeHttpServer(port,local);
            // The private client uses .rlcustom and loads the local plug-in in developer mode.
            Path plugin=Path.of(System.getProperty("user.home"),".rlcustom","sideloaded-plugins","ColonyLocal.jar");
            Files.createDirectories(plugin.getParent());
            Path bundled=HERE.resolve("ColonyLocal.jar");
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
            if(args.length==0 && !"1".equals(System.getenv("COLONY_TEST")))JOptionPane.showMessageDialog(null,"Could not open Survival. "+e.getMessage()+"\nDetails are in rsprox/colony/client.log.","RuneClash",JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }
}

