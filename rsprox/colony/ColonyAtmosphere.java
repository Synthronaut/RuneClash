package colony;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.Shape;
import java.awt.Stroke;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Self-contained 3D scene tinting, night vignette, dynamic weather visuals,
 * and skybox color driven by server clock + weather state.
 */
final class ColonyAtmosphere extends Overlay {
    private static final double[][] KEYFRAMES = {
        // {minute, tintR, tintG, tintB, tintA, vignetteA, skyR, skyG, skyB}
        {0,    8,   16,  46,  98, 90, 12,  20,  46},
        {330,  16,  22,  54,  86, 76, 22,  28,  60},
        {360,  120, 68,  52,  42, 34, 96,  74,  92},
        {410,  255, 168, 92,  24, 12, 188, 148, 128},
        {450,  255, 220, 175, 6,  0,  160, 198, 228},
        {660,  255, 255, 255, 0,  0,  146, 194, 232},
        {960,  255, 210, 150, 8,  0,  168, 184, 204},
        {1020, 235, 118, 64,  36, 26, 176, 102, 82},
        {1080, 42,  46,  98,  64, 56, 52,  56,  98},
        {1140, 12,  20,  56,  92, 84, 16,  24,  58},
        {1440, 8,   16,  46,  98, 90, 12,  20,  46}
    };

    private final Client c;
    private final PartyControls p;

