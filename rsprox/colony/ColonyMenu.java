import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Single-player Survival main menu: saved worlds, new world creation, and
 * settings synced directly with the RuneLite .rlcustom profile.
 */
final class ColonyMenu extends JFrame {
    record WorldMeta(String id, String name, String seed, long createdAt, long lastPlayedAt,
                     long ticks, int explored, int landmarks, int logs, int oaks, String hpSummary, String daySummary) {}

    record WorldPick(String id, String name, String seed) {}

    static final Color BG = new Color(0x130e0c);
    static final Color PANEL = new Color(0x1b1410);
    static final Color CARD = new Color(0x231a15);
    static final Color CARD_SEL = new Color(0x36261a);
    static final Color LINE = new Color(0x6c5136);
    static final Color GOLD = new Color(0xffcf77);
    static final Color GOLD_DIM = new Color(0xb97c38);
    static final Color TEXT = new Color(0xf6e6c6);
    static final Color MUTED = new Color(0xd4b98e);
    static final Color ACCENT_BG = new Color(0x7c4a18);
    static final Color DANGER_BG = new Color(0x52221c);

    private final Path here;
    private final Path savesDir;
    private final Path menuSettingsFile;
    private final Path rlProfileFile;

    private final CardLayout cards = new CardLayout();
    private final JPanel body = new JPanel(cards);
    private final JPanel worldsList = new JPanel();
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton continueBtn = makeNavButton("Continue", true);
    private final JButton worldsTabBtn = makeNavButton("Saved Worlds", false);
    private final JButton newWorldTabBtn = makeNavButton("New World", false);
    private final JButton settingsTabBtn = makeNavButton("Settings", false);
    private final JLabel continueSub = new JLabel("No saved world yet");

    private final JTextField newNameField = new JTextField("Lumbridge Refuge");
    private final FounderEditor founder;
    private final CardLayout pages=new CardLayout();
    private final JPanel shell=new JPanel(pages);

    void showFounder(){showCard("new");}
    void checkFounder(){founder.checkDraft();}
    void checkSmall(){setSize(920,580);validate();founder.checkLayout();}

    private final JCheckBox chkFullscreen = makeCheck("Borderless Fullscreen on launch (F11 to toggle in-game)");
    private final JCheckBox chkHd = makeCheck("117 HD Graphics (shadows, lighting, seasonal snow)");
    private final JComboBox<String> comboAa = new JComboBox<>(new String[]{"OFF", "MSAA 2x", "MSAA 4x"});
    private final JComboBox<String> comboFps = new JComboBox<>(new String[]{"60 FPS", "144 FPS", "165 FPS", "Unlocked"});
    private final JCheckBox chkEnterChat = makeCheck("Press Enter to Chat (keeps WASD / F-keys / M free)");
    private final JCheckBox chkTimers = makeCheck("Freeze & Buff Timers overlay");
    private final JCheckBox chkExtraMouse = makeCheck("Allow Extra Mouse Buttons (Mouse 3 / 4 / 5+ hotkeys)");

    private final JPanel launchOverlay = new JPanel(new GridBagLayout());
    private final JLabel launchTitle = new JLabel("Entering world...");
    private final JLabel launchDetail = new JLabel("Starting local server...");

    private List<WorldMeta> worlds = new ArrayList<>();
    private String selectedId;
    private volatile WorldPick picked;
    private final CountDownLatch done = new CountDownLatch(1);

