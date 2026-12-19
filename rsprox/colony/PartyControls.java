package colony;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.callback.Hooks;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseWheelListener;
import net.runelite.client.ui.overlay.*;

// All camera and scene access runs on the game thread. UI input records intent only.
final class PartyControls extends Overlay implements KeyListener, Hooks.RenderableDrawListener {
    final Client c;
    final Path folder;
    final ConfigManager configManager;
    final Runnable onToggleFullscreen;
    final ColonyHotkeys hotkeys;
    final SettlementBuild build = new SettlementBuild(this);
    final GatheringMap work = new GatheringMap(this);

    record Member(long id, String name, int x, int y, String task, int legs, int goalX, int goalY, int hp, int maxHp, boolean manual, String background, int affinity, int firstFocus, int secondFocus) {}
    record MemberStats(int freeSlots, int wc, int fish, int cook, int mine, int smith, int construction,
                       int atk, int str, int def, int rng, int mag, int pray, String weapon) {}
    record ClockState(long ticks, int minuteOfDay, int totalDay, String season, int dayOfSeason, int year, String phase) {}
    record WeatherState(String current, String next, long remainingTicks) {}
    record FallenMember(long id, String name, int x, int y, String cause, String affinitySkill,
                        int memorialXp, boolean visited, boolean bonesRecovered, int diedDay, String diedTime) {}

    volatile Member[] members = new Member[0];
    volatile FallenMember[] fallen = new FallenMember[0];
    volatile int hudStart, survivorsTabStart;
    String[] encounter = {};
    MemberStats[] stats = new MemberStats[0];
    volatile ClockState clock;
    volatile Rectangle survivorsTabRect;
    volatile WeatherState weather;
    volatile Rectangle timePill, dayPill, yearPill, pausePill, mapPill, savePill, calendarRect, hotkeysSettingsRect, baseTetherSettingsRect, logoutButtonRect;
    volatile boolean calendarOpen, baseTether, logoutRequested;
    private final Color[] colors = {new Color(0xffd574), new Color(0x68eded), new Color(0xe7acff)};
    final Queue<Runnable> input = new ConcurrentLinkedQueue<>();
    final java.util.Deque<String> recentChat = new ConcurrentLinkedDeque<>();
    private final Set<Character> consumedChars = ConcurrentHashMap.newKeySet();

    void recordChat(String msg) {
        if (msg == null || msg.isEmpty()) return;
        recentChat.addLast(msg);
        while (recentChat.size() > 40) recentChat.pollFirst();
    }
    private final Map<Integer, ColonyHotkeys.Action> activeKeyPans = new ConcurrentHashMap<>();
    private final Map<Integer, ColonyHotkeys.Action> activeMousePans = new ConcurrentHashMap<>();

    int selected, serverSelection;
    Color color(int i){
        long id=members[i].id();
        return id<=3?colors[(int)id-1]:Color.getHSBColor((float)((id*.61803398875)%1),.48f,1f);
    }
    private int index(long id){
        for(int i=0;i<members.length;i++)if(members[i].id()==id)return i;
        return -1;
    }
    private void reveal(){
        hudStart=Math.min(Math.max(0,members.length-3),Math.max(selected-2,Math.min(selected,hudStart)));
        work.reveal(selected);
    }
    long lastTime, readAt, panAt, seq, waitFor, ack;
    double wx, wy;
    String session = "", lastData = "", message = "", warning = "";
    boolean free, patrol, paused;
    volatile boolean ready, active, typing, dialogOpen;
    volatile int generation;

    PartyControls(Client c, Path folder) {
        this(c, folder, null, null);
    }

    PartyControls(Client c, Path folder, ConfigManager configManager, Runnable onToggleFullscreen) {
        this.c = c;
        this.folder = folder;
        this.configManager = configManager;
        this.onToggleFullscreen = onToggleFullscreen;
        this.hotkeys = new ColonyHotkeys(folder);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPosition(OverlayPosition.DYNAMIC);
    }

    @Override
    public boolean draw(Renderable r, boolean ui) {
        return r != c.getLocalPlayer();
    }

    private void read() {
        try {
            String data = Files.readString(folder.resolve("party.txt"));
            if (data.equals(lastData)) return;
            String[] f = data.split("[|]", -1);
            if (f.length < 15 || !"roster2".equals(f[5])) return;
            String[] rows=f[6].isEmpty()?new String[0]:f[6].split(";");
            String[] info=f[13].isEmpty()?new String[0]:f[13].split(";");
            if(rows.length!=info.length)return;
            Member[] roster=new Member[rows.length];
            MemberStats[] details=new MemberStats[rows.length];
            long current=Long.parseLong(f[2]);
            int activeIndex=-1;
            for(int i=0;i<rows.length;i++){
                String[] r=rows[i].split(",",-1), d=info[i].split(",",-1);
                if(r.length!=16||d.length!=15||!r[0].equals(d[0]))return;
                long id=Long.parseLong(r[0]);
                if(id==current)activeIndex=i;
                roster[i]=new Member(id,r[1],Integer.parseInt(r[2]),Integer.parseInt(r[3]),r[4],
                    Integer.parseInt(r[6]),Integer.parseInt(r[7]),Integer.parseInt(r[8]),Integer.parseInt(r[9]),
                    Integer.parseInt(r[10]),r[11].equals("1"),r[12],Integer.parseInt(r[13]),Integer.parseInt(r[14]),Integer.parseInt(r[15]));
                details[i]=new MemberStats(Integer.parseInt(d[1]),Integer.parseInt(d[2]),Integer.parseInt(d[3]),Integer.parseInt(d[4]),Integer.parseInt(d[5]),Integer.parseInt(d[6]),Integer.parseInt(d[7]),Integer.parseInt(d[8]),Integer.parseInt(d[9]),Integer.parseInt(d[10]),Integer.parseInt(d[11]),Integer.parseInt(d[12]),Integer.parseInt(d[13]),d[14]);
            }
            if(rows.length>0&&activeIndex<0)return;
            long prev=members.length==0?0:members[selected].id;
            boolean fresh=!session.equals(f[0]);
            work.read(f);
            encounter=f[7].split(",",-1);
            if (f.length >= 15 && !f[14].isEmpty()) {
                String[] cl = f[14].split(",", -1);
                if (cl.length >= 7) {
                    clock = new ClockState(
                        Long.parseLong(cl[0]),
                        Integer.parseInt(cl[1]),
                        Integer.parseInt(cl[2]),
                        cl[3],
                        Integer.parseInt(cl[4]),
                        Integer.parseInt(cl[5]),
                        cl[6]
                    );
                }
            }
            if (f.length >= 16 && !f[15].isEmpty()) {
                String[] wt = f[15].split(",", -1);
                if (wt.length >= 3) {
                    weather = new WeatherState(wt[0], wt[1], Long.parseLong(wt[2]));
                }
            }
            ack = Long.parseLong(f[1]);
            serverSelection=activeIndex;
            // A lost survivor may shift the rows under a queued map click.
            boolean shrunk=roster.length<members.length;
            if(shrunk||fresh)input.clear();
            members=roster;
            stats=details;
            if(fresh)waitFor=0;
            int intended=index(prev);
            selected=Math.max(0,ack<waitFor&&intended>=0?intended:activeIndex);
            if(roster.length>0&&(fresh||prev!=roster[selected].id)){
                generation++;free=patrol=ready=false;reveal();
            }
            if(shrunk&&roster.length>0)reveal();
            if(roster.length==0){active=ready=false;hudStart=0;}
            if (!session.equals(f[0])) {
                session = UUID.fromString(f[0]).toString();
                seq = ack;
            }
            paused = f[3].equals("1");
            if(f.length>17)build.read(f[17],fresh);
            baseTether = f.length >= 17 && "1".equals(f[16]);
            FallenMember[] parsedFallen = new FallenMember[0];
            for (int fi = 18; fi + 1 < f.length; fi++) {
                if ("fallen".equals(f[fi])) {
                    String rawFallen = f[fi + 1];
                    if (!rawFallen.isEmpty()) {
                        String[] fRows = rawFallen.split(";");
                        List<FallenMember> fl = new ArrayList<>(fRows.length);
                        for (String row : fRows) {
                            String[] cParts = row.split(",", -1);
                            if (cParts.length >= 11) {
                                fl.add(new FallenMember(
                                    Long.parseLong(cParts[0]),
                                    cParts[1],
                                    Integer.parseInt(cParts[2]),
                                    Integer.parseInt(cParts[3]),
                                    cParts[4],
                                    cParts[5],
                                    Integer.parseInt(cParts[6]),
                                    "1".equals(cParts[7]),
                                    "1".equals(cParts[8]),
                                    Integer.parseInt(cParts[9]),
                                    cParts[10]
                                ));
                            }
                        }
                        parsedFallen = fl.toArray(new FallenMember[0]);
                    }
                    break;
                }
            }
            fallen = parsedFallen;
            message = f[4];
            lastData = data;
        } catch (IOException | NumberFormatException ignored) {
        }
    }

