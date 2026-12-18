package colony;

import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.EnumMap;
import java.util.EnumSet;
import net.runelite.api.widgets.WidgetInfo;

// Draw in native, unstretched canvas coordinates. Only capture the panel,
// legend filters, and deliberate corner picks. Normal map dragging, zoom and close stay native.
final class GatheringMap {
    private final PartyControls party;
    GatheringMap(PartyControls party) { this.party = party; }

    enum Tab { ORDERS, SETTLEMENT, SURVIVORS }

    enum LandmarkCategory {
        WORKSTATION("Work", new Color(0xff9f43)),
        MINE("Mines", new Color(0x48dbfb)),
        TREE("Trees", new Color(0x2ecc71)),
        BANK("Banks", new Color(0xfeca57));

        final String label;
        final Color color;
        LandmarkCategory(String label, Color color) {
            this.label = label;
            this.color = color;
        }

        static LandmarkCategory classify(String name) {
            if (name == null) return WORKSTATION;
            String n = name.toLowerCase();
            if (n.equals("mine")) return MINE;
            if (n.equals("bank")) return BANK;
            if (n.equals("willow") || n.equals("maple") || n.equals("yew") || n.equals("magic tree")) return TREE;
            return WORKSTATION;
        }
    }

    record Plan(int target, int stock, int carried, int x1, int y1, int x2, int y2, int trees, String reason, int[] sites, boolean priority) {
        static Plan read(String value) {
            String[] s = value.split(",", -1);
            int[] sites = s.length < 10 || s[9].isEmpty() ? new int[0]
                : java.util.Arrays.stream(s[9].split(":")).mapToInt(Integer::parseInt).toArray();
            return new Plan(n(s[0]), n(s[1]), n(s[2]), n(s[3]), n(s[4]), n(s[5]), n(s[6]), n(s[7]), s[8], sites, s[10].equals("1"));
        }
        static int n(String s) { return Integer.parseInt(s); }
    }

    final Plan[] plans = new Plan[2];
    int homeX, homeY, kind;
    volatile Tab tab = Tab.ORDERS;
    volatile boolean marking, exploring, showFallen = true;
    final EnumSet<LandmarkCategory> visibleCategories = EnumSet.allOf(LandmarkCategory.class);
    final java.util.Set<Integer> cells = new java.util.HashSet<>();
    final java.util.Map<Integer, String> landmarks = new java.util.LinkedHashMap<>();
    String lastCells = "", lastPlaces = "";

    boolean known(int x, int y) { return cells.contains((x & ~7) * 16384 + (y & ~7)); }

    Point first;
    String hint = "";
    final Color[] tint = {new Color(0x94e5b2), new Color(0xffbf69)};
    static final int WIDTH = 224, HEIGHT = 368;

    record View(Rectangle bounds, int px, int py, double left, double bottom, float zoom) {
        int x(int world) { return (int) Math.round(left + (world + 0.5) * zoom); }
        int y(int world) { return (int) Math.round(bottom - (world + 0.5) * zoom); }
        Point tile(int x, int y) { return new Point((int) Math.floor((x - left) / zoom), (int) Math.floor((bottom - y) / zoom)); }
        boolean panel(int x, int y) { return x >= px && x < px + WIDTH && y >= py && y < py + HEIGHT; }
    }

    volatile View view;
    int firstSurvivor;
    void scroll(int step){
        firstSurvivor=Math.max(0,Math.min(party.members.length-2,firstSurvivor+step));
    }
    void reveal(int i){
        firstSurvivor=Math.max(0,Math.min(i,Math.max(i-1,firstSurvivor)));
        scroll(0);
    }
    private boolean offered(){
        return party.encounter[0].equals("OFFERED") &&
            party.encounter[2].equals(Long.toString(party.members[party.selected].id()));
    }

    void read(String[] f) {
        plans[0] = Plan.read(f[8]);
        plans[1] = Plan.read(f[9]);
        String[] base = f[10].split(",");
        homeX = Integer.parseInt(base[0]);
        homeY = Integer.parseInt(base[1]);
        if (!f[11].equals(lastCells)) {
            cells.clear();
            for (String s : f[11].split(":")) if (!s.isEmpty()) cells.add(Integer.parseInt(s));
            lastCells = f[11];
        }
        if (!f[12].equals(lastPlaces)) {
            landmarks.clear();
            for (String s : f[12].split(":"))
                if (!s.isEmpty()) {
                    int i = s.indexOf(',');
                    landmarks.put(Integer.parseInt(s.substring(0, i)), s.substring(i + 1));
                }
            lastPlaces = f[12];
        }
    }

