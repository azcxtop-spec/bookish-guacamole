package dev.nebula.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class Draw {
    public static final int TEXT = 0xFFEDEDF0, LINE = 0x28FFFFFF;
    public static int BG, CARD, CARD_OFF, FIELD, DIM;

    /** Cząsteczki w tle okna. */
    public enum Effect { STARS, PETALS, BUBBLES, LEAVES, EMBERS, SNOW }

    public record Theme(String name, int accent, int bg, int card, int cardOff, int field, int dim, Effect effect) {}

    public static final Theme[] THEMES = {
            new Theme("Nebula", 0xFFA970FF, 0xE8121118, 0x90322C48, 0x60262236, 0xFF292536, 0xFF918CA6, Effect.STARS),
            new Theme("Midnight", 0xFF5B8CFF, 0xE80D1018, 0x9026304A, 0x601C2438, 0xFF20283C, 0xFF8791AA, Effect.STARS),
            new Theme("Ocean", 0xFF22C7D6, 0xE80B1418, 0x901F3A42, 0x60182C34, 0xFF1C323A, 0xFF83A0A8, Effect.BUBBLES),
            new Theme("Emerald", 0xFF34D399, 0xE80C1411, 0x901F3A30, 0x60182C25, 0xFF1C332B, 0xFF85A297, Effect.LEAVES),
            new Theme("Sunset", 0xFFFF8A4C, 0xE816100E, 0x90443028, 0x60332520, 0xFF3A2A24, 0xFFAD9990, Effect.EMBERS),
            new Theme("Crimson", 0xFFF2495C, 0xE8150E10, 0x9044262C, 0x60331D22, 0xFF3A2228, 0xFFAB9095, Effect.EMBERS)};
    public static int theme, previousTheme;
    /** Zaokrąglenie rogów: każdy motyw ma inny kształt. */
    private static final int[] RADIUS = {10, 6, 14, 12, 8, 3};
    private static final long SWITCH_MS = 600;
    private static long switchedAt;
    /** Kolory, z których startuje przejście. */
    private static int fromAccent, fromBg, fromCard, fromCardOff, fromField, fromDim, fromRadius;

    static { apply(1); }

    public static void setTheme(int index) {
        if (index == theme) return;
        fromAccent = accent();
        fromBg = BG;
        fromCard = CARD;
        fromCardOff = CARD_OFF;
        fromField = FIELD;
        fromDim = DIM;
        fromRadius = radius();
        previousTheme = theme;
        theme = index;
        switchedAt = System.currentTimeMillis();
        update();
    }

    /** Postęp zmiany motywu od 0 do 1, z wyhamowaniem na końcu. */
    public static float progress() {
        float t = Math.min(1, (System.currentTimeMillis() - switchedAt) / (float) SWITCH_MS);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** Wywoływane co klatkę, żeby kolory płynnie przechodziły. */
    public static void update() { apply(progress()); }

    private static void apply(float p) {
        Theme t = THEMES[theme];
        BG = blend(fromBg, t.bg(), p);
        CARD = blend(fromCard, t.card(), p);
        CARD_OFF = blend(fromCardOff, t.cardOff(), p);
        FIELD = blend(fromField, t.field(), p);
        DIM = blend(fromDim, t.dim(), p);
    }

    private static int blend(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int x = a >>> shift & 255, y = b >>> shift & 255;
            out |= Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }

    public static int accent() {
        float p = progress();
        return p >= 1 ? THEMES[theme].accent() : blend(fromAccent, THEMES[theme].accent(), p);
    }

    public static int radius() {
        return Math.round(fromRadius + (RADIUS[theme] - fromRadius) * progress());
    }

    /** Animowane tło; pozycje wynikają z czasu, więc nic nie trzeba przechowywać. */
    public static void effect(DrawContext c, Theme t, int x, int y, int w, int h, int count) {
        double time = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
        Effect e = t.effect();
        boolean rising = e == Effect.BUBBLES || e == Effect.EMBERS;
        double speed = switch (e) {
            case STARS -> 0;
            case SNOW -> 14;
            case EMBERS -> 20;
            default -> 11;
        };
        int rgb = t.accent() & 0xFFFFFF;
        c.enableScissor(x, y, x + w, y + h);
        for (int i = 0; i < count; i++) {
            double fall = (i * 67.7 + time * speed * (0.7 + (i % 5) * 0.15)) % (h + 10);
            int py = y + (int) (rising ? h - fall : fall - 10);
            int px = x + (int) ((i * 97.3) % w + (e == Effect.STARS ? 0 : Math.sin(time + i) * 7));
            int size = 2 + i % 3;
            int alpha = e == Effect.STARS ? (int) (60 + 50 * Math.sin(time * 2 + i)) : 90;
            int color = (alpha << 24) | (e == Effect.SNOW ? 0xFFFFFF : rgb);
            switch (e) {
                case PETALS, LEAVES -> {
                    round(c, px, py, size + 2, size, 2, color);
                    round(c, px + 2, py + size - 1, size + 1, size, 2, color);
                }
                case STARS -> {
                    c.fill(px - 1, py, px + 2, py + 1, color);
                    c.fill(px, py - 1, px + 1, py + 2, color);
                }
                default -> round(c, px, py, size, size, size / 2, color);
            }
        }
        c.disableScissor();
    }

    private static final Identifier FONT = Identifier.of("nebulaclient", "ui");

    /** Gładki zaokrąglony prostokąt, rysowany w pikselach ekranu. */
    public static void round(DrawContext c, float fx, float fy, float fw, float fh, int r, int color) {
        int s = (int) MinecraftClient.getInstance().getWindow().getScaleFactor();
        c.getMatrices().push();
        c.getMatrices().scale(1f / s, 1f / s, 1);
        // ułamkowe współrzędne dają płynny ruch co do piksela ekranu
        int x = Math.round(fx * s), y = Math.round(fy * s);
        int w = Math.round(fw * s), h = Math.round(fh * s);
        r = Math.min(r * s, Math.min(w, h) / 2);
        c.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            double exact = r - Math.sqrt(r * r - dy * dy);
            int inset = (int) Math.ceil(exact);
            // częściowo pokryty piksel na krawędzi (wygładzanie)
            int edge = ((int) ((color >>> 24) * (inset - exact)) << 24) | (color & 0xFFFFFF);
            for (int row : new int[]{y + i, y + h - i - 1}) {
                c.fill(x + inset, row, x + w - inset, row + 1, color);
                if (inset > 0 && (edge >>> 24) > 3) {
                    c.fill(x + inset - 1, row, x + inset, row + 1, edge);
                    c.fill(x + w - inset, row, x + w - inset + 1, row + 1, edge);
                }
            }
        }
        c.getMatrices().pop();
    }

    /** Gwiazdka w logo: pięcioramienna, z wygładzonymi bokami. */
    public static void star(DrawContext c, int x, int y, int size, int color) {
        int s = (int) MinecraftClient.getInstance().getWindow().getScaleFactor();
        c.getMatrices().push();
        c.getMatrices().scale(1f / s, 1f / s, 1);
        int d = size * s;
        double outer = d / 2.0, inner = outer * 0.45, cx = d / 2.0, cy = d * 0.55;
        double[] vx = new double[10], vy = new double[10];
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / 5;
            double r = i % 2 == 0 ? outer : inner;
            vx[i] = cx + Math.cos(angle) * r;
            vy[i] = cy + Math.sin(angle) * r;
        }
        double[] cross = new double[10];
        for (int py = 0; py < d; py++) {
            double sample = py + 0.5;
            int n = 0;
            for (int i = 0, j = 9; i < 10; j = i++) {
                if ((vy[i] > sample) != (vy[j] > sample)) {
                    cross[n++] = vx[i] + (sample - vy[i]) / (vy[j] - vy[i]) * (vx[j] - vx[i]);
                }
            }
            java.util.Arrays.sort(cross, 0, n);
            int row = y * s + py;
            for (int k = 0; k + 1 < n; k += 2) {
                double from = cross[k], to = cross[k + 1];
                int left = (int) Math.ceil(from), right = (int) Math.floor(to);
                if (right < left) continue;
                c.fill(x * s + left, row, x * s + right, row + 1, color);
                // częściowo pokryte piksele na krawędziach
                int alpha = color >>> 24, rgb = color & 0xFFFFFF;
                int la = (int) (alpha * (left - from)), ra = (int) (alpha * (to - right));
                if (la > 3) c.fill(x * s + left - 1, row, x * s + left, row + 1, (la << 24) | rgb);
                if (ra > 3) c.fill(x * s + right, row, x * s + right + 1, row + 1, (ra << 24) | rgb);
            }
        }
        c.getMatrices().pop();
    }

    public static void icon(DrawContext c, String name, int x, int y, int size, int color) {
        int s = (int) MinecraftClient.getInstance().getWindow().getScaleFactor();
        Identifier id = Identifier.of("nebulaclient", "textures/icon/" + name + ".png");
        int px = size * s;
        c.getMatrices().push();
        c.getMatrices().scale(1f / s, 1f / s, 1);
        c.drawTexture(RenderLayer::getGuiTextured, id, x * s, y * s, 0, 0, px, px, px, px, color);
        c.getMatrices().pop();
    }

    private static Text styled(String s) {
        return Text.literal(s).styled(style -> style.withFont(FONT));
    }

    public static void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(MinecraftClient.getInstance().textRenderer, styled(s), x, y, color, false);
    }

    public static int width(String s) {
        return MinecraftClient.getInstance().textRenderer.getWidth(styled(s));
    }

    public static String trim(String s, int max) {
        while (!s.isEmpty() && width(s) > max) s = s.substring(0, s.length() - 1);
        return s;
    }
}