    ColonyAtmosphere(Client c, PartyControls p) {
        this.c = c;
        this.p = p;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_SCENE);
    }

    static double continuousMinute(PartyControls.ClockState cl) {
        long tod = ((cl.ticks() % 6000L) + 6000L) % 6000L;
        double m = 360.0 + (tod * 1440.0) / 6000.0;
        if (m >= 1440.0) m -= 1440.0;
        return m;
    }

    private static double[] sample(double minute) {
        double m = Math.max(0.0, Math.min(1440.0, minute));
        for (int i = 0; i < KEYFRAMES.length - 1; i++) {
            double[] a = KEYFRAMES[i];
            double[] b = KEYFRAMES[i + 1];
            if (m >= a[0] && m <= b[0]) {
                double t = (b[0] <= a[0]) ? 0.0 : (m - a[0]) / (b[0] - a[0]);
                double[] out = new double[a.length];
                for (int k = 0; k < a.length; k++) {
                    out[k] = a[k] + (b[k] - a[k]) * t;
                }
                return out;
            }
        }
        return KEYFRAMES[0];
    }

    private boolean isUnderground() {
        Player local = c.getLocalPlayer();
        return local != null && local.getWorldLocation().getY() >= 6400;
    }

    private String currentWeather() {
        PartyControls.WeatherState w = p.weather;
        return w != null && w.current() != null ? w.current() : "Clear";
    }

    void frame() {
        if (!p.active || p.clock == null) return;
        if (isUnderground()) {
            c.setSkyboxColor(0x080a12);
            return;
        }
        double[] v = sample(continuousMinute(p.clock));
        int sr = clamp(v[6]), sg = clamp(v[7]), sb = clamp(v[8]);
        switch (currentWeather()) {
            case "Overcast" -> { sr = blend(sr, 118, 0.45); sg = blend(sg, 128, 0.45); sb = blend(sb, 142, 0.45); }
            case "Rain"     -> { sr = blend(sr, 82, 0.55);  sg = blend(sg, 98, 0.55);  sb = blend(sb, 122, 0.55); }
            case "Storm"    -> { sr = blend(sr, 42, 0.70);  sg = blend(sg, 50, 0.70);  sb = blend(sb, 76, 0.70); }
            case "Fog"      -> { sr = blend(sr, 168, 0.65); sg = blend(sg, 176, 0.65); sb = blend(sb, 186, 0.65); }
            case "Snow"     -> { sr = blend(sr, 172, 0.50); sg = blend(sg, 188, 0.50); sb = blend(sb, 208, 0.50); }
            default -> {}
        }
        c.setSkyboxColor((sr << 16) | (sg << 8) | sb);
    }

    @Override
    public Dimension render(Graphics2D g) {
        if (!p.active || p.clock == null || p.work.view != null || isUnderground()) return null;
        int vx = p.left, vy = p.top, vw = p.right - p.left, vh = p.bottom - p.top;
        if (vw <= 0 || vh <= 0) return null;

        double[] v = sample(continuousMinute(p.clock));
        int tintAlpha = clamp(v[4]);
        int vigAlpha = clamp(v[5]);
        String weather = currentWeather();
        boolean hasWeather = !"Clear".equals(weather);
        if (tintAlpha <= 0 && vigAlpha <= 0 && !hasWeather) return null;

        Shape oldClip = g.getClip();
        g.clipRect(vx, vy, vw, vh);
        if (tintAlpha > 0) {
            g.setColor(new Color(clamp(v[1]), clamp(v[2]), clamp(v[3]), tintAlpha));
            g.fillRect(vx, vy, vw, vh);
        }

        // Weather atmospheric washes
        switch (weather) {
            case "Overcast" -> {
                g.setColor(new Color(44, 52, 62, 30));
                g.fillRect(vx, vy, vw, vh);
            }
            case "Rain" -> {
                g.setColor(new Color(24, 36, 58, 42));
                g.fillRect(vx, vy, vw, vh);
                vigAlpha = Math.max(vigAlpha, 26);
            }
            case "Storm" -> {
                g.setColor(new Color(14, 20, 40, 68));
                g.fillRect(vx, vy, vw, vh);
                vigAlpha = Math.min(130, Math.max(vigAlpha + 26, 62));
            }
            case "Fog" -> {
                g.setColor(new Color(176, 184, 192, 52));
                g.fillRect(vx, vy, vw, vh);
                vigAlpha = Math.max(vigAlpha, 44);
            }
            case "Snow" -> {
                g.setColor(new Color(176, 198, 224, 22));
                g.fillRect(vx, vy, vw, vh);
            }
            default -> {}
        }

        if (vigAlpha > 0) {
            float radius = (float) Math.hypot(vw * 0.5, vh * 0.5);
            if (radius > 1f) {
                Paint oldPaint = g.getPaint();
                Color edgeColor = "Fog".equals(weather)
                    ? new Color(165, 174, 182, Math.min(120, vigAlpha + 35))
                    : new Color(6, 10, 26, vigAlpha);
                Color midColor = "Fog".equals(weather)
                    ? new Color(165, 174, 182, 18)
                    : new Color(6, 10, 26, 0);
                RadialGradientPaint rgp = new RadialGradientPaint(
                    vx + vw * 0.5f,
                    vy + vh * 0.5f,
                    radius,
                    new float[]{0.30f, 1.0f},
                    new Color[]{midColor, edgeColor}
                );
                g.setPaint(rgp);
                g.fillRect(vx, vy, vw, vh);
                g.setPaint(oldPaint);
            }
        }

        // Animated 3D precipitation particles
        double sec = System.nanoTime() / 1_000_000_000.0;
        if ("Rain".equals(weather) || "Storm".equals(weather)) {
            boolean storm = "Storm".equals(weather);
            int count = storm ? 115 : 68;
            double speed = storm ? 980.0 : 680.0;
            int dx = storm ? -14 : -8;
            int dy = storm ? 26 : 18;
            Stroke oldStroke = g.getStroke();
            g.setStroke(new BasicStroke(storm ? 1.4f : 1.1f));
            g.setColor(new Color(188, 214, 246, storm ? 118 : 92));
            for (int i = 0; i < count; i++) {
                int h1 = hash(i * 37 + 13);
                int h2 = hash(i * 91 + 7);
                double px = vx + Math.floorMod((int) Math.round(h1 - sec * speed * 0.38), vw);
                double py = vy + Math.floorMod((int) Math.round(h2 + sec * speed), vh);
                int x1 = (int) px, y1 = (int) py;
                g.drawLine(x1, y1, x1 + dx, y1 + dy);
            }
            g.setStroke(oldStroke);
            if (storm && ((long) (sec * 6.0)) % 53L == 0L) {
                g.setColor(new Color(220, 232, 255, 38));
                g.fillRect(vx, vy, vw, vh);
            }
        } else if ("Snow".equals(weather)) {
            g.setColor(new Color(242, 248, 255, 165));
            for (int i = 0; i < 78; i++) {
                int h1 = hash(i * 43 + 19);
                int h2 = hash(i * 73 + 5);
                double drift = Math.sin(sec * 1.4 + i) * 18.0;
                int sx = vx + Math.floorMod((int) Math.round(h1 + drift + sec * 18.0), vw);
                int sy = vy + Math.floorMod((int) Math.round(h2 + sec * (58.0 + (i % 4) * 12.0)), vh);
                int sz = (i % 3 == 0) ? 3 : 2;
                g.fillOval(sx, sy, sz, sz);
            }
        }

        g.setClip(oldClip);
        return null;
    }

    private static int hash(int n) {
        int x = n * 1103515245 + 12345;
        return Math.abs((x >>> 16) ^ x);
    }

    private static int blend(int a, int b, double t) {
        return clamp(a + (b - a) * t);
    }

    private static int clamp(double d) {
        return Math.max(0, Math.min(255, (int) Math.round(d)));
    }
}
