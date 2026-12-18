package colony;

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

@PluginDescriptor(name="Survival local play", description="Enter Lumbridge as a temporary guest", hidden=true)
public final class ColonyLocalPlugin extends Plugin {
    @Inject private Client client;
    @Inject private net.runelite.client.config.ConfigManager configManager;
    @Inject private EventBus events;
    private EventBus.Subscriber stateListener;
    @Inject private ClientThread thread;
    private EventBus.Subscriber tick;
    private EventBus.Subscriber chatListener;
    private EventBus.Subscriber returnTooltips;
    @Inject private net.runelite.client.callback.Hooks hooks;
    @Inject private net.runelite.client.ui.overlay.OverlayManager overlays;
    @Inject private net.runelite.client.input.MouseManager mouse;
    @Inject private net.runelite.client.input.KeyManager keys;
    private PartyControls party;
    private ColonyAtmosphere atmosphere;
    private net.runelite.client.ui.overlay.Overlay loadingCover;
    @Inject private net.runelite.client.ui.DrawManager draw;
    private boolean enabled, joining, played;
    private String guest, ticket;
    private JRootPane root;
    private Component previous;
    private boolean fullscreen = true;
    private final JPanel cover = new JPanel(new GridBagLayout());
    private final JLabel status = new JLabel("Entering world...");
    private final JButton exit = new JButton("Close game");

    @Override protected void startUp() throws Exception {
        String local = System.getenv("COLONY_LAUNCH_DIR");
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
        Path menuSettings = Path.of(local, "menu-settings.properties");
        if (Files.isRegularFile(menuSettings)) {
            var props = new java.util.Properties();
            try (var reader = Files.newBufferedReader(menuSettings)) {
                props.load(reader);
                fullscreen = !"false".equalsIgnoreCase(props.getProperty("fullscreen", "true"));
            } catch (Exception ignored) {
            }
        }
        Path activeWorld = Path.of(local, "active-world.txt");
        if (Files.isRegularFile(activeWorld)) {
            List<String> wlines = Files.readAllLines(activeWorld);
            if (wlines.size() >= 2 && !wlines.get(1).isBlank()) {
                status.setText("Entering " + wlines.get(1).trim() + "...");
            }
        }
        configManager.setConfiguration("runelite", "blockExtraMouseButtons", false);
        configManager.setConfiguration("runelite", "wikiplugin", false);
        configManager.setConfiguration("wiki", "showWikiMinimapButton", false);
        configManager.setConfiguration("keyremapping", "cameraRemap", false);
        configManager.setConfiguration("keyremapping", "fkeyRemap", false);
        party=new PartyControls(client,Path.of(local),configManager,this::toggleFullscreen);
        atmosphere=new ColonyAtmosphere(client,party);
        loadingCover=new net.runelite.client.ui.overlay.Overlay(){
            {
                setPosition(net.runelite.client.ui.overlay.OverlayPosition.DYNAMIC);
                setLayer(net.runelite.client.ui.overlay.OverlayLayer.ALWAYS_ON_TOP);
            }
            @Override
            public Dimension render(Graphics2D g){
                if(played && client.getGameState()==GameState.LOGGED_IN)return null;
                int w=client.getCanvasWidth(),h=client.getCanvasHeight();
                if(w<=0||h<=0)return null;
                g.setColor(new Color(0x130e0c));
                g.fillRect(0,0,w,h);
                g.setFont(new Font("Georgia",Font.BOLD,34));
                g.setColor(new Color(0xffcf77));
                String title="Survival";
                int tw=g.getFontMetrics().stringWidth(title);
                g.drawString(title,(w-tw)/2,h/2-10);
                g.setFont(new Font("SansSerif",Font.PLAIN,15));
                g.setColor(new Color(0xd2ccb4));
                String sub=status.getText();
                int sw=g.getFontMetrics().stringWidth(sub);
                g.drawString(sub,(w-sw)/2,h/2+20);
                return null;
            }
        };
        overlays.add(loadingCover);
        overlays.add(atmosphere);
        overlays.add(party);
        hooks.registerRenderableDrawListener(party);
        keys.registerKeyListener(party);
        mouse.registerMouseListener(party.mouse);
        mouse.registerMouseWheelListener(party.wheel);
        PartyCheck check="1".equals(System.getenv("COLONY_TEST"))?new PartyCheck(party,draw,keys,mouse):null;
        tick=events.register(net.runelite.api.events.ClientTick.class,e->{
            party.frame();
            atmosphere.frame();
            if(check!=null)check.tick();
        },0f);
        enabled=true;
        stateListener=events.register(GameStateChanged.class,this::onGameStateChanged,0f);
        returnTooltips=events.register(net.runelite.api.events.BeforeRender.class,e->party.updateReturnTooltips(),0f);
        chatListener=events.register(net.runelite.api.events.ChatMessage.class,e->party.recordChat(e.getMessage()),0f);
        System.out.println("Survival: local play enabled.");
        SwingUtilities.invokeLater(this::prepareFullscreenAndCover);
        thread.invokeLater(this::begin);
    }