    long send(String op, int x, int y) {
        return sendFor(selected, op, x, y);
    }

    long sendFor(int slot, String op, int x, int y) {
        if (session.isEmpty() || slot<0 || slot>=members.length) return 0;
        long id = ++seq;
        String file = session + "-" + String.format(Locale.ROOT, "%012d", id);
        try {
            Path tmp = folder.resolve(file + ".tmp");
            Files.writeString(tmp, id + " " + op + " " + members[slot].id + " " + x + " " + y);
            Files.move(tmp, folder.resolve(file + ".order"), StandardCopyOption.ATOMIC_MOVE);
            warning = "";
            return id;
        } catch (IOException e) {
            warning = "Order failed";
            return 0;
        }
    }

    void focus(int i) {
        if(i<0||i>=members.length)return;
        if (c.isMenuOpen() || c.getDraggedWidget() != null) return;
        if (c.isWidgetSelected()) c.setWidgetSelected(false);
        int previous = selected;
        selected = i;
        sentX = sentY = -1;
        patrol = free = ready = false;
        generation++;
        waitFor = send("focus", 0, 0);
        if (waitFor == 0) selected = previous;
        reveal();
    }

    private boolean isPanAction(ColonyHotkeys.Action a) {
        return a == ColonyHotkeys.Action.PAN_UP || a == ColonyHotkeys.Action.PAN_DOWN
            || a == ColonyHotkeys.Action.PAN_LEFT || a == ColonyHotkeys.Action.PAN_RIGHT;
    }

    private void applyPanStep(ColonyHotkeys.Action dir, double distance) {
        if (!ready) return;
        double yaw = c.getCameraYaw() * Math.PI / 1024;
        double dx = dir == ColonyHotkeys.Action.PAN_RIGHT ? 1 : dir == ColonyHotkeys.Action.PAN_LEFT ? -1 : 0;
        double dy = dir == ColonyHotkeys.Action.PAN_UP ? 1 : dir == ColonyHotkeys.Action.PAN_DOWN ? -1 : 0;
        wx += distance * (dx * Math.cos(yaw) - dy * Math.sin(yaw));
        wy += distance * (dy * Math.cos(yaw) + dx * Math.sin(yaw));
        free = true;
    }

    private boolean triggerAction(ColonyHotkeys.Action action) {
        if (action == null) return false;
        if (isPanAction(action)) {
            input.add(() -> applyPanStep(action, 1.0));
            return true;
        }
        switch (action) {
            case SURVIVOR_1 -> input.add(() -> focus(0));
            case SURVIVOR_2 -> input.add(() -> focus(1));
            case SURVIVOR_3 -> input.add(() -> focus(2));
            case SURVIVOR_4 -> input.add(() -> focus(3));
            case SURVIVOR_5 -> input.add(() -> focus(4));
            case SURVIVOR_6 -> input.add(() -> focus(5));
            case SURVIVOR_7 -> input.add(() -> focus(6));
            case SURVIVOR_8 -> input.add(() -> focus(7));
            case SURVIVOR_9 -> input.add(() -> focus(8));
            case CAMERA_RETURN -> input.add(() -> focus(selected));
            case PATROL -> input.add(() -> patrol = !patrol);
            case STOP -> input.add(() -> { patrol = false; send("stop", 0, 0); });
            case TOGGLE_AUTO -> input.add(() -> send("auto", 0, 0));
            case PAUSE -> input.add(() -> send("pause", 0, 0));
            case WORLD_MAP -> input.add(() -> send("map", 0, 0));
            case TAB_ORDERS -> input.add(() -> { work.tab = GatheringMap.Tab.ORDERS; send("map", 1, 0); });
            case TAB_SETTLEMENT -> input.add(() -> { work.tab = GatheringMap.Tab.SETTLEMENT; send("map", 1, 0); });
            case TAB_SURVIVORS -> input.add(() -> { work.tab = GatheringMap.Tab.SURVIVORS; send("map", 1, 0); });
            case HOTKEY_MENU -> hotkeys.toggleOpen();
            case TOGGLE_FULLSCREEN -> {
                if (onToggleFullscreen != null) onToggleFullscreen.run();
            }
            case CANCEL -> {
                if (hotkeys.open) {
                    hotkeys.close();
                    return true;
                }
                if (calendarOpen) {
                    calendarOpen = false;
                    return true;
                }
                if (patrol || work.marking || work.exploring || work.first != null) {
                    input.add(() -> {
                        patrol = false;
                        work.marking = false;
                        work.exploring = false;
                        work.first = null;
                    });
                    return true;
                }
                return false;
            }
            default -> {
                Integer tabId = hotkeys.tabIdFor(action);
                if (tabId == null) return false;
                input.add(() -> send("tab", tabId, 0));
            }
        }
        return true;
    }

