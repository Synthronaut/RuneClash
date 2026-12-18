package local;

import java.awt.*;
import java.nio.file.*;
import java.util.List;
import javax.inject.Inject;
import javax.swing.*;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

@PluginDescriptor(name="RuneClash local play", description="Enter the local draft as a temporary guest", hidden=true)
public final class RuneClashLocalPlugin extends Plugin {
    @Inject private Client client;
    @Inject private net.runelite.client.config.ConfigManager configManager;
    @Inject private EventBus events;
    private EventBus.Subscriber stateListener;
    @Inject private ClientThread thread;
    @Inject private net.runelite.client.callback.Hooks hooks;
    @Inject private net.runelite.client.ui.overlay.OverlayManager overlays;
    @Inject private net.runelite.client.input.MouseManager mouse;
    @Inject private net.runelite.client.input.KeyManager keys;
    private TacticalMap map;
    private EventBus.Subscriber click,tick;
    private BattleFog fog;
    private boolean enabled, joining, played;
    private String guest, ticket;
    private JRootPane root;
    private Component previous;
    private final JPanel cover = new JPanel(new GridBagLayout());
    private final JLabel status = new JLabel("Joining your local match");
    private final JButton exit = new JButton("Close game");

    @Override protected void startUp() throws Exception {
        String local = System.getenv("RUNECLASH_LAUNCH_DIR");
        if (local == null) return;
        Path invite = Path.of(local,"local-play.ticket");
        if (!Files.isRegularFile(invite)) return;
        List<String> lines = Files.readAllLines(invite);
        if (lines.size()!=8 || !lines.get(0).matches("[0-9]{4,5}") ||
            !lines.get(1).matches("Guest[0-9]{6}") || !lines.get(2).matches("[a-f0-9]{20}")) return;
        String config = "--jav_config=http://127.0.0.1:"+lines.get(0)+"/javconfig.ws";
        if (!java.util.Arrays.asList(System.getProperty("sun.java.command","").split(" ")).contains(config)) return;
        if (Math.abs(System.currentTimeMillis()-Long.parseLong(lines.get(3))) > 180000L) return;
        guest=lines.get(1);
        ticket=lines.get(2);
        Files.writeString(Path.of(local,"game-client.pid"),guest+" "+ProcessHandle.current().pid());
        // This client runs in the dedicated RuneClash .rlcustom profile.
        configManager.setConfiguration("grounditems","priceDisplayMode","OFF");
        map=new TacticalMap(client);
        fog=new BattleFog(client,map);
        overlays.add(fog);overlays.add(fog.minimap);hooks.registerRenderableDrawListener(fog);
        overlays.add(map);
        mouse.registerMouseListener(map.mouse);keys.registerKeyListener(map);
        click=events.register(net.runelite.api.events.MenuOptionClicked.class,map::click,1f);
        tick=events.register(net.runelite.api.events.ClientTick.class,e->{
            if(client.getGameState()==GameState.LOGGED_IN)map.filterBook();
        },0f);
        enabled=true;
        stateListener=events.register(GameStateChanged.class,this::onGameStateChanged,0f);
        System.out.println("RuneClash: local play enabled.");
        SwingUtilities.invokeLater(this::showCover);
        thread.invokeLater(this::begin);
    }

    private void showCover() {
        if (!enabled || played) return;
        root=SwingUtilities.getRootPane(client.getCanvas());
        if (root==null) return;
        previous=root.getGlassPane();
        cover.setBackground(new Color(32,29,25));
        cover.setOpaque(true);
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridx=0; cell.insets=new Insets(6,8,6,8);
        JLabel heading=new JLabel("RuneClash");
        heading.setForeground(new Color(255,180,67));
        heading.setFont(new Font(Font.SERIF,Font.BOLD,34));
        status.setForeground(new Color(240,221,183));
        cover.add(heading,cell); cover.add(status,cell);
        exit.setVisible(false);
        exit.addActionListener(e->{
            Window frame=SwingUtilities.getWindowAncestor(cover);
            if(frame!=null)frame.dispatchEvent(new java.awt.event.WindowEvent(frame,java.awt.event.WindowEvent.WINDOW_CLOSING));
        });
        cover.add(exit,cell);
        root.setGlassPane(cover); cover.setVisible(true);
    }

    private void begin(){
        if(!enabled || joining || played || client.getGameState()!=GameState.LOGIN_SCREEN)return;
        joining=true;
        // Only the short-lived guest identity is used with the local game protocol.
        client.setUsername(guest);
        client.setPassword(ticket);
        ticket=null;
        System.out.println("RuneClash: requesting the local draft.");
        client.setGameState(GameState.LOGGING_IN);
    }

    private void onGameStateChanged(GameStateChanged event){
        if(!enabled)return;
        switch(event.getGameState()){
            case LOGIN_SCREEN:
                if(!joining && !played)thread.invokeLater(this::begin);
                else SwingUtilities.invokeLater(()->{
                    if(root==null)return;
                    status.setText(played?"Disconnected from the local server. Reopen RuneClash to reconnect.":"Could not join. Please reopen RuneClash.");
                    exit.setVisible(true);
                    root.setGlassPane(cover);cover.setVisible(true);
                });
                break;
            case LOGGED_IN:
                played=true;
                SwingUtilities.invokeLater(this::hideCover);
                System.out.println("RuneClash: game world ready.");
                break;
            default: break;
        }
    }

    private void hideCover(){
        if(root!=null && root.getGlassPane()==cover){
            cover.setVisible(false);
            root.setGlassPane(previous);
        }
    }
    @Override protected void shutDown(){
        if(fog!=null){
            hooks.unregisterRenderableDrawListener(fog);overlays.remove(fog);overlays.remove(fog.minimap);fog=null;
        }
        if(map!=null){
            mouse.unregisterMouseListener(map.mouse);keys.unregisterKeyListener(map);
            overlays.remove(map);events.unregister(click);events.unregister(tick);
        }
        enabled=false;
        if(stateListener!=null)events.unregister(stateListener);
        SwingUtilities.invokeLater(this::hideCover);
    }
}
