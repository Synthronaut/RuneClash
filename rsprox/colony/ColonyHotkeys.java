package colony;

import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.List;

/**
 * Customizable Survival hotkey bindings (F1-F24, modifiers, extra mouse buttons)
 * and an in-client configuration overlay.
 */
final class ColonyHotkeys {
    static final int MOD_MASK = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK | InputEvent.ALT_DOWN_MASK;

    enum Category {
        ALL("All"),
        CAMERA("Camera"),
        COLONY("Colony"),
        MAP("Map"),
        MENUS("Menus");

        final String label;
        Category(String label) { this.label = label; }
    }

    enum Action {
        PAN_UP(Category.CAMERA, "Camera Pan Up", "Pan camera north/up", Binding.key(KeyEvent.VK_W)),
        PAN_DOWN(Category.CAMERA, "Camera Pan Down", "Pan camera south/down", Binding.key(KeyEvent.VK_S)),
        PAN_LEFT(Category.CAMERA, "Camera Pan Left", "Pan camera west/left", Binding.key(KeyEvent.VK_A)),
        PAN_RIGHT(Category.CAMERA, "Camera Pan Right", "Pan camera east/right", Binding.key(KeyEvent.VK_D)),
        CAMERA_RETURN(Category.CAMERA, "Return Camera", "Snap camera back to selected survivor", Binding.key(KeyEvent.VK_F)),

        SURVIVOR_1(Category.COLONY, "Select Survivor 1", "Follow roster position 1", Binding.key(KeyEvent.VK_1)),
        SURVIVOR_2(Category.COLONY, "Select Survivor 2", "Follow roster position 2", Binding.key(KeyEvent.VK_2)),
        SURVIVOR_3(Category.COLONY, "Select Survivor 3", "Follow roster position 3", Binding.key(KeyEvent.VK_3)),
        SURVIVOR_4(Category.COLONY, "Select Survivor 4", "Follow roster position 4", Binding.key(KeyEvent.VK_4)),
        SURVIVOR_5(Category.COLONY, "Select Survivor 5", "Follow roster position 5", Binding.key(KeyEvent.VK_5)),
        SURVIVOR_6(Category.COLONY, "Select Survivor 6", "Follow roster position 6", Binding.key(KeyEvent.VK_6)),
        SURVIVOR_7(Category.COLONY, "Select Survivor 7", "Follow roster position 7", Binding.key(KeyEvent.VK_7)),
        SURVIVOR_8(Category.COLONY, "Select Survivor 8", "Follow roster position 8", Binding.key(KeyEvent.VK_8)),
        SURVIVOR_9(Category.COLONY, "Select Survivor 9", "Follow roster position 9", Binding.key(KeyEvent.VK_9)),
        PATROL(Category.COLONY, "Patrol Mode", "Arm click-to-patrol for selected survivor", Binding.key(KeyEvent.VK_P)),
        STOP(Category.COLONY, "Stop / Hold", "Stop selected survivor and put on Hold", Binding.key(KeyEvent.VK_X)),
        TOGGLE_AUTO(Category.COLONY, "Toggle Auto / Hold", "Switch selected survivor between Auto and Hold", Binding.none()),
        PAUSE(Category.COLONY, "Pause / Resume", "Pause or resume all orders and jobs", Binding.key(KeyEvent.VK_SPACE)),
        CANCEL(Category.COLONY, "Cancel Mode", "Cancel patrol, map marking, or menus", Binding.key(KeyEvent.VK_ESCAPE)),

        WORLD_MAP(Category.MAP, "Toggle World Map", "Open or close the World Map & Colony panel", Binding.key(KeyEvent.VK_M)),
        TAB_ORDERS(Category.MAP, "Map: Orders", "Open World Map on the Orders tab", Binding.none()),
        TAB_SETTLEMENT(Category.MAP, "Map: Settlement", "Open World Map on the Settlement tab", Binding.none()),
        TAB_SURVIVORS(Category.MAP, "Map: Survivors", "Open World Map on the Survivors tab", Binding.none()),
        HOTKEY_MENU(Category.MAP, "Hotkey Menu", "Open or close this Hotkeys configuration menu", Binding.key(KeyEvent.VK_K)),
        TOGGLE_FULLSCREEN(Category.MAP, "Toggle Fullscreen", "Switch between borderless fullscreen and windowed", Binding.key(KeyEvent.VK_F11)),