    ColonyMenu(Path here) {
        super("RuneClash  |  Survival");
        this.here = here;
        this.savesDir = here.resolve("saves");
        this.menuSettingsFile = here.resolve("menu-settings.properties");
        this.rlProfileFile = Path.of(System.getProperty("user.home"), ".rlcustom", "profiles2", "default-62654522896100.properties");

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) {
                done.countDown();
            }
        });
        Dimension screen=Toolkit.getDefaultToolkit().getScreenSize();
        setSize(Math.min(1176,screen.width),Math.min(739,screen.height-40));
        setMinimumSize(new Dimension(920, 580));
        setLocationRelativeTo(null);

        BufferedImage sky = RefugeArt.skyline();
        TexturePaint grain = new TexturePaint(RefugeArt.grain(), new Rectangle(0, 0, 192, 192));
        JPanel root = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics raw) {
                Graphics2D g = (Graphics2D) raw;
                g.setColor(BG);
                g.fillRect(0, 0, getWidth(), getHeight());
                int skyH = Math.min(148, getHeight() / 4);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(sky, 0, 0, getWidth(), skyH, null);
                g.setPaint(new GradientPaint(0, skyH - 40, new Color(0x13, 0x0e, 0x0c, 0), 0, skyH, BG));
                g.fillRect(0, skyH - 40, getWidth(), 40);
                g.setPaint(grain);
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        founder=new FounderEditor(here,newNameField,()->showCard("worlds"),this::createAndLaunch);
        shell.add(root,"main");
        shell.add(founder,"new");
        setContentPane(shell);

        root.add(buildSidebar(), BorderLayout.WEST);

        JPanel center = new JPanel(new BorderLayout());
        center.setOpaque(false);
        center.setBorder(new EmptyBorder(22, 24, 18, 24));
        body.setOpaque(false);
        body.add(buildWorldsView(), "worlds");
        body.add(buildSettingsView(), "settings");
        center.add(body, BorderLayout.CENTER);

        statusLabel.setForeground(GOLD);
        statusLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        statusLabel.setBorder(new EmptyBorder(10, 4, 0, 0));
        center.add(statusLabel, BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);

        setupLaunchGlass();
        loadSettings();
        refreshWorlds();
        showCard(worlds.isEmpty() ? "new" : "worlds");
    }

    WorldPick awaitChoice() throws InterruptedException {
        SwingUtilities.invokeLater(() -> {
            setVisible(true);
            toFront();
        });
        done.await();
        return picked;
    }

    void showLaunchProgress(String worldName, String detail) {
        SwingUtilities.invokeLater(() -> {
            launchTitle.setText("Entering " + worldName);
            launchDetail.setText(detail);
            getRootPane().setGlassPane(launchOverlay);
            launchOverlay.setVisible(true);
        });
    }

    void closeMenu() {
        SwingUtilities.invokeLater(() -> {
            launchOverlay.setVisible(false);
            dispose();
        });
    }

    private void setupLaunchGlass() {
        launchOverlay.setBackground(new Color(0x13, 0x0e, 0x0c, 240));
        launchOverlay.setOpaque(true);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.insets = new Insets(8, 12, 8, 12);
        launchTitle.setFont(new Font("Georgia", Font.BOLD, 30));
        launchTitle.setForeground(GOLD);
        launchDetail.setFont(new Font("SansSerif", Font.PLAIN, 15));
        launchDetail.setForeground(TEXT);
        launchOverlay.add(launchTitle, c);
        launchOverlay.add(launchDetail, c);
    }

    private JPanel buildSidebar() {
        JPanel side = new JPanel();
        side.setPreferredSize(new Dimension(256, 0));
        side.setBackground(new Color(0x18, 0x11, 0x0e, 242));
        side.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, LINE));
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 0, 1, LINE),
            new EmptyBorder(26, 20, 20, 20)));

        JLabel title = new JLabel("RUNECLASH");
        title.setFont(new Font("Georgia", Font.BOLD, 24));
        title.setForeground(GOLD);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = new JLabel("SURVIVAL  ·  COLONY SIM");
        sub.setFont(new Font("SansSerif", Font.BOLD, 11));
        sub.setForeground(MUTED);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);

        side.add(title);
        side.add(Box.createVerticalStrut(4));
        side.add(sub);
        side.add(Box.createVerticalStrut(26));

        continueBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        continueBtn.addActionListener(e -> {
            if (!worlds.isEmpty()) launchWorld(worlds.get(0));
        });
        side.add(continueBtn);
        side.add(Box.createVerticalStrut(4));
        continueSub.setFont(new Font("SansSerif", Font.PLAIN, 11));
        continueSub.setForeground(MUTED);
        continueSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(continueSub);
        side.add(Box.createVerticalStrut(22));

        for (JButton b : List.of(worldsTabBtn, newWorldTabBtn, settingsTabBtn)) {
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            side.add(b);
            side.add(Box.createVerticalStrut(10));
        }

        worldsTabBtn.addActionListener(e -> showCard("worlds"));
        newWorldTabBtn.addActionListener(e -> showCard("new"));
        settingsTabBtn.addActionListener(e -> showCard("settings"));

        side.add(Box.createVerticalGlue());
        JLabel info = new JLabel("Single-player local campaign");
        info.setFont(new Font("SansSerif", Font.PLAIN, 11));
        info.setForeground(MUTED);
        info.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(info);
        side.add(Box.createVerticalStrut(10));

        JButton quitBtn = makeNavButton("Quit", false);
        quitBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        quitBtn.addActionListener(e -> {
            picked = null;
            dispose();
        });
        side.add(quitBtn);
        return side;
    }

    private void showCard(String name) {
        pages.show(shell,name.equals("new")?"new":"main");
        if(name.equals("new")){validate();founder.focusName();return;}
        cards.show(body, name);
        styleTab(worldsTabBtn, name.equals("worlds"));
        styleTab(newWorldTabBtn, name.equals("new"));
        styleTab(settingsTabBtn, name.equals("settings"));
    }

    private JPanel buildWorldsView() {
        JPanel p = new JPanel(new BorderLayout(0, 14));
        p.setOpaque(false);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JLabel h = new JLabel("Saved Worlds");
        h.setFont(new Font("Georgia", Font.BOLD, 22));
        h.setForeground(TEXT);
        head.add(h, BorderLayout.WEST);

        JButton createQuick = makeActionButton("+ New World", true);
        createQuick.addActionListener(e -> showCard("new"));
        head.add(createQuick, BorderLayout.EAST);
        p.add(head, BorderLayout.NORTH);

        worldsList.setLayout(new BoxLayout(worldsList, BoxLayout.Y_AXIS));
        worldsList.setOpaque(false);
        JScrollPane scroll = new JScrollPane(worldsList);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        p.add(scroll, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildSettingsView() {
        JPanel p = new JPanel(new BorderLayout(0, 16));
        p.setOpaque(false);

        JLabel h = new JLabel("Game & Graphics Settings");
        h.setFont(new Font("Georgia", Font.BOLD, 22));
        h.setForeground(TEXT);
        p.add(h, BorderLayout.NORTH);

        JPanel box = new JPanel();
        box.setBackground(PANEL);
        box.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(LINE), new EmptyBorder(20, 24, 20, 24)));
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        box.add(makeSection("Display & Graphics"));
        box.add(Box.createVerticalStrut(8));
        box.add(chkFullscreen);
        box.add(Box.createVerticalStrut(6));
        box.add(chkHd);
        box.add(Box.createVerticalStrut(10));

        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(makeLabel("Anti-Aliasing:"));
        styleCombo(comboAa);
        row.add(comboAa);
        row.add(Box.createHorizontalStrut(12));
        row.add(makeLabel("FPS Cap:"));
        styleCombo(comboFps);
        row.add(comboFps);
        box.add(row);
        box.add(Box.createVerticalStrut(20));

        box.add(makeSection("Controls & Interface"));
        box.add(Box.createVerticalStrut(8));
        box.add(chkEnterChat);
        box.add(Box.createVerticalStrut(6));
        box.add(chkTimers);
        box.add(Box.createVerticalStrut(6));
        box.add(chkExtraMouse);
        box.add(Box.createVerticalStrut(22));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton saveBtn = makeActionButton("Save Settings", true);
        saveBtn.addActionListener(e -> saveSettings(true));
        JButton resetKeys = makeActionButton("Reset In-Game Hotkeys", false);
        resetKeys.addActionListener(e -> {
            try {
                Files.deleteIfExists(here.resolve("hotkeys.properties"));
                statusLabel.setText("In-game hotkeys reset to defaults (press K in-game to customize).");
            } catch (IOException ex) {
                statusLabel.setText("Could not reset hotkeys: " + ex.getMessage());
            }
        });
        actions.add(saveBtn);
        actions.add(resetKeys);
        box.add(actions);

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(box, BorderLayout.NORTH);
        p.add(wrap, BorderLayout.CENTER);
        return p;
    }

    private void refreshWorlds() {
        worlds = loadWorldsList();
        worldsList.removeAll();
        if (worlds.isEmpty()) {
            continueBtn.setEnabled(false);
            continueSub.setText("No saved worlds yet");
            JPanel empty = new JPanel(new GridBagLayout());
            empty.setOpaque(false);
            empty.setBorder(new EmptyBorder(40, 20, 40, 20));
            GridBagConstraints g = new GridBagConstraints();
            g.gridx = 0; g.insets = new Insets(8, 8, 8, 8);
            JLabel msg = new JLabel("No saved worlds yet. Start a new colony world to begin.");
            msg.setForeground(MUTED);
            msg.setFont(new Font("SansSerif", Font.PLAIN, 14));
            JButton btn = makeActionButton("Create First World", true);
            btn.addActionListener(e -> showCard("new"));
            empty.add(msg, g);
            empty.add(btn, g);
            worldsList.add(empty);
        } else {
            WorldMeta latest = worlds.get(0);
            continueBtn.setEnabled(true);
            continueSub.setText(latest.name() + "  ·  " + formatTime(latest.lastPlayedAt()));
            if (selectedId == null) selectedId = latest.id();
            for (WorldMeta w : worlds) {
                worldsList.add(makeWorldCard(w));
                worldsList.add(Box.createVerticalStrut(10));
            }
        }
        worldsList.revalidate();
        worldsList.repaint();
    }

    private JPanel makeWorldCard(WorldMeta w) {
        boolean sel = w.id().equals(selectedId);
        JPanel card = new JPanel(new BorderLayout(12, 6));
        card.setBackground(sel ? CARD_SEL : CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(sel ? GOLD : LINE),
            new EmptyBorder(12, 14, 12, 14)));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        JLabel nameLbl = new JLabel(w.name());
        nameLbl.setFont(new Font("Georgia", Font.BOLD, 16));
        nameLbl.setForeground(GOLD);
        String dayPart = w.daySummary().isEmpty() ? ("Ticks: " + w.ticks()) : w.daySummary();
        JLabel metaLbl = new JLabel("Last played: " + formatTime(w.lastPlayedAt())
            + "   ·   " + dayPart);
        metaLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        metaLbl.setForeground(MUTED);
        JLabel statsLbl = new JLabel("HP: " + w.hpSummary()
            + "   ·   Explored: " + w.explored() + " cells (" + w.landmarks() + " sites)"
            + "   ·   Logs: " + w.logs() + " / Oak: " + w.oaks());
        statsLbl.setFont(new Font("SansSerif", Font.PLAIN, 12));
        statsLbl.setForeground(TEXT);

        left.add(nameLbl);
        left.add(Box.createVerticalStrut(3));
        left.add(metaLbl);
        left.add(Box.createVerticalStrut(4));
        left.add(statsLbl);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 12));
        right.setOpaque(false);
        JButton play = makeActionButton("Play", true);
        play.addActionListener(e -> launchWorld(w));
        JButton rename = makeActionButton("Rename", false);
        rename.addActionListener(e -> renameWorld(w));
        JButton del = makeDangerButton("Delete");
        del.addActionListener(e -> deleteWorld(w));
        right.add(play);
        right.add(rename);
        right.add(del);

        card.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                selectedId = w.id();
                refreshWorlds();
            }
        });

        card.add(left, BorderLayout.CENTER);
        card.add(right, BorderLayout.EAST);
        return card;
    }

    private List<WorldMeta> loadWorldsList() {
        List<WorldMeta> out = new ArrayList<>();
        if (!Files.isDirectory(savesDir)) return out;
        try (var stream = Files.list(savesDir)) {
            for (Path dir : stream.toList()) {
                if (!Files.isDirectory(dir)) continue;
                Path meta = dir.resolve("meta.properties");
                if (!Files.isRegularFile(meta)) continue;
                Properties props = new Properties();
                try (var r = Files.newBufferedReader(meta)) {
                    props.load(r);
                }
                String id = dir.getFileName().toString();
                out.add(new WorldMeta(
                    id,
                    props.getProperty("name", id),
                    props.getProperty("seed", ""),
                    parseLong(props.getProperty("createdAt"), 0L),
                    parseLong(props.getProperty("lastPlayedAt"), 0L),
                    parseLong(props.getProperty("ticks"), 0L),
                    (int) parseLong(props.getProperty("explored"), 0L),
                    (int) parseLong(props.getProperty("landmarks"), 0L),
                    (int) parseLong(props.getProperty("logs"), 0L),
                    (int) parseLong(props.getProperty("oaks"), 0L),
                    props.getProperty("hpSummary", "—"),
                    props.getProperty("daySummary", "")
                ));
            }
        } catch (IOException ignored) {
        }
        out.sort(Comparator.comparingLong(WorldMeta::lastPlayedAt).reversed());
        return out;
    }

    private void createAndLaunch() {
        String name = newNameField.getText().trim();
        if (name.isEmpty()) name = "Lumbridge Refuge";
        String seed = "";
        String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (slug.isEmpty()) slug = "world";
        if (slug.length() > 28) slug = slug.substring(0, 28);
        String id = slug + "-" + Long.toString(System.currentTimeMillis() % 1000000L);
        if(createWorldRecord(id, name, seed)==null)return;
        saveSettings(false);
        picked = new WorldPick(id, name, seed);
        showLaunchProgress(name, "Preparing local world server...");
        done.countDown();
    }

    WorldMeta createWorldRecord(String id, String name, String seed) {
        Path dir = savesDir.resolve(id);
        long now = System.currentTimeMillis();
        String defaultDay = "Day 1 · Spring 1, Yr 1 · 06:30 Dawn";
        try {
            Properties props = new Properties();
            founder.write(props);
            Files.createDirectories(savesDir);
            Files.createDirectory(dir);
            props.setProperty("id", id);
            props.setProperty("name", name);
            props.setProperty("seed", seed);
            props.setProperty("createdAt", Long.toString(now));
            props.setProperty("lastPlayedAt", Long.toString(now));
            props.setProperty("ticks", "0");
            props.setProperty("explored", "0");
            props.setProperty("landmarks", "0");
            props.setProperty("logs", "0");
            props.setProperty("oaks", "0");
            props.setProperty("daySummary", defaultDay);
            Path tmp = dir.resolve("meta.tmp");
            try (var w = Files.newBufferedWriter(tmp)) {
                props.store(w, "Survival world metadata");
            }
            Files.move(tmp, dir.resolve("meta.properties"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return new WorldMeta(id, name, seed, now, now, 0, 0, 0, 0, 0, props.getProperty("hpSummary"), defaultDay);
        } catch (IOException | IllegalArgumentException ex) {
            founder.error(ex instanceof IOException ? "Could not create the save folder. Check permissions." : ex.getMessage());
            return null;
        }
    }

    private void launchWorld(WorldMeta w) {
        saveSettings(false);
        picked = new WorldPick(w.id(), w.name(), w.seed());
        showLaunchProgress(w.name(), "Preparing local world server...");
        done.countDown();
    }

    private void renameWorld(WorldMeta w) {
        String next = JOptionPane.showInputDialog(this, "Enter new world name:", w.name());
        if (next == null || next.isBlank()) return;
        Path meta = savesDir.resolve(w.id()).resolve("meta.properties");
        Properties props = new Properties();
        try {
            if (Files.isRegularFile(meta)) {
                try (var r = Files.newBufferedReader(meta)) { props.load(r); }
            }
            props.setProperty("name", next.trim());
            Path tmp = meta.resolveSibling("meta.tmp");
            try (var wr = Files.newBufferedWriter(tmp)) { props.store(wr, "Survival world metadata"); }
            Files.move(tmp, meta, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            refreshWorlds();
            statusLabel.setText("Renamed world to \"" + next.trim() + "\".");
        } catch (IOException ex) {
            statusLabel.setText("Rename failed: " + ex.getMessage());
        }
    }

    private void deleteWorld(WorldMeta w) {
        int ans = JOptionPane.showConfirmDialog(this,
            "Delete saved world \"" + w.name() + "\" permanently?", "Delete World",
            JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ans != JOptionPane.YES_OPTION) return;
        Path dir = savesDir.resolve(w.id());
        try {
            if (Files.isDirectory(dir)) {
                try (var walk = Files.walk(dir)) {
                    for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
                }
            }
            if (w.id().equals(selectedId)) selectedId = null;
            refreshWorlds();
            statusLabel.setText("Deleted \"" + w.name() + "\".");
        } catch (IOException ex) {
            statusLabel.setText("Delete failed: " + ex.getMessage());
        }
    }

    private void loadSettings() {
        Properties menuProps = new Properties();
        if (Files.isRegularFile(menuSettingsFile)) {
            try (var r = Files.newBufferedReader(menuSettingsFile)) { menuProps.load(r); } catch (IOException ignored) {}
        }
        Properties rlProps = new Properties();
        if (Files.isRegularFile(rlProfileFile)) {
            try (var r = Files.newBufferedReader(rlProfileFile)) { rlProps.load(r); } catch (IOException ignored) {}
        }
        chkFullscreen.setSelected(!"false".equalsIgnoreCase(menuProps.getProperty("fullscreen", "true")));
        boolean hdOn = "true".equalsIgnoreCase(rlProps.getProperty("runelite.hdplugin", menuProps.getProperty("hd", "true")));
        chkHd.setSelected(hdOn);
        String aa = rlProps.getProperty("hd.antiAliasingMode", "MSAA_2");
        comboAa.setSelectedItem(aa.equals("MSAA_4") ? "MSAA 4x" : aa.equals("DISABLED") ? "OFF" : "MSAA 2x");
        boolean unlock = "true".equalsIgnoreCase(rlProps.getProperty("hd.unlockFps", "true"));
        String fps = rlProps.getProperty("hd.fpsTarget", "165");
        if (!unlock && fps.equals("60")) comboFps.setSelectedItem("60 FPS");
        else if (fps.equals("144")) comboFps.setSelectedItem("144 FPS");
        else if (fps.equals("165")) comboFps.setSelectedItem("165 FPS");
        else comboFps.setSelectedItem("Unlocked");

        chkEnterChat.setSelected(!"false".equalsIgnoreCase(rlProps.getProperty("runelite.keyremappingplugin", "true")));
        chkTimers.setSelected(!"false".equalsIgnoreCase(rlProps.getProperty("runelite.timersandbuffsplugin", "true")));
        chkExtraMouse.setSelected(!"true".equalsIgnoreCase(rlProps.getProperty("runelite.blockExtraMouseButtons", "false")));
    }

    void saveSettings(boolean announce) {
        try {
            Properties menuProps = new Properties();
            menuProps.setProperty("fullscreen", Boolean.toString(chkFullscreen.isSelected()));
            menuProps.setProperty("hd", Boolean.toString(chkHd.isSelected()));
            Path mTmp = menuSettingsFile.resolveSibling("menu-settings.tmp");
            try (var w = Files.newBufferedWriter(mTmp)) { menuProps.store(w, "Survival launcher settings"); }
            Files.move(mTmp, menuSettingsFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);

            if (Files.isRegularFile(rlProfileFile)) {
                Map<String, String> updates = new LinkedHashMap<>();
                updates.put("runelite.hdplugin", Boolean.toString(chkHd.isSelected()));
                updates.put("runelite.gpuplugin", Boolean.toString(!chkHd.isSelected()));
                String aaSel = (String) comboAa.getSelectedItem();
                String aaVal = "OFF".equals(aaSel) ? "DISABLED" : "MSAA 4x".equals(aaSel) ? "MSAA_4" : "MSAA_2";
                updates.put("hd.antiAliasingMode", aaVal);
                String fpsSel = (String) comboFps.getSelectedItem();
                if ("60 FPS".equals(fpsSel)) {
                    updates.put("hd.unlockFps", "false");
                    updates.put("hd.fpsTarget", "60");
                } else if ("144 FPS".equals(fpsSel)) {
                    updates.put("hd.unlockFps", "true");
                    updates.put("hd.fpsTarget", "144");
                } else if ("165 FPS".equals(fpsSel)) {
                    updates.put("hd.unlockFps", "true");
                    updates.put("hd.fpsTarget", "165");
                } else {
                    updates.put("hd.unlockFps", "true");
                    updates.put("hd.fpsTarget", "240");
                }
                updates.put("runelite.keyremappingplugin", Boolean.toString(chkEnterChat.isSelected()));
                updates.put("keyremapping.cameraRemap", "false");
                updates.put("keyremapping.fkeyRemap", "false");
                updates.put("runelite.timersandbuffsplugin", Boolean.toString(chkTimers.isSelected()));
                updates.put("timers.showFreezes", Boolean.toString(chkTimers.isSelected()));
                updates.put("runelite.blockExtraMouseButtons", Boolean.toString(!chkExtraMouse.isSelected()));
                updates.put("runelite.wikiplugin", "false");
                updates.put("wiki.showWikiMinimapButton", "false");
                patchProperties(rlProfileFile, updates);
            }
            if (announce) statusLabel.setText("Settings saved.");
        } catch (IOException ex) {
            statusLabel.setText("Could not save settings: " + ex.getMessage());
        }
    }

    private static void patchProperties(Path file, Map<String, String> updates) throws IOException {
        List<String> lines = Files.readAllLines(file);
        Set<String> seen = new HashSet<>();
        List<String> out = new ArrayList<>(lines.size() + updates.size());
        for (String line : lines) {
            int eq = line.indexOf('=');
            if (eq > 0 && !line.startsWith("#")) {
                String k = line.substring(0, eq);
                if (updates.containsKey(k)) {
                    out.add(k + "=" + updates.get(k));
                    seen.add(k);
                    continue;
                }
            }
            out.add(line);
        }
        for (var e : updates.entrySet()) {
            if (!seen.contains(e.getKey())) out.add(e.getKey() + "=" + e.getValue());
        }
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, out);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    void captureScreenshot(Path outPng) {
        try {
            SwingUtilities.invokeAndWait(() -> {
                setVisible(true);
                validate();
                BufferedImage img = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                paint(g);
                g.dispose();
                try { ImageIO.write(img, "png", outPng.toFile()); } catch (IOException ignored) {}
            });
        } catch (Exception ignored) {
        }
    }


    private static long parseLong(String s, long def) {
        if (s == null) return def;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return def; }
    }

    private static String formatTime(long ms) {
        if (ms <= 0) return "New";
        return new SimpleDateFormat("MMM d, HH:mm").format(new Date(ms));
    }

    private static JLabel makeLabel(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(TEXT);
        l.setFont(new Font("SansSerif", Font.BOLD, 13));
        return l;
    }

    private static JLabel makeSection(String text) {
        JLabel l = new JLabel(text.toUpperCase(Locale.ROOT));
        l.setForeground(GOLD);
        l.setFont(new Font("SansSerif", Font.BOLD, 12));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static JCheckBox makeCheck(String text) {
        JCheckBox c = new JCheckBox(text);
        c.setOpaque(false);
        c.setForeground(TEXT);
        c.setFont(new Font("SansSerif", Font.PLAIN, 13));
        c.setFocusPainted(false);
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    static void styleField(JTextField f) {
        f.setBackground(new Color(0x1d1713));
        f.setForeground(TEXT);
        f.setCaretColor(GOLD);
        f.setFont(new Font("SansSerif", Font.PLAIN, 14));
        f.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(LINE), new EmptyBorder(7, 10, 7, 10)));
    }

    static void styleCombo(JComboBox<String> c) {
        c.setBackground(CARD);
        c.setForeground(TEXT);
        c.setFont(new Font("SansSerif", Font.PLAIN, 12));
    }

    private static JButton makeNavButton(String text, boolean accent) {
        JButton b = new JButton(text);
        b.setMaximumSize(new Dimension(216, 40));
        b.setPreferredSize(new Dimension(216, 40));
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setFont(new Font("SansSerif", Font.BOLD, 13));
        b.setBackground(accent ? ACCENT_BG : CARD);
        b.setForeground(accent ? GOLD : TEXT);
        b.setBorder(BorderFactory.createLineBorder(accent ? GOLD_DIM : LINE));
        return b;
    }

    private static void styleTab(JButton b, boolean active) {
        b.setBackground(active ? CARD_SEL : CARD);
        b.setForeground(active ? GOLD : TEXT);
        b.setBorder(BorderFactory.createLineBorder(active ? GOLD : LINE));
    }

    static JButton makeActionButton(String text, boolean accent) {
        JButton b = new JButton(text);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setFont(new Font("SansSerif", Font.BOLD, 12));
        b.setBackground(accent ? ACCENT_BG : CARD);
        b.setForeground(accent ? GOLD : TEXT);
        b.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(accent ? GOLD_DIM : LINE), new EmptyBorder(7, 14, 7, 14)));
        return b;
    }

    private static JButton makeDangerButton(String text) {
        JButton b = new JButton(text);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setFont(new Font("SansSerif", Font.BOLD, 12));
        b.setBackground(DANGER_BG);
        b.setForeground(new Color(0xf5b7b7));
        b.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0x884444)), new EmptyBorder(7, 12, 7, 12)));
        return b;
    }
}