    void frame() {
        var c = party.c;
        var widget = c.getWidget(WidgetInfo.WORLD_MAP_VIEW);
        if (widget == null || widget.isHidden() || widget.getBounds().isEmpty()) {
            view = null;
            marking = exploring = false;
            first = null;
            return;
        }
        var b = widget.getBounds();
        var map = c.getWorldMap();
        float z = map.getWorldMapZoom();
        if (!(z > 0) || map.getWorldMapRenderer() == null || !map.getWorldMapRenderer().isLoaded()) return;
        var centre = map.getWorldMapPosition();
        double left = b.x - (centre.getX() - (int) Math.ceil(b.width / z) / 2) * (double) z;
        double bottom = b.y + b.height + (centre.getY() - (int) Math.ceil(b.height / z) / 2) * (double) z;
        view = new View(b, b.x + 10, b.y + 12, left, bottom, z);
    }

    private Rectangle legendBar(View v) {
        int lx = v.bounds.x + 8;
        int ly = v.bounds.y + v.bounds.height - 32;
        return new Rectangle(lx, ly, 376, 24);
    }

    boolean captures(int x, int y, boolean shift) {
        View v = view;
        if (v == null) return false;
        boolean overLegend = legendBar(v).contains(x, y);
        if (!v.panel(x, y) && !overLegend && !((marking || exploring) && v.bounds.contains(x, y))) return false;
        if (x >= v.bounds.getMaxX() - 35 && y <= v.bounds.y + 35) return false;
        party.input.add(() -> click(v, x, y, shift));
        return true;
    }

    private int pack(Point t) { return t.x * 16384 + t.y; }

    private void click(View v, int x, int y, boolean shift) {
        if (view == null) return;
        if (v.panel(x, y)) {
            int a = x - v.px, b = y - v.py;
            hint = "";
            // Bottom view switcher tabs (y=332..358)
            if (b >= 332 && b < 360) {
                marking = false;
                first = null;
                if (a < 76) tab = Tab.ORDERS;
                else if (a < 150) tab = Tab.SETTLEMENT;
                else tab = Tab.SURVIVORS;
                return;
            }
            if (tab == Tab.ORDERS) {
                if (b >= 32 && b < 56) {
                    kind = a < 112 ? 0 : 1;
                    marking = exploring = false;
                    first = null;
                } else if (b >= 88 && b < 112) {
                    if (a < 44 || a >= 180) party.send("target", kind, (a < 44 ? -1 : 1) * (shift ? 10 : 1));
                } else if (b >= 121 && b < 146) {
                    marking = !marking;
                    exploring = false;
                    first = null;
                } else if (b >= 182 && b < 206) {
                    if (a < 112) party.send("target", kind, -999);
                    else party.send("take", kind, 0);
                } else if (b >= 213 && b < 237) {
                    party.send("auto", 0, 0);
                } else if (b >= 244 && b < 268) {
                    marking = exploring = false;
                    first = null;
                    party.send(a < 112 ? "anywhere" : "prefer", kind, 0);
                } else if (b >= 275 && b < 299) {
                    exploring = !exploring;
                    marking = false;
                    first = null;
                }
            } else if (tab == Tab.SETTLEMENT) {
                if (b >= 8 && b < 30 && a >= 146) {
                    party.send("pause", 0, 0);
                } else if (b>=34 && b<76){
                    if(a>=155)party.build.show=!party.build.show;
                    else {party.send("map",0,0);party.build.enter();}
                } else if (b >= 286 && b < 312) {
                    if (a < 76) tab = Tab.ORDERS;
                    else if (a < 145) party.send("save", 0, 0);
                    else party.hotkeys.toggleOpen();
                }
            } else if (tab == Tab.SURVIVORS) {
                if (b >= 8 && b < 30 && a >= 146) {
                    party.send("pause", 0, 0);
                    return;
                }
                if(b>=6&&b<30&&a>=80){scroll(a<112?-1:1);return;}
                if(b>=267&&b<296&&!party.encounter[0].equals("RECRUITED")){
                    if(a<107)party.send("explore",3087,3230);
                    else party.send(offered()?"invite":"review",0,0);
                    return;
                }
                if (b >= 36 && b < 212) {
                    int idx = firstSurvivor + (b - 36) / 88;
                    int cy = (b - 36) % 88;
                    if (idx >= 0 && idx < party.members.length && cy >= 58 && cy < 80) {
                        if (a >= 10 && a < 59) {
                            party.focus(idx);
                        } else if (a >= 61 && a < 111) {
                            party.sendFor(idx, "auto", 0, 0);
                        } else if (a >= 113 && a < 161) {
                            party.sendFor(idx, "stop", 0, 0);
                        } else if (a >= 163 && a < 214) {
                            if (party.selected != idx) party.focus(idx);
                            exploring = !exploring;
                            marking = false;
                            first = null;
                        }
                    } else if (idx >= 0 && idx < party.members.length) {
                        party.focus(idx);
                    }
                }
            }
            return;
        }

        // Legend category filter pills (+ Fallen death markers toggle)
        Rectangle leg = legendBar(v);
        if (leg.contains(x, y)) {
            LandmarkCategory[] cats = LandmarkCategory.values();
            int pillCount = cats.length + 1;
            int pillW = (leg.width - 8) / pillCount;
            int idx = (x - leg.x - 4) / pillW;
            if (idx >= 0 && idx < cats.length) {
                LandmarkCategory cat = cats[idx];
                if (visibleCategories.contains(cat)) visibleCategories.remove(cat);
                else visibleCategories.add(cat);
            } else if (idx == cats.length) {
                showFallen = !showFallen;
            }
            return;
        }

        Point tile = v.tile(x, y);
        if (tile.x < 1 || tile.y < 1 || tile.x > 16382 || tile.y > 16382) {
            hint = "Outside surface";
            return;
        }
        hint = "";
        if (exploring) {
            party.send("explore", tile.x, tile.y);
            exploring = false;
            return;
        }
        if (first == null) {
            first = tile;
            return;
        }
        party.send(kind == 0 ? "logs" : "oak", pack(first), pack(tile));
        first = null;
        marking = false;
    }