    private void prepareFullscreenAndCover() {
        applyFullscreen(fullscreen, true);
        showCover();
    }

    private void toggleFullscreen() {
        fullscreen = !fullscreen;
        SwingUtilities.invokeLater(() -> applyFullscreen(fullscreen, false));
    }

    private void applyFullscreen(boolean full, boolean preShow) {
        Window window = SwingUtilities.getWindowAncestor(client.getCanvas());
        if (!(window instanceof JFrame frame)) return;
        if (preShow && !frame.isDisplayable()) {
            JRootPane rp = frame.getRootPane();
            rp.putClientProperty("JRootPane.useWindowDecorations", Boolean.FALSE);
            rp.setWindowDecorationStyle(JRootPane.NONE);
            frame.setUndecorated(true);
        }
        JMenuBar menuBar = frame.getJMenuBar();
        if (menuBar != null) menuBar.setVisible(!full);
        if (frame.getContentPane() instanceof JComponent jc && full) {
            jc.setBorder(null);
        }
        GraphicsConfiguration gc = frame.getGraphicsConfiguration();
        Rectangle screen = gc != null ? gc.getBounds() : new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
        if (full) {
            frame.setExtendedState(Frame.NORMAL);
            frame.setBounds(screen);
        } else {
            int w = Math.min(1280, Math.max(800, screen.width - 80));
            int h = Math.min(760, Math.max(600, screen.height - 80));
            frame.setExtendedState(Frame.NORMAL);
            frame.setBounds(screen.x + (screen.width - w) / 2, screen.y + (screen.height - h) / 2, w, h);
        }
        frame.revalidate();
        if (thread != null) {
            thread.invokeLater(() -> client.invalidateStretching(true));
        }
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
        JLabel heading=new JLabel("Survival");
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
        System.out.println("Survival: requesting local entry.");
        client.setGameState(GameState.LOGGING_IN);
    }

    private void onGameStateChanged(GameStateChanged event){
        if(!enabled)return;
        switch(event.getGameState()){
            case LOGIN_SCREEN:
                if(!joining && !played)thread.invokeLater(this::begin);
                else if (played && party != null && party.logoutRequested && !"1".equals(System.getenv("COLONY_TEST"))) {
                    SwingUtilities.invokeLater(() -> {
                        Window w = SwingUtilities.getWindowAncestor(client.getCanvas());
                        if (w != null) w.dispose();
                        System.exit(0);
                    });
                }
                else SwingUtilities.invokeLater(()->{
                    if(root==null)return;
                    status.setText(played?"Disconnected from the local server. Reopen Survival to reconnect.":"Could not join. Please reopen Survival.");
                    exit.setVisible(true);
                    root.setGlassPane(cover);cover.setVisible(true);
                });
                break;
            case LOGGED_IN:
                played=true;
                SwingUtilities.invokeLater(()->{
                    hideCover();
                    applyFullscreen(fullscreen, false);
                });
                System.out.println("Survival: game world ready.");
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
        if(tick!=null)events.unregister(tick);
        if(loadingCover!=null){
            overlays.remove(loadingCover);
        }
        if(atmosphere!=null){
            overlays.remove(atmosphere);
            thread.invokeLater(()->client.setSkyboxColor(0));
        }
        if(party!=null){
            keys.unregisterKeyListener(party);mouse.unregisterMouseListener(party.mouse);
            mouse.unregisterMouseWheelListener(party.wheel);
            hooks.unregisterRenderableDrawListener(party);overlays.remove(party);
            thread.invokeLater(()->client.setCameraMode(0));
        }
        enabled=false;
        if(stateListener!=null)events.unregister(stateListener);
        if(returnTooltips!=null)events.unregister(returnTooltips);
        if(chatListener!=null)events.unregister(chatListener);
        SwingUtilities.invokeLater(this::hideCover);
    }
}