        MENU_COMBAT(Category.MENUS, "Combat Options", "Switch to Combat Options tab", Binding.key(KeyEvent.VK_F1)),
        MENU_SKILLS(Category.MENUS, "Skills", "Switch to Skills tab", Binding.key(KeyEvent.VK_F2)),
        MENU_INVENTORY(Category.MENUS, "Inventory", "Switch to Inventory tab", Binding.key(KeyEvent.VK_F3)),
        MENU_EQUIPMENT(Category.MENUS, "Worn Equipment", "Switch to Worn Equipment tab", Binding.key(KeyEvent.VK_F4)),
        MENU_PRAYER(Category.MENUS, "Prayer", "Switch to Prayer tab", Binding.key(KeyEvent.VK_F5)),
        MENU_MAGIC(Category.MENUS, "Magic Spellbook", "Switch to Magic tab", Binding.key(KeyEvent.VK_F6)),
        MENU_SETTINGS(Category.MENUS, "Settings", "Switch to Settings tab", Binding.key(KeyEvent.VK_F7)),
        MENU_QUEST(Category.MENUS, "Quest / Journal", "Switch to Quest / Journal tab", Binding.none()),
        MENU_FRIENDS(Category.MENUS, "Survivors List", "Switch to Survivors List tab", Binding.key(KeyEvent.VK_F8)),
        MENU_EMOTES(Category.MENUS, "Emotes", "Switch to Emotes tab", Binding.none()),
        MENU_MUSIC(Category.MENUS, "Music Player", "Switch to Music tab", Binding.none());

        final Category category;
        final String title;
        final String description;
        final Binding defaultBinding;

        Action(Category category, String title, String description, Binding defaultBinding) {
            this.category = category;
            this.title = title;
            this.description = description;
            this.defaultBinding = defaultBinding;
        }
    }

    enum Kind { NONE, KEY, MOUSE }

    record Binding(Kind kind, int code, int modifiers) {
        static Binding none() { return new Binding(Kind.NONE, 0, 0); }
        static Binding key(int vk) { return new Binding(Kind.KEY, vk, 0); }
        static Binding key(int vk, int mods) { return new Binding(Kind.KEY, vk, mods & MOD_MASK); }
        static Binding mouse(int button, int mods) { return new Binding(Kind.MOUSE, button, mods & MOD_MASK); }

        boolean isBound() { return kind != Kind.NONE && code != 0; }

        boolean matchesKey(KeyEvent e) {
            return kind == Kind.KEY && code == e.getKeyCode() && (e.getModifiersEx() & MOD_MASK) == modifiers;
        }

        boolean matchesMouse(MouseEvent e) {
            return kind == Kind.MOUSE && code == e.getButton() && (e.getModifiersEx() & MOD_MASK) == modifiers;
        }

        String serialize() {
            if (!isBound()) return "NONE";
            return kind.name() + ":" + code + ":" + modifiers;
        }

        static Binding parse(String raw) {
            if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("NONE")) return none();
            String[] parts = raw.trim().split(":");
            if (parts.length != 3) return none();
            try {
                Kind k = Kind.valueOf(parts[0]);
                int c = Integer.parseInt(parts[1]);
                int m = Integer.parseInt(parts[2]) & MOD_MASK;
                if (k == Kind.NONE || c == 0) return none();
                return new Binding(k, c, m);
            } catch (Exception ignored) {
                return none();
            }
        }

        String label() {
            if (!isBound()) return "Unbound";
            StringBuilder sb = new StringBuilder();
            if ((modifiers & InputEvent.CTRL_DOWN_MASK) != 0) sb.append("Ctrl+");
            if ((modifiers & InputEvent.SHIFT_DOWN_MASK) != 0) sb.append("Shift+");
            if ((modifiers & InputEvent.ALT_DOWN_MASK) != 0) sb.append("Alt+");
            if (kind == Kind.MOUSE) {
                sb.append(switch (code) {
                    case MouseEvent.BUTTON2 -> "Mouse 3 (Mid)";
                    case 4 -> "Mouse 4";
                    case 5 -> "Mouse 5";
                    default -> "Mouse " + code;
                });
            } else {
                sb.append(keyName(code));
            }
            return sb.toString();
        }