    private void box(Graphics2D g, View v, int x1, int y1, int x2, int y2, Color color, boolean fill) {
        double z = v.zoom;
        var r = new Rectangle2D.Double(v.x(Math.min(x1, x2)) - z / 2, v.y(Math.max(y1, y2)) - z / 2,
            (Math.abs(x1 - x2) + 1) * z, (Math.abs(y1 - y2) + 1) * z);
        if (fill) {
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 50));
            g.fill(r);
        }
        g.setColor(color);
        g.draw(r);
    }

    private void button(Graphics2D g, int x, int y, int w, String label, boolean on) {
        button(g, x, y, w, 23, label, on);
    }

    private void button(Graphics2D g, int x, int y, int w, int h, String label, boolean on) {
        g.setColor(new Color(on ? 0x486246 : 0x394040));
        g.fillRoundRect(x, y, w, h, 5, 5);
        g.setColor(new Color(on ? 0xffda86 : 0x858576));
        g.drawRoundRect(x, y, w, h, 5, 5);
        g.setColor(on ? new Color(0xffe6ab) : Color.WHITE);
        g.drawString(label, x + (w - g.getFontMetrics().stringWidth(label)) / 2, y + h / 2 + 4);
    }

    // Draw over unexplored terrain, including native icons. A rectangular cutout
    // per explored cell is aligned to the same tile edges as the markers.
    private void fog(Graphics2D g, View v) {
        var holes = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        holes.append(v.bounds, false);
        for (int cell : cells) {
            double x = v.left + (cell / 16384) * v.zoom, y = v.bottom - (cell % 16384 + 8) * v.zoom;
            if (v.bounds.intersects(x, y, 8 * v.zoom, 8 * v.zoom))
                holes.append(new Rectangle2D.Double(x, y, 8 * v.zoom, 8 * v.zoom), false);
        }
        var shade = (Graphics2D) g.create();
        shade.clip(holes);
        var b = v.bounds;
        shade.setPaint(new GradientPaint(b.x, b.y, new Color(0x273338), b.x, b.y + b.height, new Color(0x121b20)));
        shade.fill(b);
        shade.setColor(new Color(0x1424caca, true));
        int step = Math.max(8, (int) (32 * v.zoom));
        for (int x = b.x + Math.floorMod((int) v.left - b.x, step); x < b.x + b.width; x += step)
            shade.drawLine(x, b.y, x, b.y + b.height);
        for (int y = b.y + Math.floorMod((int) v.bottom - b.y, step); y < b.y + b.height; y += step)
            shade.drawLine(b.x, y, b.x + b.width, y);
        shade.dispose();
    }

    private void drawFallenMarker(Graphics2D g, PartyControls.FallenMember fm, int x, int y) {
        Color border = fm.bonesRecovered() ? new Color(0xffd382) : new Color(0xff5c5c);
        Color stone = fm.bonesRecovered() ? new Color(0x6d5d47) : new Color(0x4a3836);
        g.setColor(Color.BLACK);
        g.fillRoundRect(x - 7, y - 9, 14, 16, 8, 8);
        g.fillRect(x - 7, y - 1, 14, 9);
        g.setColor(stone);
        g.fillRoundRect(x - 5, y - 7, 10, 13, 6, 6);
        g.fillRect(x - 5, y - 1, 10, 7);
        g.setColor(border);
        g.drawRoundRect(x - 6, y - 8, 11, 14, 6, 6);
        // Cross / grave emblem
        g.setColor(new Color(0xf4ead2));
        g.fillRect(x - 1, y - 5, 2, 8);
        g.fillRect(x - 3, y - 3, 6, 2);
        label(g, fm.name(), x + 9, y + 4, fm.bonesRecovered() ? new Color(0xffe6a3) : new Color(0xff9b8f));
    }

    private void drawFallenHoverCard(Graphics2D g, PartyControls.FallenMember fm, int px, int py, Rectangle bounds) {
        String title = "Fallen: " + fm.name() + "  (Day " + fm.diedDay() + " · " + fm.diedTime() + ")";
        String cause = "Cause: " + fm.cause();
        String salvage = "Body: (" + fm.x() + ", " + fm.y() + ")  ·  Tombstone: +" + fm.memorialXp() + " " + fm.affinitySkill() + " XP";
        String state = fm.bonesRecovered()
            ? "Bones recovered — ready to build Tombstone"
            : fm.visited()
                ? "Body visited — pick up bones at grave"
                : "Unvisited — visit body & bring back bones";
        FontMetrics fmBold = g.getFontMetrics(new Font("SansSerif", Font.BOLD, 11));
        int cw = Math.max(220, Math.max(fmBold.stringWidth(title), Math.max(fmBold.stringWidth(cause), Math.max(fmBold.stringWidth(salvage), fmBold.stringWidth(state)))) + 20);
        int ch = 74;
        int x = Math.max(bounds.x + 8, Math.min(bounds.x + bounds.width - cw - 8, px));
        int y = Math.max(bounds.y + 8, Math.min(bounds.y + bounds.height - ch - 8, py));

        g.setColor(new Color(0x28, 0x20, 0x1a, 255));
        g.fillRect(x, y, cw, ch);
        g.setColor(fm.bonesRecovered() ? new Color(0xffd382) : new Color(0xff5c5c));
        g.drawRect(x, y, cw - 1, ch - 1);

        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        g.setColor(new Color(0xff9b8f));
        g.drawString(title, x + 9, y + 16);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g.setColor(new Color(0xf0e4ca));
        g.drawString(cause, x + 9, y + 32);
        g.setColor(new Color(0xffe082));
        g.drawString(salvage, x + 9, y + 48);
        g.setColor(fm.bonesRecovered() ? new Color(0x88e3a1) : new Color(0xffb86b));
        g.drawString(state, x + 9, y + 64);
    }

    private void drawLandmarkMarker(Graphics2D g, LandmarkCategory cat, int x, int y) {
        g.setStroke(new BasicStroke(1.2f));
        switch (cat) {
            case WORKSTATION -> {
                Polygon diamond = new Polygon(new int[]{x, x + 5, x, x - 5}, new int[]{y - 5, y, y + 5, y}, 4);
                g.setColor(Color.BLACK);
                g.fillPolygon(diamond);
                g.setColor(cat.color);
                g.fillPolygon(new int[]{x, x + 3, x, x - 3}, new int[]{y - 3, y, y + 3, y}, 4);
            }
            case MINE -> {
                Polygon tri = new Polygon(new int[]{x, x + 5, x - 5}, new int[]{y - 5, y + 4, y + 4}, 3);
                g.setColor(Color.BLACK);
                g.fillPolygon(tri);
                g.setColor(cat.color);
                g.fillPolygon(new int[]{x, x + 3, x - 3}, new int[]{y - 3, y + 3, y + 3}, 3);
            }
            case TREE -> {
                g.setColor(Color.BLACK);
                g.fillOval(x - 5, y - 5, 10, 10);
                g.setColor(cat.color);
                g.fillOval(x - 3, y - 3, 6, 6);
            }
            case BANK -> {
                g.setColor(Color.BLACK);
                g.fillRect(x - 5, y - 5, 10, 10);
                g.setColor(cat.color);
                g.fillRect(x - 3, y - 3, 6, 6);
            }
        }
    }

    private EnumMap<LandmarkCategory, Integer> countCategories() {
        EnumMap<LandmarkCategory, Integer> counts = new EnumMap<>(LandmarkCategory.class);
        for (LandmarkCategory c : LandmarkCategory.values()) counts.put(c, 0);
        for (String name : landmarks.values()) {
            LandmarkCategory c = LandmarkCategory.classify(name);
            counts.put(c, counts.get(c) + 1);
        }
        return counts;
    }

    void draw(Graphics2D source) {
        View v = view;
        if (v == null) return;
        Graphics2D g = (Graphics2D) source.create();
        g.clip(v.bounds);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        fog(g, v);
        g.setStroke(new BasicStroke(2f));
        var p = plans[kind];
        if (p.x1 > 0) box(g, v, p.x1, p.y1, p.x2, p.y2, tint[kind], true);
        for (int site : p.sites) {
            int x = v.x(site / 16384), y = v.y(site % 16384);
            g.setColor(new Color(0x152220));
            g.fillOval(x - 4, y - 4, 8, 8);
            g.setColor(tint[kind]);
            g.fillOval(x - 2, y - 2, 4, 4);
        }
        if (first != null) {
            var mouse = party.c.getMouseCanvasPosition();
            var t = v.tile(mouse.getX(), mouse.getY());
            box(g, v, first.x, first.y, t.x, t.y, tint[kind], true);
        }

        var cursor = party.c.getMouseCanvasPosition();
        String hover = "";
        for (var entry : landmarks.entrySet()) {
            LandmarkCategory cat = LandmarkCategory.classify(entry.getValue());
            if (!visibleCategories.contains(cat)) continue;
            int id = entry.getKey();
            int lx = id / 16384, lz = id % 16384;
            int x = v.x(lx), y = v.y(lz);
            drawLandmarkMarker(g, cat, x, y);
            if (Math.abs(cursor.getX() - x) <= 6 && Math.abs(cursor.getY() - y) <= 6) {
                hover = entry.getValue() + "  ·  " + cat.label + "  ·  (" + lx + ", " + lz + ")";
            }
        }

        var build=party.build;
        if(build.origin!=null){
            int sx=v.x(build.origin.x),sy=v.y(build.origin.y);
            if(build.show){
                g.setColor(new Color(0xffca66));
                for(Point t:build.plots)g.drawRect(v.x(t.x-4),v.y(t.y+4),Math.round(8*v.zoom),Math.round(8*v.zoom));
                g.drawRect(v.x(build.origin.x-6),v.y(build.origin.y+6),Math.round(12*v.zoom),Math.round(12*v.zoom));
            }
            g.setColor(new Color(0x55ffdf));g.drawOval(v.x(build.pad.x)-4,v.y(build.pad.y)-4,8,8);
            g.setColor(new Color(0xffa737));g.fillPolygon(new int[]{sx,sx+12,sx},new int[]{sy-19,sy-15,sy-10},3);
            g.drawLine(sx,sy,sx,sy-19);
            int ly=sy-48;
            g.drawLine(sx,sy-19,sx-18,ly+3);
            label(g,build.name,sx-20-g.getFontMetrics().stringWidth(build.name),ly,new Color(0xffdc82));
            if(Math.abs(cursor.getX()-sx)<10&&Math.abs(cursor.getY()-sy)<15)hover=build.name+"  ·  Return "+build.pad.x+", "+build.pad.y;
        }
        int hx = v.x(homeX), hy = v.y(homeY);
        g.setColor(Color.BLACK);
        g.fillRect(hx - 6, hy - 6, 12, 12);
        g.setColor(new Color(0xffdc82));
        g.fillRect(hx - 4, hy - 4, 8, 8);
        label(g, "Stockpile", hx + 9, hy + 19, new Color(0xffdc82));
        if (Math.abs(cursor.getX() - hx) <= 7 && Math.abs(cursor.getY() - hy) <= 7) {
            hover = "Stockpile  ·  Logs " + plans[0].stock + " / Oak " + plans[1].stock + "  ·  (" + homeX + ", " + homeY + ")";
        }

        for (int i = 0; i < party.members.length; i++) {
            var m = party.members[i];
            int x = v.x(m.x()), y = v.y(m.y());
            if (m.goalX() > 0) {
                int tx = v.x(m.goalX()), ty = v.y(m.goalY());
                g.setColor(party.color(i));
                g.drawLine(x, y, tx, ty);
                g.drawOval(tx - 5, ty - 5, 10, 10);
            }
            g.setColor(Color.BLACK);
            g.fillOval(x - 5, y - 5, 10, 10);
            g.setColor(party.color(i));
            g.fillOval(x - 3, y - 3, 6, 6);
            label(g, m.name(), x + 8, y - 5 - 13 * (i%3), party.color(i));
            if (Math.abs(cursor.getX() - x) <= 7 && Math.abs(cursor.getY() - y) <= 7) {
                hover = m.name() + "  ·  " + m.task() + "  ·  " + m.hp() + "/" + m.maxHp() + " HP  ·  (" + m.x() + ", " + m.y() + ")";
            }
        }

        PartyControls.FallenMember hoveredFallen = null;
        if (showFallen && party.fallen.length > 0) {
            for (var fm : party.fallen) {
                int fx = v.x(fm.x()), fy = v.y(fm.y());
                drawFallenMarker(g, fm, fx, fy);
                if (Math.abs(cursor.getX() - fx) <= 8 && Math.abs(cursor.getY() - fy) <= 8) {
                    hoveredFallen = fm;
                }
            }
        }

        if (hoveredFallen != null) {
            drawFallenHoverCard(g, hoveredFallen, cursor.getX() + 12, cursor.getY() - 16, v.bounds);
        } else if (!hover.isEmpty()) {
            label(g, hover, cursor.getX() + 9, cursor.getY() - 12, Color.WHITE);
        }

        // Legend & clickable category filter bar
        Rectangle leg = legendBar(v);
        g.setColor(new Color(14, 20, 22, 225));
        g.fillRoundRect(leg.x, leg.y, leg.width, leg.height, 6, 6);
        g.setColor(new Color(0x4b5958));
        g.setStroke(new BasicStroke(1f));
        g.drawRoundRect(leg.x, leg.y, leg.width, leg.height, 6, 6);
        EnumMap<LandmarkCategory, Integer> counts = countCategories();
        LandmarkCategory[] cats = LandmarkCategory.values();
        int pillCount = cats.length + 1;
        int pillW = (leg.width - 8) / pillCount;
        g.setFont(new Font("SansSerif", Font.BOLD, 10));
        for (int i = 0; i < pillCount; i++) {
            int px = leg.x + 4 + i * pillW;
            if (i < cats.length) {
                LandmarkCategory cat = cats[i];
                boolean on = visibleCategories.contains(cat);
                g.setColor(new Color(on ? 0x263235 : 0x161c1e));
                g.fillRoundRect(px + 1, leg.y + 3, pillW - 3, leg.height - 6, 4, 4);
                g.setColor(on ? cat.color : new Color(0x5a6564));
                g.fillOval(px + 5, leg.y + 9, 6, 6);
                String txt = cat.label + " " + counts.get(cat);
                g.setColor(on ? Color.WHITE : new Color(0x768180));
                g.drawString(txt, px + 14, leg.y + 16);
            } else {
                boolean on = showFallen;
                g.setColor(new Color(on ? 0x3b2222 : 0x161c1e));
                g.fillRoundRect(px + 1, leg.y + 3, pillW - 3, leg.height - 6, 4, 4);
                g.setColor(on ? new Color(0xff5c5c) : new Color(0x5a6564));
                g.fillOval(px + 5, leg.y + 9, 6, 6);
                String txt = "Fallen " + party.fallen.length;
                g.setColor(on ? new Color(0xffbbbb) : new Color(0x768180));
                g.drawString(txt, px + 14, leg.y + 16);
            }
        }

        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        label(g, cells.size() + " explored cells  ·  " + landmarks.size() + " landmarks", leg.x + leg.width + 10,
            v.bounds.y + v.bounds.height - 15, new Color(0xe3dbbc));
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        label(g, "×", v.bounds.x + v.bounds.width - 22, v.bounds.y + 20, new Color(0xffce82));

        // Left side panel
        g.setClip(source.getClip());
        g.translate(v.px, v.py);
        g.setColor(new Color(18, 24, 26, 242));
        g.fillRoundRect(0, 0, WIDTH, HEIGHT, 10, 10);
        g.setColor(new Color(0x475554));
        g.setStroke(new BasicStroke(1f));
        g.drawRoundRect(0, 0, WIDTH, HEIGHT, 10, 10);
        g.setFont(new Font("SansSerif", Font.BOLD, 12));

        switch (tab) {
            case ORDERS -> drawOrdersPanel(g, p);
            case SETTLEMENT -> drawSettlementPanel(g, counts);
            case SURVIVORS -> drawSurvivorsPanel(g);
        }

        // Bottom view switcher tabs
        g.setColor(new Color(0x313d3f));
        g.drawLine(8, 326, WIDTH - 8, 326);
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        button(g, 8, 333, 66, 25, "Orders", tab == Tab.ORDERS);
        button(g, 77, 333, 72, 25, "Settlement", tab == Tab.SETTLEMENT);
        button(g, 152, 333, 64, 25, "Survivors", tab == Tab.SURVIVORS);
        g.dispose();
    }

    private void drawOrdersPanel(Graphics2D g, Plan p) {
        g.setColor(new Color(0xffd382));
        g.drawString("WOODCUTTING", 11, 21);
        g.setColor(Color.WHITE);
        g.drawString(party.paused ? "Paused" : "Lv " + (kind == 0 ? 1 : 15), 171, 21);
        button(g, 10, 32, 98, "Logs", kind == 0);
        button(g, 116, 32, 98, "Oak logs", kind == 1);
        g.setColor(tint[kind]);
        g.drawString(p.stock + " stored   /   " + p.carried + " in transit", 13, 76);
        button(g, 10, 88, 34, "−", false);
        button(g, 180, 88, 34, "+", false);
        String goal = "Target   " + p.target;
        g.drawString(goal, 112 - g.getFontMetrics().stringWidth(goal) / 2, 104);
        button(g, 10, 121, 204, marking ? "Cancel selection" : p.x1 == 0 ? "Limit to area" : "Redraw area  ·  " + p.trees + " known", marking);
        g.setColor(tint[kind]);
        g.drawString(marking ? (first == null ? "Pick first corner" : "Pick opposite corner") : exploring ? "Pick a destination" : p.reason, 12, 166);
        button(g, 10, 182, 98, "Stop order", false);
        button(g, 116, 182, 98, "Take 1", false);
        var m = party.members[party.selected];
        button(g, 10, 213, 204, m.name() + "   /   " + (m.manual() ? "Hold" : "Auto"), !m.manual());
        button(g, 10, 244, 98, "Anywhere", p.x1 == 0);
        button(g, 116, 244, 98, p.priority ? "First priority" : "Prioritize", p.priority);
        button(g, 10, 275, 204, exploring ? "Cancel trip" : "Explore with " + m.name(), exploring);
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 11f));
        g.setColor(new Color(0xe3dbbc));
        String help = "Shift ±10    ·    Idle helpers work";
        if (party.message.startsWith("Move to") || party.message.startsWith("Stockpile") || party.message.startsWith("Backpack"))
            help = party.message;
        if (marking) help = "Unknown areas require scouting";
        if (exploring) help = "Manual trip puts survivor on Hold";
        if (party.message.equals("No walking route")) help = party.message;
        g.drawString(hint.isEmpty() ? help : hint, 11, 317);
    }

    private void drawSettlementPanel(Graphics2D g, EnumMap<LandmarkCategory, Integer> counts) {
        g.setColor(new Color(0xffd382));
        g.drawString("SETTLEMENT", 11, 21);
        button(g, 146, 8, 68, 20, party.paused ? "Paused" : "Active", !party.paused);

        // Anchor & knowledge
        g.setColor(new Color(0x202a2d));
        g.fillRoundRect(10, 34, 204, 42, 6, 6);
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        g.setColor(new Color(0xffdc82));
        button(g,13,35,138,21,party.build.origin==null?"Claim a home":"Build / Relocate",true);
        button(g,155,35,57,21,"Bounds",party.build.show);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g.setColor(new Color(0xd2ccb4));
        var cl = party.clock;
        if (cl != null) {
            String t = String.format("%02d:%02d", cl.minuteOfDay() / 60, cl.minuteOfDay() % 60);
            String wStr = party.weather != null ? (" · " + party.weather.current()) : "";
            g.drawString("Day " + cl.totalDay() + " · " + cl.season() + " " + cl.dayOfSeason() + " · " + t + " " + cl.phase() + wStr, 18, 67);
        } else {
            g.drawString("Explored " + cells.size() + " cells  ·  " + landmarks.size() + " sites", 18, 67);
        }

        // Stockpile & orders
        g.setColor(new Color(0x202a2d));
        g.fillRoundRect(10, 82, 204, 72, 6, 6);
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        g.setColor(Color.WHITE);
        g.drawString("STOCKPILE & ORDERS", 18, 98);
        g.setColor(tint[0]);
        g.drawString("Logs: " + plans[0].stock + "/" + plans[0].target + " (+" + plans[0].carried + ")", 18, 116);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g.drawString(plans[0].reason, 18, 128);
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        g.setColor(tint[1]);
        g.drawString("Oak: " + plans[1].stock + "/" + plans[1].target + " (+" + plans[1].carried + ")", 18, 143);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g.drawString(plans[1].reason, 116, 143);

        // Workforce
        int working = 0, idle = 0, hold = 0;
        for (var m : party.members) {
            if (m.manual()) hold++;
            else if (m.task().equals("Idle")) idle++;
            else working++;
        }
        g.setColor(new Color(0x202a2d));
        g.fillRoundRect(10, 160, 204, 74, 6, 6);
        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        g.setColor(Color.WHITE);
        g.drawString("WORKFORCE  (" + working + " active / " + idle + " idle / " + hold + " hold)", 18, 176);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int i = 0; i < Math.min(3,party.members.length); i++) {
            var m = party.members[i];
            g.setColor(party.color(i));
            g.drawString(m.name() + ": " + m.task() + (m.manual() ? " [Hold]" : ""), 18, 193 + i * 15);
        }

        // Known infrastructure & future crafting
        g.setColor(new Color(0x202a2d));
        g.fillRoundRect(10, 240, 204, 42, 6, 6);
        g.setFont(new Font("SansSerif", Font.PLAIN, 10));
        g.setColor(new Color(0xdfe6e3));
        g.drawString("Workstations " + counts.get(LandmarkCategory.WORKSTATION)
            + "   Mines " + counts.get(LandmarkCategory.MINE), 18, 256);
        g.drawString("Rare Trees " + counts.get(LandmarkCategory.TREE)
            + "   Banks " + counts.get(LandmarkCategory.BANK), 18, 272);

        g.setFont(new Font("SansSerif", Font.BOLD, 11));
        button(g, 10, 288, 62, 24, "Orders", false);
        button(g, 76, 288, 66, 24, "Save", false);
        button(g, 146, 288, 68, 24, "Hotkeys (" + party.hotkeys.get(ColonyHotkeys.Action.HOTKEY_MENU).label() + ")", false);
    }

    private void drawSurvivorsPanel(Graphics2D g) {
        g.setColor(new Color(0xffd382));
        g.drawString("SURVIVORS", 11, 21);
        button(g, 146, 8, 68, 20, party.paused ? "Paused" : "Active", !party.paused);

        button(g,80,8,29,20,"▲",false);
        button(g,112,8,29,20,"▼",false);
        for (int i=firstSurvivor; i<Math.min(firstSurvivor+2,party.members.length); i++) {
            var m = party.members[i];
            var st = party.stats[i];
            int cy = 36 + (i-firstSurvivor) * 88;
            boolean sel = i == party.selected;
            g.setColor(new Color(sel ? 0x263437 : 0x1e272a));
            g.fillRoundRect(8, cy, 208, 82, 6, 6);
            g.setColor(sel ? new Color(0xffda86) : new Color(0x415050));
            g.drawRoundRect(8, cy, 208, 82, 6, 6);

            g.setFont(new Font("SansSerif", Font.BOLD, 12));
            g.setColor(party.color(i));
            g.drawString((i + 1) + ". " + (m.name().length()>9?m.name().substring(0,8)+"…":m.name()), 14, cy + 16);
            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(m.hp() * 3 <= m.maxHp() ? new Color(0xff8776) : Color.WHITE);
            g.drawString(m.hp() + "/" + m.maxHp() + " HP", 104, cy + 16);
            g.setColor(m.manual() ? new Color(0xd8a866) : new Color(0x7fe09a));
            g.drawString(m.manual() ? "Hold" : "Auto", 174, cy + 16);

            g.setFont(new Font("SansSerif", Font.PLAIN, 10));
            g.setColor(new Color(0xd6d1be));
            String bag = st != null ? (" · Bag " + (28 - st.freeSlots()) + "/28") : "";
            g.drawString(m.task() + " · (" + m.x() + "," + m.y() + ")" + bag, 14, cy + 32);

            if (st != null) {
                g.setColor(new Color(0xa9bab8));
                g.drawString(st.weapon() + " · WC" + st.wc() + " Rng" + st.rng() + " Mag" + st.mag() + " Fish" + st.fish(), 14, cy + 46);
            }

            g.setFont(new Font("SansSerif", Font.BOLD, 10));
            button(g, 12, cy + 56, 46, 20, "Focus", sel);
            button(g, 61, cy + 56, 48, 20, m.manual() ? "Auto" : "Hold", !m.manual());
            button(g, 112, cy + 56, 48, 20, "Stop", false);
            button(g, 163, cy + 56, 49, 20, exploring && sel ? "Pick..." : "Explore", exploring && sel);
        }

        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g.setColor(new Color(0xe3dbbc));
        var selected=party.members[party.selected];
        String state=party.encounter[0];
        g.setColor(new Color(0xffd382));
        g.setFont(new Font("SansSerif",Font.BOLD,11));
        if(state.equals("RECRUITED")){
            g.drawString("Draynor  ·  Fisher recruited",12,229);
            g.drawString(selected.name()+"  ·  "+selected.background(),12,249);
            g.drawString("★ "+skill(selected.affinity()),12,266);
            g.drawString("Focus   "+skill(selected.firstFocus())+" / "+skill(selected.secondFocus()),12,284);
        }else{
            g.drawString("DRAYNOR  /  "+(state.equals("UNDISCOVERED")?"A broken drying rack":party.encounter[3]+" · Fisher"),12,224);
            g.setFont(new Font("SansSerif",Font.PLAIN,11));
            g.setColor(new Color(0xe3dbbc));
            g.drawString(offered()?"★ Fishing 22 · Cooking 15 · HP 12":"Take 1 regular log to the docks.",12,242);
            g.drawString(offered()?"Net and trout · Repair costs 1 log":"Review the fisher before inviting.",12,257);
            button(g,10,269,94,24,"Go to docks",false);
            button(g,110,269,104,24,offered()?"Invite · 1 log":"Review",offered());
        }
        g.setFont(new Font("SansSerif",Font.PLAIN,11));
        String note = exploring ? "Click destination on map for " + party.members[party.selected].name()
            : hint.isEmpty() ? party.message : hint;
        g.drawString(note, 11, 316);
    }

    private String skill(int i){
        return net.runelite.api.Skill.values()[i].getName();
    }

    private void label(Graphics2D g, String s, int x, int y, Color color) {
        g.setColor(new Color(0xcc000000, true));
        g.fillRoundRect(x - 3, y - 12, g.getFontMetrics().stringWidth(s) + 6, 15, 4, 4);
        g.setColor(color);
        g.drawString(s, x, y);
    }
}