    @Override
    public void keyPressed(KeyEvent e) {
        if (!active) return;
        if (hotkeys.open) {
            if (hotkeys.isCapturing()) {
                hotkeys.handleCaptureKey(e);
                e.consume();
                return;
            }
            ColonyHotkeys.Action act = hotkeys.matchKey(e);
            if (act == ColonyHotkeys.Action.HOTKEY_MENU || act == ColonyHotkeys.Action.CANCEL || e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                hotkeys.close();
            }
            e.consume();
            return;
        }
        ColonyHotkeys.Action sideKey=hotkeys.matchKey(e);
        if(build.open && sideKey!=null && hotkeys.tabIdFor(sideKey)!=null){
            input.add(()->build.leave(false));
            triggerAction(sideKey);e.consume();return;
        }
        if(build.open && (build.editing || !isPanAction(hotkeys.matchKey(e)))){
            int code=e.getKeyCode();char ch=e.getKeyChar();
            input.add(()->build.key(code,ch));e.consume();return;
        }
        if (typing && !build.open) return;
        if (dialogOpen && !build.open) {
            int code = e.getKeyCode();
            if (code == KeyEvent.VK_SPACE || (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_9) || code == KeyEvent.VK_ESCAPE) {
                return;
            }
        }
        ColonyHotkeys.Action act = hotkeys.matchKey(e);
        if (act == null) return;
        if (isPanAction(act)) {
            boolean fresh = activeKeyPans.put(e.getKeyCode(), act) == null;
            if (fresh) triggerAction(act);
            if (e.getKeyChar() != KeyEvent.CHAR_UNDEFINED) consumedChars.add(e.getKeyChar());
            e.consume();
            return;
        }
        if (triggerAction(act)) {
            if (e.getKeyChar() != KeyEvent.CHAR_UNDEFINED) consumedChars.add(e.getKeyChar());
            e.consume();
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        ColonyHotkeys.Action removed = activeKeyPans.remove(e.getKeyCode());
        if (e.getKeyChar() != KeyEvent.CHAR_UNDEFINED) consumedChars.remove(e.getKeyChar());
        if (removed != null || hotkeys.open) e.consume();
    }

    @Override
    public void keyTyped(KeyEvent e) {
        if (hotkeys.open || build.open) {
            e.consume();
            return;
        }
        if (dialogOpen && !build.open) {
            char ch = e.getKeyChar();
            if (ch == ' ' || (ch >= '1' && ch <= '9')) return;
        }
        if (!typing && e.getKeyChar() != KeyEvent.CHAR_UNDEFINED && consumedChars.contains(e.getKeyChar())) {
            e.consume();
        }
    }

    @Override
    public void focusLost() {
        activeKeyPans.clear();
        activeMousePans.clear();
        consumedChars.clear();
    }

    private int hudBarY() {
        boolean hasWood = work.plans[0] != null && (work.plans[0].target() > 0 || work.plans[1].target() > 0);
        return hasWood ? 147 : 121;
    }

    final MouseAdapter mouse = new MouseAdapter() {
        boolean caught;

        @Override
        public MouseEvent mousePressed(MouseEvent e) {
            caught = false;
            if (!active) return e;
            int x = e.getX(), y = e.getY(), btn = e.getButton();

            if (hotkeys.open) {
                if (hotkeys.isCapturing()) {
                    hotkeys.handleCaptureMouse(e);
                } else {
                    hotkeys.handleMousePressed(x, y, btn);
                }
                caught = true;
                e.consume();
                return e;
            }

            if(build.open && btn==1 && build.otherTab(x,y)){
                input.add(()->build.leave(false));
                return e;
            }
            if(build.open || (btn==1 && ready && work.view==null && build.button.contains(x,y))){
                if(btn==2)return e;
                input.add(()->build.click(x,y,btn));
                caught=true;e.consume();return e;
            }
            // Extra mouse buttons (Mouse 4+) & bound Middle/extra buttons
            if (btn != MouseEvent.BUTTON1 && btn != MouseEvent.BUTTON3) {
                ColonyHotkeys.Action act = hotkeys.matchMouse(e);
                if (act != null) {
                    if (isPanAction(act)) {
                        if (activeMousePans.put(btn, act) == null) triggerAction(act);
                    } else {
                        triggerAction(act);
                    }
                    caught = true;
                    e.consume();
                    return e;
                }
                if (btn >= 4) {
                    e.consume();
                }
                return e;
            }

            if (!ready && btn == MouseEvent.BUTTON3) {
                e.consume();
                return e;
            }
            if (btn != MouseEvent.BUTTON1) return e;

            final int g = generation;
            if (menu) return e;
            if (work.view != null) {
                if (!work.captures(x, y, e.isShiftDown())) return e;
                caught = true;
                e.consume();
                return e;
            }

            // Repurposed native bottom chatbar buttons & calendar popover
            Rectangle tp = timePill, dp = dayPill, yp = yearPill, pp = pausePill, mp = mapPill, sp = savePill, cr = calendarRect;
            if ((tp != null && tp.contains(x, y)) || (dp != null && dp.contains(x, y)) || (yp != null && yp.contains(x, y))) {
                calendarOpen = !calendarOpen;
                caught = true;
                e.consume();
                return e;
            }
            if (pp != null && pp.contains(x, y)) {
                input.add(() -> send("pause", 0, 0));
                caught = true;
                e.consume();
                return e;
            }
            if (mp != null && mp.contains(x, y)) {
                input.add(() -> send("map", 0, 0));
                caught = true;
                e.consume();
                return e;
            }
            if (sp != null && sp.contains(x, y)) {
                input.add(() -> send("save", 0, 0));
                caught = true;
                e.consume();
                return e;
            }
            if (calendarOpen && cr != null && cr.contains(x, y)) {
                caught = true;
                e.consume();
                return e;
            }
            if (calendarOpen) {
                calendarOpen = false;
            }
            Rectangle hr = hotkeysSettingsRect;
            if (hr != null && hr.contains(x, y)) {
                hotkeys.toggleOpen();
                caught = true;
                e.consume();
                return e;
            }
            Rectangle loRect = logoutButtonRect;
            if (loRect != null && loRect.contains(x, y)) {
                logoutRequested = true;
                return e;
            }
            Rectangle sr = survivorsTabRect;
            if (sr != null && sr.contains(x, y)) {
                int relY = y - (sr.y + 38);
                Member[] shown = members;
                if (relY >= 0) {
                    int idx = survivorsTabStart + relY / 26;
                    if (idx >= 0 && idx < shown.length) {
                        long targetId = shown[idx].id;
                        input.add(() -> focus(index(targetId)));
                    }
                }
                caught = true;
                e.consume();
                return e;
            }

            if (ready) {
                if (!inViewport(x, y) || overHud(x, y)) return e;
                // Pass all non-patrol viewport left-clicks straight through to RuneLite
                // so native Red-X / Yellow-X actions work without hover race conditions.
                if (!patrol) return e;
                input.add(() -> {
                    if (g == generation && ready) order(x, y);
                });
            }
            caught = true;
            e.consume();
            return e;
        }

        @Override
        public MouseEvent mouseReleased(MouseEvent e) {
            activeMousePans.remove(e.getButton());
            if (caught && e.getButton() == MouseEvent.BUTTON1) {
                caught = false;
                e.consume();
            } else if (e.getButton() >= 4) {
                e.consume();
            }
            return e;
        }
    };

    final MouseWheelListener wheel = new MouseWheelListener() {
        @Override
        public MouseWheelEvent mouseWheelMoved(MouseWheelEvent e) {
            if (active && hotkeys.open) {
                hotkeys.handleMouseWheel(e.getX(), e.getY(), e.getWheelRotation());
                e.consume();
            } else if(active){
                int x=e.getX(), y=e.getY(), step=e.getWheelRotation();
                var v=work.view;
                if(v!=null&&v.panel(x,y)&&work.tab==GatheringMap.Tab.SURVIVORS){
                    input.add(()->work.scroll(step));e.consume();
                }else if(survivorsTabRect != null && survivorsTabRect.contains(x, y)){
                    int maxStart = Math.max(0, members.length - 8);
                    survivorsTabStart = Math.max(0, Math.min(maxStart, survivorsTabStart + step));
                    e.consume();
                }
            }
            return e;
        }
    };

    volatile int left, top, right, bottom, canvasW, canvasH;
    volatile boolean menu, resized, equipmentDetails;
    private volatile List<Rectangle> hudRects = List.of();

    boolean overHud(int x, int y) {
        if (menu || equipmentDetails || hotkeys.open) return true;
        Rectangle tp = timePill, dp = dayPill, yp = yearPill, pp = pausePill, mp = mapPill, sp = savePill, cr = calendarRect;
        if (tp != null && tp.contains(x, y)) return true;
        if (dp != null && dp.contains(x, y)) return true;
        if (yp != null && yp.contains(x, y)) return true;
        if (pp != null && pp.contains(x, y)) return true;
        if (mp != null && mp.contains(x, y)) return true;
        if (sp != null && sp.contains(x, y)) return true;
        if (calendarOpen && cr != null && cr.contains(x, y)) return true;
        if (!resized) return false;
        List<Rectangle> rects = hudRects;
        if (!rects.isEmpty()) {
            for (Rectangle r : rects) {
                if (r.contains(x, y)) return true;
            }
            return false;
        }
        return (x >= right - 255 && (y < top + 200 || y >= bottom - 355))
            || (x < left + 526 && y >= bottom - 180)
            || (y >= bottom - 44 && x >= right - 485);
    }

    boolean inViewport(int x, int y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    private void order(int x, int y) {
        if (c.isMenuOpen() || c.getGameState() != GameState.LOGGED_IN) return;
        java.awt.Point tile=pickTile(x,y);
        if(tile==null){warning="No visible tile";return;}
        send(patrol?"patrol":"walk",tile.x,tile.y);
        patrol=false;
    }
    java.awt.Point pickTile(int x,int y){
        // Resolve the clicked surface against the live native projection, including slope and yaw.
        int bx = c.getBaseX(), by = c.getBaseY();
        for (int r = 0; r <= 32; r++)
            for (int i = -r; i <= r; i++)
                for (int j = -r; j <= r; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
                    int a = (int) Math.round(wx) + i, b = (int) Math.round(wy) + j;
                    if (a <= bx || a >= bx + 103 || b <= by || b >= by + 103) continue;
                    LocalPoint tile = LocalPoint.fromWorld(c, a, b);
                    if (tile == null) continue;
                    Polygon poly = Perspective.getCanvasTilePoly(c, tile);
                    if (poly != null && poly.contains(x, y)) {
                        return new java.awt.Point(a,b);
                    }
                }
        return null;
    }

    int warmup = 0;
    int sentX = -1, sentY = -1;
    int lastCompW = -1, lastCompH = -1;

    private boolean isVisible(int g, int ch) {
        Widget w = c.getWidget(g, ch);
        return w != null && !w.isHidden();
    }

    private void addVisibleWidget(List<Rectangle> rects, int group, int child) {
        Widget w = c.getWidget(group, child);
        if (w != null && !w.isHidden()) {
            Rectangle b = w.getBounds();
            if (b != null && !b.isEmpty()) rects.add(b);
        }
    }

    private void updateHudAndTyping() {
        boolean keyRemap = configManager != null && "true".equalsIgnoreCase(configManager.getConfiguration("runelite", "keyremappingplugin"));
        Widget chatParent = c.getWidget(162, 0);
        Widget chatInput = c.getWidget(162, 58);
        Widget report = c.getWidget(553, 0);
        String chatText = (chatInput != null && !chatInput.isHidden()) ? chatInput.getText() : null;
        boolean chatLocked = keyRemap && chatText != null && chatText.contains("Press Enter to Chat");
        boolean chatTyping = keyRemap && chatParent != null && chatParent.getOnKeyListener() != null && report == null
            && chatText != null && !chatLocked && chatText.contains("*");
        typing = chatTyping
            || c.getVarcIntValue(190) == 1
            || c.getVarcIntValue(435) == 1;

        List<Rectangle> rects = new ArrayList<>();
        // Classic Resizable (161 = ToplevelOsrsStretch)
        addVisibleWidget(rects, 161, 95); // minimap & orbs
        addVisibleWidget(rects, 161, 97); // top/bottom stones + side panel parent
        // Resizable Modern fallback (164 = ToplevelPreEoc)
        if (rects.isEmpty()) {
            addVisibleWidget(rects, 164, 92);
            addVisibleWidget(rects, 164, 96);
        }
        // Chatbox: respect transparent click-through when no dialog is open
        boolean transparentChat = c.getVarbitValue(4608) == 1;
        boolean clickThrough = c.getVarbitValue(2570) == 0;
        Widget chatDisplay = c.getWidget(162, 57);
        boolean dlg = isVisible(231, 0) || isVisible(217, 0) || isVisible(219, 0)
            || isVisible(229, 0) || isVisible(193, 0);
        dialogOpen = dlg;
        boolean chatOpen = chatDisplay != null && !chatDisplay.isHidden();
        if (transparentChat && clickThrough && chatOpen && !dlg) {
            addVisibleWidget(rects, 162, 1); // chat filter tabs bar only
        } else {
            addVisibleWidget(rects, 162, 0); // full chatbox
        }
        hudRects = rects;
    }

    void frame() {
        if (c.getGameState() != GameState.LOGGED_IN || c.getLocalPlayer() == null) {
            active = ready = typing = false;
            activeKeyPans.clear();
            activeMousePans.clear();
            return;
        }
        long now = System.nanoTime();
        double dt = Math.min(.08, (now - lastTime) / 1e9);
        lastTime = now;
        if (now > readAt) {
            readAt = now + 80000000L;
            read();
        }
        if (members.length==0) return;
        active = true;
        // Keep native OSRS cameraMode=0 at all times: RuneLite's client maps cameraMode=1
        // to getOculusOrbState()!=0 and strips all 27 world interaction menu options every tick.
        if (c.getCameraMode() != 0) c.setCameraMode(0);
        work.frame();
        menu = c.isMenuOpen();
        resized = c.isResized();
        var detail = c.getWidget(84, 24);
        equipmentDetails = (detail != null && !detail.isHidden())
            || isVisible(119, 0) || isVisible(860, 0) || isVisible(214, 0);
        left = c.getViewportXOffset();
        top = c.getViewportYOffset();
        right = left + c.getViewportWidth();
        bottom = top + c.getViewportHeight();
        canvasW = c.getCanvasWidth();
        canvasH = c.getCanvasHeight();
        var canvas = c.getCanvas();
        if (canvas != null) {
            int rw = canvas.getWidth(), rh = canvas.getHeight();
            if (rw > 0 && rh > 0 && (rw != lastCompW || rh != lastCompH)) {
                lastCompW = rw;
                lastCompH = rh;
                c.invalidateStretching(true);
            }
        }
        Widget wikiParent = c.getWidget(160, 49);
        if (wikiParent != null && !wikiParent.isHidden()) wikiParent.setHidden(true);
        Widget wikiIcon = c.getWidget(160, 50);
        if (wikiIcon != null && !wikiIcon.isHidden()) wikiIcon.setHidden(true);
        repurposeSideTabs();
        updateChatbarButtons();
        updateHudAndTyping();

        for (Runnable r; (r = input.poll()) != null; ) r.run();
        Member m = members[selected];
        if (!free) {
            wx = m.x;
            wy = m.y;
        }
        // The file acknowledgement can arrive before native packets. Don't
        // accept actions against the previous backpack during a switch.
        if (ack < waitFor || serverSelection != selected) {
            ready = false;
            return;
        }
        if (!ready && c.getVarpValue(3999) != (int) m.id) {
            return;
        }
        if (!typing && !hotkeys.open) {
            for (ColonyHotkeys.Action dir : activeKeyPans.values()) applyPanStep(dir, dt * 10);
            for (ColonyHotkeys.Action dir : activeMousePans.values()) applyPanStep(dir, dt * 10);
        }
        var observer = c.getLocalPlayer().getWorldLocation();
        if (free) {
            wx = Math.max(observer.getX() - 24, Math.min(observer.getX() + 24, wx));
            wy = Math.max(observer.getY() - 24, Math.min(observer.getY() + 24, wy));
            if (now > panAt) {
                panAt = now + 100000000L;
                int x = (int) Math.round(wx), y = (int) Math.round(wy);
                if ((x != sentX || y != sentY) && send("pan", x, y) > 0) {
                    sentX = x;
                    sentY = y;
                }
            }
        }
        LocalPoint pos = LocalPoint.fromWorld(c, (int) Math.round(wx), (int) Math.round(wy));
        if (pos == null || Math.max(Math.abs(wx - observer.getX()), Math.abs(wy - observer.getY())) > 24) {
            ready = false;
            return;
        }
        if (warmup++ < 20) return;
        ready = true;
    }

    @Override
    public Dimension render(Graphics2D g) {
        if (!active || members.length==0) {
            if(members.length==0&&!message.isEmpty()){g.setColor(Color.WHITE);g.drawString(message,16,30);}
            return null;
        }
        if (work.view != null) {
            work.draw(g);
            if (hotkeys.open) hotkeys.draw(g, canvasW, canvasH);
            return null;
        }
        for (int i = 0; i < members.length; i++) {
            Member m = members[i];
            g.setColor(color(i));
            LocalPoint loc = LocalPoint.fromWorld(c, m.x, m.y);
            if (loc != null) {
                Polygon poly = Perspective.getCanvasTilePoly(c, loc);
                if (poly != null && inViewport(poly.getBounds().x, poly.getBounds().y)) g.drawPolygon(poly);
            }
            if (m.goalX > 0) {
                LocalPoint goal = LocalPoint.fromWorld(c, m.goalX, m.goalY);
                if (goal != null) {
                    Polygon poly = Perspective.getCanvasTilePoly(c, goal);
                    if (poly != null) g.drawPolygon(poly);
                }
            }
        }
        String camKey = hotkeys.get(ColonyHotkeys.Action.CAMERA_RETURN).label();
        String modeHint = paused ? "ORDERS PAUSED"
            : !ready ? "SWITCHING..."
            : free ? "FREE CAMERA  ·  " + camKey + " to return"
            : patrol ? "Click patrol endpoint"
            : !warning.isEmpty() ? warning
            : null;
        if (modeHint != null) {
            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(new Color(14, 18, 22, 185));
            int mw = g.getFontMetrics().stringWidth(modeHint) + 14;
            g.fillRoundRect(10, 10, mw, 20, 6, 6);
            g.setColor(new Color(0xffd67a));
            g.drawString(modeHint, 17, 24);
        }

        if (calendarOpen) drawCalendarPopover(g);
        if (survivorsTabRect != null) drawSurvivorsSidePanel(g, survivorsTabRect);
        if (hotkeysSettingsRect != null) {
            Rectangle hr = hotkeysSettingsRect;
            int bx = hr.x + 2, by = hr.y + 2, bw = Math.max(18, hr.width - 4), bh = Math.max(16, hr.height - 4);
            g.setColor(new Color(hotkeys.open ? 0x634d30 : 0x473b2d));
            g.fillRect(bx, by, bw, bh);
            g.setColor(new Color(0x16120d));
            g.drawRect(bx, by, bw - 1, bh - 1);
            g.setColor(new Color(hotkeys.open ? 0xff981f : 0x7a6952));
            g.drawLine(bx + 1, by + 1, bx + bw - 2, by + 1);
            g.drawLine(bx + 1, by + 1, bx + 1, by + bh - 2);
            // Crisp keycap cluster symbol instead of plain "Hotkeys" text
            int cx = bx + bw / 2, cy = by + bh / 2;
            drawKeycapGlyph(g, cx - 9, cy - 6, 11, 10, hotkeys.open);
            drawKeycapGlyph(g, cx + 1, cy - 3, 10, 9, hotkeys.open);
        }
        if (baseTetherSettingsRect != null) {
            Rectangle bt = baseTetherSettingsRect;
            if (bt.width >= 95) {
                g.setColor(new Color(0x3a3126));
                g.fillRect(bt.x + 1, bt.y + 1, bt.width - 2, bt.height - 2);
                g.setColor(new Color(0x19140f));
                g.drawRect(bt.x + 1, bt.y + 1, bt.width - 3, bt.height - 3);
                g.setFont(new Font("SansSerif", Font.BOLD, 10));
                g.setColor(new Color(0x0b0907));
                g.drawString("Base Tether", bt.x + 7, bt.y + bt.height / 2 + 5);
                g.setColor(baseTether ? new Color(0xffe19c) : new Color(0xff981f));
                g.drawString("Base Tether", bt.x + 6, bt.y + bt.height / 2 + 4);
                int cbX = bt.x + bt.width - 18, cbY = bt.y + (bt.height - 13) / 2;
                drawOsrsCheckbox(g, cbX, cbY, baseTether);
            } else {
                int cbX = bt.x + (bt.width - 14) / 2, cbY = bt.y + (bt.height - 14) / 2;
                drawOsrsCheckbox(g, cbX, cbY, baseTether);
            }
        }

        build.draw(g);
        if (hotkeys.open) {
            hotkeys.draw(g, canvasW, canvasH);
        }
        return null;
    }

    private void hideTabWidget(Widget w) {
        if (w == null) return;
        if (!w.isHidden()) w.setHidden(true);
        w.setHasListener(false);
        String[] acts = w.getActions();
        if (acts != null) {
            for (int i = 0; i < acts.length; i++) {
                if (acts[i] != null) w.setAction(i, null);
            }
        }
    }

    private void hideWidgetTree(Widget w) {
        if (w == null) return;
        hideTabWidget(w);
        for (Widget ch : w.getDynamicChildren()) hideTabWidget(ch);
        for (Widget ch : w.getStaticChildren()) hideTabWidget(ch);
    }

    private void rewriteSettingsLabel(Widget w) {
        if (w == null) return;
        String txt = w.getText();
        if(housingLabel(txt)||housingLabel(w.getName())||
            (w.getActions()!=null&&Arrays.stream(w.getActions()).anyMatch(PartyControls::housingLabel))){
            hideWidgetTree(w);
            return;
        }
        if (txt != null && (txt.contains("PK Skull") || txt.contains("Skull Prevention") || txt.contains("skull"))) {
            w.setText(txt.length() > 26 ? "Lock autonomous workers to base (+2)." : "Base Tether");
        }
        String name = w.getName();
        if (name != null && (name.contains("PK Skull") || name.contains("Skull Prevention"))) {
            w.setName("Base Tether");
        }
        String[] acts = w.getActions();
        if (acts != null) {
            for (int i = 0; i < acts.length; i++) {
                if (acts[i] != null && (acts[i].contains("PK") || acts[i].contains("Skull"))) {
                    w.setAction(i, "Toggle Base Tether");
                }
            }
        }
        for (Widget ch : w.getDynamicChildren()) rewriteSettingsLabel(ch);
        for (Widget ch : w.getStaticChildren()) rewriteSettingsLabel(ch);
    }

    private static void drawKeycapGlyph(Graphics2D g, int x, int y, int w, int h, boolean lit) {
        g.setColor(new Color(0x16120d));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(lit ? 0x8d7451 : 0x675743));
        g.fillRect(x + 1, y + 1, w - 2, h - 2);
        g.setColor(new Color(lit ? 0xffe49c : 0xe3d1aa));
        g.drawLine(x + 1, y + 1, x + w - 3, y + 1);
        g.drawLine(x + 1, y + 1, x + 1, y + h - 3);
        g.setColor(new Color(lit ? 0xff981f : 0x31281e));
        g.fillRect(x + 3, y + 3, Math.max(2, w - 6), Math.max(2, h - 6));
    }

    private static void drawOsrsCheckbox(Graphics2D g, int x, int y, boolean on) {
        g.setColor(new Color(0x282118));
        g.fillRect(x, y, 13, 13);
        g.setColor(new Color(0x130f0b));
        g.drawRect(x, y, 12, 12);
        g.setColor(new Color(0x5e503d));
        g.drawLine(x + 1, y + 12, x + 12, y + 12);
        g.drawLine(x + 12, y + 1, x + 12, y + 12);
        if (on) {
            g.setColor(new Color(0x54d168));
            g.fillRect(x + 3, y + 6, 2, 3);
            g.fillRect(x + 5, y + 8, 2, 2);
            g.fillRect(x + 7, y + 4, 2, 4);
            g.fillRect(x + 9, y + 3, 2, 2);
        }
    }

    private static final int[] RETURN_BUTTONS={7,103,104,148,31};
    private static boolean housingLabel(String s){
        if(s==null)return false;
        String text=s.toLowerCase(Locale.ROOT);
        return text.contains("house options") || text.contains("house settings") || text.contains("player-owned house")
            || text.contains("building mode") || text.contains("teleport outside house");
    }
    private void returnTooltip(Widget w){
        if(w==null || w.isHidden())return;
        String s=w.getText();
        if(s!=null&&!s.isEmpty()){
            String lower=s.toLowerCase(Locale.ROOT);
            if(lower.contains("home teleport") && !lower.contains("settlement"))w.setText("Settlement Home Teleport");
            else if(lower.contains("teleport to house"))w.setText("Level 40: Settlement Teleport");
            else if(lower.contains("recharge time") || lower.contains("30 mins") || lower.contains("30 minutes"))
                w.setText("Free return to your standard.<br>6 seconds to cast. Recharges<br>in 5 minutes. Avoid combat.");
            else if(lower.contains("your house") || lower.contains("your player-owned house"))
                w.setText("Return to your settlement.<br>Requires a clear landing.");
        }
        for(Widget child:w.getDynamicChildren())returnTooltip(child);
    }
    void updateReturnTooltips(){
        Widget book=c.getWidget(218,0);
        if(book!=null && !book.isHidden()){
            for(int i=192;i<221;i++)returnTooltip(c.getWidget(218,i));
        }
    }
    private void repurposeSideTabs() {
        Widget pack=c.getWidget(WidgetInfo.INVENTORY);
        if(pack!=null && !pack.isHidden()){
            for(Widget item:pack.getDynamicChildren()){
                if(item.getItemId()!=8013)continue;
                item.setName("<col=ff9040>Settlement tablet</col>");
                String[] options=item.getActions();
                if(options==null)continue;
                for(int i=0;i<options.length;i++){
                    String option=options[i];
                    if("Inside".equalsIgnoreCase(option)||"Outside".equalsIgnoreCase(option)||"Group".equalsIgnoreCase(option))
                        item.setAction(i,null);
                }
            }
        }
        for(int id:RETURN_BUTTONS){
            Widget spell=c.getWidget(218,id);
            if(spell==null || spell.isHidden())continue;
            String label=id==31?"Settlement Teleport":"Settlement Home Teleport";
            if(spell.getName()==null||!spell.getName().contains(label))spell.setName("<col=00ff00>"+label+"</col>");
            if(id==31 && spell.getActions()!=null){
                for(int op=1;op<spell.getActions().length;op++){
                    String action=spell.getActions()[op];
                    if(action!=null && (action.contains("Outside") || action.contains("Inside") || action.contains("Group")))spell.setAction(op,null);
                }
            }
        }
        hideWidgetTree(c.getWidget(370,0));
        // Hide unused Chat Channel (161:43/50 / 707), Account Management (161:44/51 / 109),
        // and World Switcher (182:3 / 69) while keeping the Logout stone & Logout button intact as Save & Quit
        hideTabWidget(c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_IGNORES_TAB));
        hideTabWidget(c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_IGNORES_ICON));
        hideTabWidget(c.getWidget(164, 39));
        hideWidgetTree(c.getWidget(707, 0));
        hideWidgetTree(c.getWidget(109, 0));
        hideWidgetTree(c.getWidget(69, 0));
        hideTabWidget(c.getWidget(WidgetInfo.WORLD_SWITCHER_BUTTON));
        hideTabWidget(c.getWidget(WidgetInfo.WORLD_SWITCHER_LIST));
        Widget loRoot = c.getWidget(182, 0);
        if (loRoot != null && !loRoot.isHidden()) {
            for (int cid = 1; cid <= 20; cid++) {
                Widget w = c.getWidget(182, cid);
                if (w == null) continue;
                String txt = w.getText();
                String act = (w.getActions() != null && w.getActions().length > 0) ? w.getActions()[0] : null;
                if ((txt != null && (txt.contains("World") || txt.contains("Switcher")))
                    || (act != null && (act.contains("World") || act.contains("Switcher")))) {
                    hideWidgetTree(w);
                } else if (txt != null && txt.contains("switch worlds")) {
                    w.setText("Save your world and exit Survival safely.");
                }
            }
            Widget loBtn = c.getWidget(182, 8);
            if (loBtn != null && !loBtn.isHidden() && !loBtn.getBounds().isEmpty()) {
                loBtn.setAction(0, "Save & Logout");
                loBtn.setName("");
                logoutButtonRect = loBtn.getBounds();
            } else {
                logoutButtonRect = null;
            }
        } else {
            logoutButtonRect = null;
        }