        private static String keyName(int code) {
            if (code >= KeyEvent.VK_F1 && code <= KeyEvent.VK_F12) {
                return "F" + (code - KeyEvent.VK_F1 + 1);
            }
            if (code >= KeyEvent.VK_F13 && code <= KeyEvent.VK_F24) {
                return "F" + (code - KeyEvent.VK_F13 + 13);
            }
            return switch (code) {
                case KeyEvent.VK_SPACE -> "Space";
                case KeyEvent.VK_ESCAPE -> "Esc";
                case KeyEvent.VK_ENTER -> "Enter";
                case KeyEvent.VK_TAB -> "Tab";
                case KeyEvent.VK_BACK_SPACE -> "Backspace";
                case KeyEvent.VK_UP -> "Up";
                case KeyEvent.VK_DOWN -> "Down";
                case KeyEvent.VK_LEFT -> "Left";
                case KeyEvent.VK_RIGHT -> "Right";
                default -> KeyEvent.getKeyText(code);
            };
        }
    }

    private final Path file;
    private final EnumMap<Action, Binding> bindings = new EnumMap<>(Action.class);

    volatile boolean open;
    private Category category = Category.ALL;
    private Action capturing;
    private int scroll;
    private String notice = "Click any binding to assign a key (F1-F24) or extra mouse button.";
    private Rectangle bounds = new Rectangle();

    private static final int MENU_W = 540;
    private static final int MENU_H = 434;
    private static final int LIST_TOP = 84;
    private static final int ROW_H = 34;
    private static final int VISIBLE_ROWS = 8;

    ColonyHotkeys(Path folder) {
        this.file = folder.resolve("hotkeys.properties");
        resetDefaults(false);
        load();
    }

    Binding get(Action action) {
        return bindings.getOrDefault(action, Binding.none());
    }

    boolean isCapturing() {
        return open && capturing != null;
    }

    Rectangle getBounds() {
        return bounds;
    }

    Action matchKey(KeyEvent e) {
        for (Action a : Action.values()) {
            if (get(a).matchesKey(e)) return a;
        }
        return null;
    }

    Action matchMouse(MouseEvent e) {
        for (Action a : Action.values()) {
            if (get(a).matchesMouse(e)) return a;
        }
        return null;
    }

    Integer tabIdFor(Action action) {
        return switch (action) {
            case MENU_COMBAT -> 0;
            case MENU_SKILLS -> 1;
            case MENU_QUEST -> 2;
            case MENU_INVENTORY -> 3;
            case MENU_EQUIPMENT -> 4;
            case MENU_PRAYER -> 5;
            case MENU_MAGIC -> 6;
            case MENU_FRIENDS -> 9;
            case MENU_SETTINGS -> 11;
            case MENU_EMOTES -> 12;
            case MENU_MUSIC -> 13;
            default -> null;
        };
    }

    void toggleOpen() {
        open = !open;
        capturing = null;
        if (open) {
            notice = "Click any binding to assign a key (F1-F24) or extra mouse button.";
        }
    }

    void close() {
        open = false;
        capturing = null;
    }

    void resetDefaults(boolean saveNow) {
        for (Action a : Action.values()) {
            bindings.put(a, a.defaultBinding);
        }
        capturing = null;
        notice = "Restored default Survival hotkeys.";
        if (saveNow) save();
    }

    private List<Action> visibleActions() {
        List<Action> list = new ArrayList<>();
        for (Action a : Action.values()) {
            if (category == Category.ALL || a.category == category) list.add(a);
        }
        return list;
    }

    boolean handleCaptureKey(KeyEvent e) {
        if (!open || capturing == null) return false;
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_CONTROL || code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_ALT || code == KeyEvent.VK_META) {
            return true;
        }
        if (code == KeyEvent.VK_ESCAPE && (e.getModifiersEx() & MOD_MASK) == 0) {
            notice = "Cancelled rebind for " + capturing.title + ".";
            capturing = null;
            return true;
        }
        assign(capturing, Binding.key(code, e.getModifiersEx()));
        capturing = null;
        return true;
    }

    boolean handleCaptureMouse(MouseEvent e) {
        if (!open || capturing == null) return false;
        int button = e.getButton();
        if (button == MouseEvent.BUTTON1 || button == MouseEvent.BUTTON3) {
            notice = "Left/Right click stay reserved. Use Middle, Mouse 4/5+, or a key.";
            capturing = null;
            return true;
        }
        assign(capturing, Binding.mouse(button, e.getModifiersEx()));
        capturing = null;
        return true;
    }

    private void assign(Action target, Binding next) {
        Action displaced = null;
        if (next.isBound()) {
            for (Action a : Action.values()) {
                if (a != target && get(a).equals(next)) {
                    bindings.put(a, Binding.none());
                    displaced = a;
                }
            }
        }
        bindings.put(target, next);
        save();
        notice = displaced != null
            ? "Bound " + next.label() + " to " + target.title + " (unbound " + displaced.title + ")."
            : "Bound " + next.label() + " to " + target.title + ".";
    }

    boolean handleMousePressed(int x, int y, int button) {
        if (!open) return false;
        if (!bounds.contains(x, y)) {
            if (button == MouseEvent.BUTTON1 && capturing == null) close();
            return true;
        }
        if (button != MouseEvent.BUTTON1) return true;
        int rx = x - bounds.x;
        int ry = y - bounds.y;

        // Close button
        if (rx >= MENU_W - 36 && ry <= 34) {
            close();
            return true;
        }

        // Category tabs
        if (ry >= 42 && ry <= 68) {
            Category[] cats = Category.values();
            int tabW = (MENU_W - 32 - (cats.length - 1) * 6) / cats.length;
            for (int i = 0; i < cats.length; i++) {
                int tx = 16 + i * (tabW + 6);
                if (rx >= tx && rx <= tx + tabW) {
                    category = cats[i];
                    scroll = 0;
                    capturing = null;
                    return true;
                }
            }
        }

        // Footer buttons
        if (ry >= MENU_H - 42 && ry <= MENU_H - 14) {
            if (rx >= 16 && rx <= 146) {
                resetDefaults(true);
                return true;
            }
            if (rx >= MENU_W - 106 && rx <= MENU_W - 16) {
                close();
                return true;
            }
        }

        // Action rows
        List<Action> list = visibleActions();
        if (ry >= LIST_TOP && ry < LIST_TOP + VISIBLE_ROWS * ROW_H) {
            int row = (ry - LIST_TOP) / ROW_H;
            int idx = scroll + row;
            if (idx >= 0 && idx < list.size()) {
                Action action = list.get(idx);
                if (rx >= MENU_W - 48 && rx <= MENU_W - 22) {
                    bindings.put(action, Binding.none());
                    capturing = null;
                    save();
                    notice = "Cleared binding for " + action.title + ".";
                    return true;
                }
                if (rx >= MENU_W - 196 && rx <= MENU_W - 54) {
                    capturing = (capturing == action) ? null : action;
                    notice = capturing != null
                        ? "Press any key (F1-F24), modifier combo, or extra mouse button..."
                        : "Cancelled rebind.";
                    return true;
                }
            }
        }
        return true;
    }

    boolean handleMouseWheel(int x, int y, int rotation) {
        if (!open) return false;
        if (!bounds.contains(x, y)) return true;
        int maxScroll = Math.max(0, visibleActions().size() - VISIBLE_ROWS);
        scroll = Math.max(0, Math.min(maxScroll, scroll + rotation));
        return true;
    }

    private static void drawTextShadow(Graphics2D g, String s, int x, int y, Color fg) {
        g.setColor(new Color(0x0b, 0x09, 0x07, 230));
        g.drawString(s, x + 1, y + 1);
        g.setColor(fg);
        g.drawString(s, x, y);
    }

    private static void drawOsrsBevelBox(Graphics2D g, int x, int y, int w, int h, int fillHex, boolean sunken) {
        g.setColor(new Color(fillHex));
        g.fillRect(x, y, w, h);
        Color tl = new Color(sunken ? 0x16120d : 0x7a6952);
        Color br = new Color(sunken ? 0x675845 : 0x17130e);
        g.setColor(tl);
        g.drawLine(x, y, x + w - 1, y);
        g.drawLine(x, y, x, y + h - 1);
        g.setColor(br);
        g.drawLine(x + w - 1, y + 1, x + w - 1, y + h - 1);
        g.drawLine(x + 1, y + h - 1, x + w - 1, y + h - 1);
    }

    void draw(Graphics2D g, int canvasW, int canvasH) {
        if (!open) return;
        int bx = Math.max(12, (canvasW - MENU_W) / 2);
        int by = Math.max(12, (canvasH - MENU_H) / 2);
        bounds = new Rectangle(bx, by, MENU_W, MENU_H);

        Graphics2D ui = (Graphics2D) g.create();
        ui.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        ui.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Backdrop scrim
        ui.setColor(new Color(0, 0, 0, 140));
        ui.fillRect(0, 0, canvasW, canvasH);

        // OSRS stone outer modal frame
        ui.translate(bx, by);
        ui.setColor(new Color(0x3e3529));
        ui.fillRect(0, 0, MENU_W, MENU_H);
        ui.setColor(new Color(0x14100c));
        ui.drawRect(0, 0, MENU_W - 1, MENU_H - 1);
        ui.setColor(new Color(0x73634e));
        ui.drawLine(1, 1, MENU_W - 2, 1);
        ui.drawLine(1, 1, 1, MENU_H - 2);
        ui.setColor(new Color(0x211b15));
        ui.drawLine(MENU_W - 2, 2, MENU_W - 2, MENU_H - 2);
        ui.drawLine(2, MENU_H - 2, MENU_W - 2, MENU_H - 2);
        ui.setColor(new Color(0x574938));
        ui.drawRect(3, 3, MENU_W - 7, MENU_H - 7);

        // Header stone plate + OSRS orange title
        ui.setColor(new Color(0x342c22));
        ui.fillRect(4, 4, MENU_W - 8, 32);
        ui.setColor(new Color(0x19140f));
        ui.drawLine(4, 36, MENU_W - 5, 36);
        ui.setColor(new Color(0x5d4f3d));
        ui.drawLine(4, 37, MENU_W - 5, 37);

        ui.setFont(new Font("SansSerif", Font.BOLD, 15));
        drawTextShadow(ui, "COLONY HOTKEYS", 18, 25, new Color(0xff981f));
        ui.setFont(new Font("SansSerif", Font.PLAIN, 11));
        drawTextShadow(ui, "F1-F24  ·  Modifiers  ·  Mouse 3/4/5+", 176, 24, new Color(0xd6c7a7));

        // OSRS close X stone button
        drawOsrsBevelBox(ui, MENU_W - 31, 10, 21, 20, 0x4f4132, false);
        ui.setFont(new Font("SansSerif", Font.BOLD, 13));
        drawTextShadow(ui, "×", MENU_W - 24, 24, new Color(0xff981f));

        // OSRS Category stone tabs
        Category[] cats = Category.values();
        int tabW = (MENU_W - 32 - (cats.length - 1) * 6) / cats.length;
        ui.setFont(new Font("SansSerif", Font.BOLD, 12));
        ui.setStroke(new BasicStroke(1f));
        for (int i = 0; i < cats.length; i++) {
            Category cat = cats[i];
            int tx = 16 + i * (tabW + 6);
            boolean active = cat == category;
            drawOsrsBevelBox(ui, tx, 42, tabW, 25, active ? 0x5c4a35 : 0x312920, !active);
            if (active) {
                ui.setColor(new Color(0xff981f));
                ui.drawRect(tx, 42, tabW - 1, 24);
            }
            int sw = ui.getFontMetrics().stringWidth(cat.label);
            drawTextShadow(ui, cat.label, tx + (tabW - sw) / 2, 59, active ? new Color(0xffe19c) : new Color(0xd8cbb0));
        }

        // Recessed inner list well
        int listH = VISIBLE_ROWS * ROW_H + 4;
        drawOsrsBevelBox(ui, 12, LIST_TOP - 3, MENU_W - 24, listH, 0x262019, true);

        // Action list
        List<Action> list = visibleActions();
        int maxScroll = Math.max(0, list.size() - VISIBLE_ROWS);
        scroll = Math.min(scroll, maxScroll);

        for (int i = 0; i < VISIBLE_ROWS && scroll + i < list.size(); i++) {
            Action a = list.get(scroll + i);
            int ry = LIST_TOP + i * ROW_H;
            boolean cap = capturing == a;
            drawOsrsBevelBox(ui, 16, ry, MENU_W - 40, ROW_H - 4, i % 2 == 0 ? 0x30281f : 0x29221a, false);

            ui.setFont(new Font("SansSerif", Font.BOLD, 12));
            drawTextShadow(ui, a.title, 25, ry + 14, new Color(0xffe3a8));
            ui.setFont(new Font("SansSerif", Font.PLAIN, 10));
            ui.setColor(new Color(0xc2b393));
            ui.drawString(a.description, 25, ry + 26);

            // OSRS beveled binding pill
            Binding b = get(a);
            String text = cap ? "Press key / mouse..." : b.label();
            int pillFill = cap ? 0x6a5122 : b.isBound() ? 0x4b3e2e : 0x322a21;
            drawOsrsBevelBox(ui, MENU_W - 196, ry + 4, 140, 22, pillFill, cap);
            if (cap) {
                ui.setColor(new Color(0xff981f));
                ui.drawRect(MENU_W - 196, ry + 4, 139, 21);
            }
            ui.setFont(new Font("SansSerif", Font.BOLD, 11));
            int bw = ui.getFontMetrics().stringWidth(text);
            Color bindFg = cap ? new Color(0xffe9a6) : b.isBound() ? new Color(0xfff3d4) : new Color(0x9d907a);
            drawTextShadow(ui, text, MENU_W - 196 + (140 - bw) / 2, ry + 19, bindFg);

            // OSRS red-stone Clear X button
            drawOsrsBevelBox(ui, MENU_W - 48, ry + 4, 22, 22, 0x4d2f29, false);
            drawTextShadow(ui, "×", MENU_W - 41, ry + 19, new Color(0xf0b2aa));
        }

        // OSRS Scrollbar
        if (maxScroll > 0) {
            int trackH = VISIBLE_ROWS * ROW_H - 4;
            drawOsrsBevelBox(ui, MENU_W - 20, LIST_TOP, 8, trackH, 0x1c1712, true);
            int thumbH = Math.max(24, trackH * VISIBLE_ROWS / list.size());
            int thumbY = LIST_TOP + (trackH - thumbH) * scroll / maxScroll;
            drawOsrsBevelBox(ui, MENU_W - 20, thumbY, 8, thumbH, 0x665643, false);
        }

        // Status notice
        ui.setFont(new Font("SansSerif", Font.PLAIN, 11));
        drawTextShadow(ui, notice, 18, MENU_H - 50, capturing != null ? new Color(0xffd382) : new Color(0xd8cbb0));

        // Footer buttons
        ui.setFont(new Font("SansSerif", Font.BOLD, 12));
        drawButton(ui, 16, MENU_H - 40, 130, 26, "Reset Defaults", false);
        drawButton(ui, MENU_W - 106, MENU_H - 40, 90, 26, "Close", true);
        ui.dispose();
    }

    private static void drawButton(Graphics2D g, int x, int y, int w, int h, String label, boolean accent) {
        drawOsrsBevelBox(g, x, y, w, h, accent ? 0x634d30 : 0x453a2d, false);
        if (accent) {
            g.setColor(new Color(0xff981f));
            g.drawRect(x, y, w - 1, h - 1);
        }
        int sw = g.getFontMetrics().stringWidth(label);
        drawTextShadow(g, label, x + (w - sw) / 2, y + 17, accent ? new Color(0xffe19c) : new Color(0xefe4cc));
    }

    private void load() {
        if (!Files.isRegularFile(file)) return;
        Properties props = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            props.load(reader);
            for (Action a : Action.values()) {
                String v = props.getProperty(a.name());
                if (v != null) bindings.put(a, Binding.parse(v));
            }
        } catch (IOException ignored) {
        }
    }

    private void save() {
        Properties props = new Properties();
        for (Action a : Action.values()) {
            props.setProperty(a.name(), get(a).serialize());
        }
        try {
            Path tmp = file.resolveSibling("hotkeys.tmp");
            try (var writer = Files.newBufferedWriter(tmp)) {
                props.store(writer, "Survival colony hotkeys");
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ignored) {
        }
    }
}