        // Repurpose the Friends List stone label into single "Survivors" (option only, clear name so tooltip isn't doubled)
        Widget frTab = c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_FRIENDS_TAB);
        build.locate();
        if (frTab != null) {
            frTab.setAction(0, "Survivors");
            frTab.setName("");
        }
        Widget frTabAlt = c.getWidget(164, 40);
        if (frTabAlt != null) {
            frTabAlt.setAction(0, "Survivors");
            frTabAlt.setName("");
        }

        // Hide native Friends List children inside 429 ("Loading friends list...", World 255, Add/Delete Friend)
        for (int cid = 1; cid <= 30; cid++) {
            Widget ch = c.getWidget(429, cid);
            if (ch != null && !ch.isHidden()) ch.setHidden(true);
        }

        Widget flRoot = c.getWidget(WidgetInfo.FRIENDS_LIST);
        Widget flFull = c.getWidget(WidgetInfo.FRIEND_LIST_FULL_CONTAINER);
        Widget flTitle = c.getWidget(429, 3);
        boolean open = (flRoot != null && !flRoot.isHidden())
            || (flFull != null && !flFull.isHidden())
            || (flTitle != null && !flTitle.isHidden());
        if (!open) {
            survivorsTabRect = null;
        } else {
            Widget container = c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_INVENTORY_CONTAINER);
            if (container == null || container.isHidden()) {
                container = c.getWidget(WidgetInfo.RESIZABLE_VIEWPORT_BOTTOM_LINE_INVENTORY_CONTAINER);
            }
            Rectangle b = (flFull != null && !flFull.isHidden()) ? flFull.getBounds() : null;
            if ((b == null || b.width <= 10 || b.height <= 10) && container != null) {
                b = container.getBounds();
            }
            if ((b == null || b.width <= 10 || b.height <= 10) && flRoot != null) {
                b = flRoot.getBounds();
            }
            if (b == null || b.width <= 10 || b.height <= 10) {
                b = new Rectangle(Math.max(8, right - 220), Math.max(8, bottom - 305), 190, 261);
            }
            survivorsTabRect = b;
        }

        // Replace unused Bond Pouch button in Settings (116:33) with a Hotkeys icon button
        // and repurpose PK Skull Prevention (116:5) into Base Tether ("Stay in Base (+2)")
        Widget stRoot = c.getWidget(116, 0);
        if (stRoot != null && !stRoot.isHidden()) {
            Widget bond = c.getWidget(116, 33);
            if (bond == null || bond.isHidden() || bond.getBounds().isEmpty()) bond = c.getWidget(116, 76);
            if (bond != null && !bond.isHidden() && !bond.getBounds().isEmpty()) {
                bond.setAction(0, "Hotkeys");
                bond.setName("");
                for (Widget ch : bond.getDynamicChildren()) ch.setHidden(true);
                for (Widget ch : bond.getStaticChildren()) ch.setHidden(true);
                hotkeysSettingsRect = bond.getBounds();
            } else {
                hotkeysSettingsRect = null;
            }
            for (int cid = 1; cid <= 80; cid++) {
                rewriteSettingsLabel(c.getWidget(116, cid));
            }
            Widget pk = c.getWidget(116, 5);
            if (pk != null && !pk.isHidden() && !pk.getBounds().isEmpty()) {
                pk.setAction(0, "Toggle Base Tether");
                pk.setName("");
                baseTetherSettingsRect = pk.getBounds();
            } else {
                baseTetherSettingsRect = null;
            }
        } else {
            hotkeysSettingsRect = null;
            baseTetherSettingsRect = null;
        }
    }

    private void drawSurvivorsSidePanel(Graphics2D g, Rectangle r) {
        // OSRS stone-and-bevel side panel backing
        g.setColor(new Color(0x3a, 0x31, 0x26, 255));
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(new Color(0x16, 0x12, 0x0e));
        g.drawRect(r.x, r.y, r.width - 1, r.height - 1);
        g.setColor(new Color(0x6b, 0x5c, 0x48));
        g.drawLine(r.x + 1, r.y + 1, r.x + r.width - 2, r.y + 1);
        g.drawLine(r.x + 1, r.y + 1, r.x + 1, r.y + r.height - 2);
        g.setColor(new Color(0x21, 0x1b, 0x15));
        g.drawLine(r.x + r.width - 2, r.y + 2, r.x + r.width - 2, r.y + r.height - 2);
        g.drawLine(r.x + 2, r.y + r.height - 2, r.x + r.width - 2, r.y + r.height - 2);

        Member[] list = members;
        MemberStats[] st = stats;
        int maxStart = Math.max(0, list.length - 8);
        if (survivorsTabStart > maxStart) survivorsTabStart = maxStart;

        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.setColor(new Color(0x0b0907));
        g.drawString("Survivors (" + list.length + ")", r.x + 9, r.y + 18);
        g.setColor(new Color(0xff981f));
        g.drawString("Survivors (" + list.length + ")", r.x + 8, r.y + 17);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g.setColor(new Color(0xc7b99e));
        g.drawString("Click to switch · Hover for status", r.x + 8, r.y + 30);
        g.setColor(new Color(0x1b1610));
        g.drawLine(r.x + 6, r.y + 34, r.x + r.width - 7, r.y + 34);
        g.setColor(new Color(0x5b4d3b));
        g.drawLine(r.x + 6, r.y + 35, r.x + r.width - 7, r.y + 35);

        Point mp = c.getMouseCanvasPosition();
        int hoveredIdx = -1;
        int rowY = r.y + 38;
        int visibleCount = Math.min(8, Math.max(0, list.length - survivorsTabStart));
        for (int row = 0; row < visibleCount; row++) {
            int idx = survivorsTabStart + row;
            Member m = list[idx];
            int ry = rowY + row * 26;
            boolean sel = idx == selected;
            boolean hov = mp != null && mp.getX() >= r.x + 4 && mp.getX() < r.x + r.width - 4 && mp.getY() >= ry && mp.getY() < ry + 24;
            if (hov) hoveredIdx = idx;

            g.setColor(sel ? new Color(0x4b, 0x5c, 0x3b, 240) : hov ? new Color(0x4b, 0x40, 0x33, 240) : new Color(0x2c, 0x25, 0x1d, 235));
            g.fillRect(r.x + 5, ry, r.width - 10, 24);
            g.setColor(sel ? new Color(0xff981f) : hov ? new Color(0xb59c76) : new Color(0x18130e));
            g.drawRect(r.x + 5, ry, r.width - 11, 23);
            if (!sel) {
                g.setColor(new Color(0x5e503d));
                g.drawLine(r.x + 6, ry + 1, r.x + r.width - 7, ry + 1);
                g.drawLine(r.x + 6, ry + 1, r.x + 6, ry + 22);
            }

            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(color(idx));
            String shortName = m.name.length() > 10 ? m.name.substring(0, 9) + "…" : m.name;
            g.drawString((idx + 1) + ". " + shortName, r.x + 10, ry + 11);

            g.setFont(new Font("SansSerif", Font.PLAIN, 10));
            g.setColor(m.hp * 3 <= m.maxHp ? new Color(0xff8070) : new Color(0xd8f0c8));
            String hpStr = m.hp + "/" + m.maxHp;
            int hpw = g.getFontMetrics().stringWidth(hpStr);
            g.drawString(hpStr, r.x + r.width - hpw - 10, ry + 11);

            g.setColor(m.manual ? new Color(0xe0b26b) : new Color(0x88e3a1));
            String taskTxt = m.task + (m.manual ? " [Hold]" : " [Auto]");
            g.drawString(taskTxt, r.x + 10, ry + 21);
        }

        if (hoveredIdx >= 0 && hoveredIdx < list.length) {
            Member m = list[hoveredIdx];
            MemberStats s = hoveredIdx < st.length ? st[hoveredIdx] : null;
            int cw = 216, ch = s != null ? 108 : 66;
            int cx = Math.max(8, r.x - cw - 8);
            int cy = Math.max(8, Math.min(canvasH - ch - 8, rowY + (hoveredIdx - survivorsTabStart) * 26));
            g.setColor(new Color(0x21, 0x1c, 0x16, 245));
            g.fillRoundRect(cx, cy, cw, ch, 6, 6);
            g.setColor(new Color(0x8b7556));
            g.drawRoundRect(cx, cy, cw, ch, 6, 6);

            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(new Color(0xffb84d));
            g.drawString(m.name + " · " + m.background, cx + 10, cy + 16);

            g.setFont(new Font("SansSerif", Font.PLAIN, 10));
            g.setColor(new Color(0xeae0cc));
            g.drawString("Activity: " + m.task + (m.manual ? " (Manual Hold)" : " (Autonomous)"), cx + 10, cy + 32);
            g.drawString("HP: " + m.hp + "/" + m.maxHp + "   Tile: (" + m.x + ", " + m.y + ")", cx + 10, cy + 46);
            if (s != null) {
                g.setColor(new Color(0xbcd8ff));
                g.drawString("Weapon: " + s.weapon + "   Bag free: " + s.freeSlots, cx + 10, cy + 62);
                g.setColor(new Color(0x9ce8a5));
                g.drawString("Atk " + s.atk + " | Str " + s.str + " | Def " + s.def + " | Rng " + s.rng + " | Mag " + s.mag, cx + 10, cy + 78);
                g.setColor(new Color(0xd9c7a3));
                g.drawString("WC " + s.wc + " | Mine " + s.mine + " | Fish " + s.fish + " | Cook " + s.cook + " | Pray " + s.pray, cx + 10, cy + 94);
            }
        }
    }

    private static final int[] REPURPOSED_CHAT_BUTTONS = {11, 15, 19, 23, 27, 31};

    private void setWidgetLabel(int childId, String text, int color) {
        Widget w = c.getWidget(162, childId);
        if (w == null) return;
        if (!text.equals(w.getText())) w.setText(text);
        if (w.getTextColor() != color) w.setTextColor(color);
    }

    private void setTwoLineButton(int primaryId, int secondaryId, String top, String bottom, int bottomColor) {
        String formatted = String.format("<col=ffffff>%s</col><br><col=%06x>%s</col>", top, bottomColor & 0xffffff, bottom);
        Widget primary = c.getWidget(162, primaryId);
        if (primary != null) {
            if (primary.getLineHeight() != 10) primary.setLineHeight(10);
            if (!formatted.equals(primary.getText())) primary.setText(formatted);
        }
        Widget secondary = c.getWidget(162, secondaryId);
        if (secondary != null && !"".equals(secondary.getText())) {
            secondary.setText("");
        }
    }

    private Rectangle boundsOf(int childId) {
        Widget w = c.getWidget(162, childId);
        if (w == null || w.isHidden()) return null;
        Rectangle r = w.getBounds();
        return (r != null && r.width > 0 && r.height > 0) ? r : null;
    }

    private void updateChatbarButtons() {
        for (int child : REPURPOSED_CHAT_BUTTONS) {
            Widget btn = c.getWidget(162, child);
            if (btn == null) continue;
            if (btn.isHidden()) btn.setHidden(false);
            btn.setHasListener(false);
            String[] acts = btn.getActions();
            if (acts != null) {
                for (int i = 0; i < acts.length; i++) {
                    if (acts[i] != null) btn.setAction(i, null);
                }
            }
        }

        ClockState cl = clock;
        if (cl != null) {
            int hh = cl.minuteOfDay() / 60, mm = cl.minuteOfDay() % 60;
            String hhmm = String.format("%02d:%02d", hh, mm);
            int phaseColor = switch (cl.phase()) {
                case "Night" -> 0x8cb4ff;
                case "Dawn", "Dusk" -> 0xffa84c;
                default -> 0xffe066;
            };
            int seasonColor = switch (cl.season()) {
                case "Summer" -> 0xffdf66;
                case "Autumn" -> 0xff9d4d;
                case "Winter" -> 0x9cd8ff;
                default -> 0x7ce88c;
            };
            setTwoLineButton(13, 14, hhmm, cl.phase(), phaseColor);
            setTwoLineButton(17, 18, "Day " + cl.totalDay(), cl.season() + " " + cl.dayOfSeason(), seasonColor);
            setTwoLineButton(21, 22, "Year " + cl.year(), calendarOpen ? "Open" : "Calendar", calendarOpen ? 0xffd666 : 0xc8c0a8);
        }
        setTwoLineButton(25, 26, "Orders", paused ? "Paused" : "Active", paused ? 0xff7a5c : 0x5ce077);
        setTwoLineButton(29, 30, "Map", "Colony", 0xffd666);
        setWidgetLabel(33, "Save World", 0xffffff);

        Widget bar = c.getWidget(162, 1);
        if (bar == null || bar.isHidden() || work.view != null) {
            timePill = dayPill = yearPill = pausePill = mapPill = savePill = calendarRect = null;
            return;
        }
        timePill = boundsOf(11);
        dayPill = boundsOf(15);
        yearPill = boundsOf(19);
        pausePill = boundsOf(23);
        mapPill = boundsOf(27);
        savePill = boundsOf(31);
        if (calendarOpen && timePill != null) {
            Rectangle br = bar.getBounds();
            int cw = 304, ch = 184;
            int cx = Math.max(8, Math.min(canvasW - cw - 8, timePill.x));
            int cy = Math.max(8, br.y - ch - 6);
            calendarRect = new Rectangle(cx, cy, cw, ch);
        } else {
            calendarRect = null;
        }
    }

    private void drawCalendarPopover(Graphics2D g) {
        ClockState cl = clock;
        Rectangle r = calendarRect;
        if (cl == null || r == null) return;

        // OSRS stone-and-parchment popover frame
        g.setColor(new Color(0x2b, 0x25, 0x1e, 244));
        g.fillRoundRect(r.x, r.y, r.width, r.height, 6, 6);
        g.setColor(new Color(0x635540));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6);
        g.setColor(new Color(0x1a1611));
        g.drawRoundRect(r.x + 1, r.y + 1, r.width - 2, r.height - 2, 5, 5);

        g.setFont(new Font("SansSerif", Font.BOLD, 13));
        g.setColor(new Color(0xff981f));
        g.drawString(cl.season() + "  ·  Year " + cl.year(), r.x + 12, r.y + 22);

        String dayStr = "Day " + cl.totalDay();
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        int dsw = g.getFontMetrics().stringWidth(dayStr);
        g.setColor(new Color(0xe3d6b8));
        g.drawString(dayStr, r.x + r.width - dsw - 12, r.y + 21);

        int gx = r.x + 12, gy = r.y + 34, cw = 52, ch = 22, gap = 5;
        for (int d = 1; d <= 15; d++) {
            int col = (d - 1) % 5, row = (d - 1) / 5;
            int bx = gx + col * (cw + gap);
            int by = gy + row * (ch + gap);
            boolean today = d == cl.dayOfSeason();
            boolean past = d < cl.dayOfSeason();
            g.setColor(today ? new Color(0x574424) : past ? new Color(0x231f19) : new Color(0x1b1713));
            g.fillRoundRect(bx, by, cw, ch, 4, 4);
            g.setColor(today ? new Color(0xffb833) : past ? new Color(0x473d30) : new Color(0x5a4e3d));
            g.drawRoundRect(bx, by, cw, ch, 4, 4);
            g.setColor(today ? new Color(0xffe79c) : past ? new Color(0x8a7e6b) : new Color(0xdfd3b6));
            String num = String.valueOf(d);
            int nw = g.getFontMetrics().stringWidth(num);
            g.drawString(num, bx + (cw - nw) / 2, by + 15);
        }

        int hh = cl.minuteOfDay() / 60, mm = cl.minuteOfDay() % 60;
        String hhmm = String.format("%02d:%02d", hh, mm);
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        g.setColor(new Color(0xeee0be));
        g.drawString("Phase: " + cl.phase() + " (" + hhmm + ")" + (paused ? "  [PAUSED]" : ""), r.x + 12, r.y + 132);

        long tod = ((cl.ticks() % 6000L) + 6000L) % 6000L;
        long rem = tod < 375L ? 375L - tod : tod < 2625L ? 2625L - tod : tod < 3000L ? 3000L - tod : 6000L - tod;
        String next = tod < 375L ? "Day (07:30)" : tod < 2625L ? "Dusk (16:30)" : tod < 3000L ? "Night (18:00)" : "Dawn (06:00)";
        long sec = Math.max(0L, Math.round(rem * 0.6));
        String remTxt = sec >= 60 ? (sec / 60) + "m " + (sec % 60) + "s" : sec + "s";
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g.setColor(new Color(0xc2b59b));
        g.drawString("Next: " + next + " in " + remTxt + "  ·  30m Day / 30m Night", r.x + 12, r.y + 150);

        WeatherState wt = weather;
        if (wt != null) {
            long wSec = Math.max(0L, Math.round(wt.remainingTicks() * 0.6));
            String wEta = wSec >= 60 ? (wSec / 60) + "m " + (wSec % 60) + "s" : wSec + "s";
            g.setColor(new Color(0x9cd8ff));
            g.drawString("Weather: " + wt.current() + "  ·  Next: " + wt.next() + " in " + wEta, r.x + 12, r.y + 168);
        }
    }

    private static void drawHudPill(Graphics2D g, int x, int y, int w, int h, String label, boolean on) {
        g.setColor(new Color(on ? 0x486246 : 0x182023, true));
        g.setColor(on ? new Color(0x48, 0x62, 0x46, 230) : new Color(18, 24, 27, 210));
        g.fillRoundRect(x, y, w, h, 6, 6);
        g.setColor(on ? new Color(0xffda86) : new Color(0x5c6d6a));
        g.drawRoundRect(x, y, w, h, 6, 6);
        g.setColor(on ? new Color(0xffe6ab) : new Color(0xe3dbbc));
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        int sw = g.getFontMetrics().stringWidth(label);
        g.drawString(label, x + (w - sw) / 2, y + 15);
    }
}
