package dev.nebula.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.math.RotationAxis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

public class ClickGuiScreen extends Screen {
    /** Klikalny prostokąt, budowany od nowa przy każdym renderze. */
    private record Hit(int x, int y, int w, int h, BiConsumer<Double, Integer> action, Setting slider) {
        boolean has(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private final List<Hit> hits = new ArrayList<>();
    private Module.Category category = Module.Category.HUD;
    private String search = "";
    private boolean themes;
    private boolean swallowChar;
    private Module binding;
    private Hit dragging;
    private int scroll, maxScroll;

    /** Wartości animacji; klucz to (obiekt, nazwa). */
    private record Key(Object owner, String what) {}
    private final Map<Key, Float> anims = new HashMap<>();
    private long lastFrame = System.nanoTime();
    private float dt;
    private Setting openList;
    private String tooltip;
    private int tooltipX, tooltipY, mouseX, mouseY;

    /** Płynnie dochodzi do celu, niezależnie od FPS. */
    private float anim(Object owner, String what, float target, float start, float speed) {
        Key k = new Key(owner, what);
        float v = anims.getOrDefault(k, start);
        v += (target - v) * (float) (1 - Math.exp(-dt * speed));
        if (Math.abs(target - v) < 0.002f) v = target;
        anims.put(k, v);
        return v;
    }

    private float anim(Object owner, String what, float target) {
        return anim(owner, what, target, target, 16);
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int x = a >>> shift & 255, y = b >>> shift & 255;
            out |= Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }

    /** Przezroczystość; minimum 4, bo tekst z alfą 0 gra rysuje jako pełny. */
    private static int fade(int color, float t) {
        return Math.max(4, Math.round((color >>> 24) * t)) << 24 | color & 0xFFFFFF;
    }

    private boolean over(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    public ClickGuiScreen() { super(Text.literal("Nebula Client")); }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        hits.clear();
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        long now = System.nanoTime();
        dt = Math.min(0.05f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        tooltip = null;
        float open = anim(this, "open", 1, 0, 12);
        c.fill(0, 0, width, height, fade(0x50000000, open));
        int w = Math.min(520, width - 12), h = Math.min(328, height - 12);
        int x = (width - w) / 2, y = (height - h) / 2 + Math.round((1 - open) * 18);
        Draw.round(c, x, y, w, h, 9, Draw.BG);
        Draw.effect(c, Draw.THEMES[Draw.theme], x + 4, y + 4, w - 8, h - 8, 28);

        // pasek boczny
        int side = 112;
        c.fill(x + side, y + 8, x + side + 1, y + h - 8, Draw.LINE);
        Draw.star(c, x + side / 2 - 16, y + 10, 32, Draw.accent());
        centered(c, "Nebula", x + side / 2, y + 47, Draw.TEXT);
        centered(c, "Client", x + side / 2, y + 59, Draw.accent());
        Draw.text(c, "MODULES", x + 14, y + 76, Draw.DIM);
        int sy = y + 87;
        for (Module.Category cat : Module.Category.values()) {
            sidebar(c, x + 8, sy, cat.name().toLowerCase(Locale.ROOT), nice(cat), !themes && cat == category, () -> {
                category = cat;
                themes = false;
                resetList();
                scroll = 0;
                search = "";
            });
            sy += 25;
        }
        c.fill(x + 12, sy + 2, x + side - 12, sy + 3, Draw.LINE);
        sidebar(c, x + 8, sy + 7, "theme", "Themes", themes, () -> {
            themes = true;
            resetList();
            scroll = 0;
            search = "";
        });
        sidebar(c, x + 8, sy + 32, "edit", "Edit HUD", false, () -> client.setScreen(new HudEditorScreen()));
        if (client.player != null && y + h - 30 >= sy + 56) {
            PlayerSkinDrawer.draw(c, client.player.getSkinTextures(), x + 12, y + h - 28, 18);
            Draw.text(c, Draw.trim(client.player.getName().getString(), side - 44), x + 36, y + h - 23, Draw.TEXT);
        }

        // nagłówek i szukajka
        int left = x + side + 12, right = x + w - 10;
        boolean searching = !search.isEmpty();
        String title = searching ? "Search results" : themes ? "Themes" : nice(category);
        Draw.text(c, title, left, y + 18, Draw.TEXT);
        Draw.round(c, right - 170, y + 10, 170, 22, 6, Draw.CARD_OFF);
        Draw.icon(c, "search", right - 163, y + 17, 8, Draw.DIM);
        Draw.text(c, searching ? search + "_" : "Search modules...", right - 150, y + 17,
                searching ? Draw.TEXT : Draw.DIM);
        c.fill(left - 4, y + 40, right + 4, y + 41, Draw.LINE);

        int top = y + 47, bottom = y + h - 18;
        maxScroll = 0;
        if (themes && !searching) {
            int tileW = (right - left - 6) / 2;
            for (int t = 0; t < Draw.THEMES.length; t++) {
                Draw.Theme th = Draw.THEMES[t];
                int tx = left + (t % 2) * (tileW + 6), ty = top + 2 + (t / 2) * 58, index = t;
                if (t == Draw.theme) Draw.round(c, tx - 1, ty - 1, tileW + 2, 54, 8, th.accent());
                Draw.round(c, tx, ty, tileW, 52, 7, th.bg() | 0xFF000000);
                Draw.effect(c, th, tx + 3, ty + 3, tileW - 6, 46, 8);
                Draw.text(c, th.name(), tx + 9, ty + 9, Draw.TEXT);
                Draw.round(c, tx + 9, ty + 33, tileW - 18, 8, 4, th.field());
                Draw.round(c, tx + 9, ty + 33, (tileW - 18) * 2 / 3, 8, 4, th.accent());
                hit(tx, ty, tileW, 52, top, bottom, (mx, button) -> Draw.setTheme(index), null);
            }
            return;
        }

        // dwie kolumny kart
        int colW = (right - left - 6) / 2;
        float smooth = anim(this, "scroll", scroll);
        float enter = anim(this, "enter", 1, 0, 11);
        int base = top - Math.round(smooth) + Math.round((1 - enter) * 14);
        int[] colY = {base, base};
        int i = 0;
        c.enableScissor(left, top, right, bottom);
        for (Module m : Modules.ALL) {
            boolean match = searching
                    ? m.name.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))
                    : m.category == category;
            if (!match) continue;
            int col = i++ % 2;
            colY[col] += card(c, m, left + col * (colW + 6), colY[col], colW, top, bottom) + 6;
        }
        c.disableScissor();
        maxScroll = Math.max(0, Math.max(colY[0], colY[1]) - base - (bottom - top));
        scroll = Math.min(scroll, maxScroll);
        Draw.text(c, i + " modules", left, y + h - 13, Draw.DIM);
        if (tooltip != null) {
            int tw = Draw.width(tooltip) + 12;
            int tx = Math.max(4, Math.min(width - tw - 4, tooltipX - tw / 2));
            Draw.round(c, tx - 1, tooltipY - 1, tw + 2, 18, 5, Draw.LINE);
            Draw.round(c, tx, tooltipY, tw, 16, 4, Draw.BG | 0xFF000000);
            Draw.text(c, tooltip, tx + 6, tooltipY + 4, Draw.TEXT);
        }
    }

    private void resetList() {
        openList = null;
        anims.keySet().removeIf(k -> k.what().equals("enter") || k.what().equals("scroll"));
    }

    private static String nice(Module.Category cat) {
        return cat == Module.Category.HUD ? "HUD" : cat.name().charAt(0) + cat.name().substring(1).toLowerCase(Locale.ROOT);
    }

    private void centered(DrawContext c, String s, int cx, int y, int color) {
        Draw.text(c, s, cx - Draw.width(s) / 2, y, color);
    }

    private void sidebar(DrawContext c, int x, int y, String icon, String label, boolean active, Runnable run) {
        float a = anim(label, "active", active ? 1 : 0);
        float hover = anim(label, "hover", over(x, y, 96, 22) ? 1 : 0);
        Draw.round(c, x, y, 96, 22, 6, mix(Draw.CARD_OFF, Draw.CARD, Math.max(a, hover * 0.6f)));
        Draw.round(c, x, y + 11 - 6 * a, 2, 12 * a, 1, Draw.accent());
        int shift = Math.round(2 * Math.max(a, hover));
        Draw.icon(c, icon, x + 8 + shift, y + 6, 10, mix(Draw.DIM, Draw.accent(), a));
        Draw.text(c, label, x + 26 + shift, y + 7, mix(Draw.DIM, Draw.TEXT, a));
        hits.add(new Hit(x, y, 96, 22, (mx, b) -> run.run(), null));
    }

    private void hit(int x, int y, int w, int h, int top, int bottom, BiConsumer<Double, Integer> a, Setting slider) {
        // przycinamy obszar kliknięcia do widocznej części listy
        int y1 = Math.max(y, top), y2 = Math.min(y + h, bottom);
        if (y2 > y1) hits.add(new Hit(x, y1, w, y2 - y1, a, slider));
    }

    private static final int HEADER = 30;

    private int card(DrawContext c, Module m, int x, int y, int w, int top, int bottom) {
        float exp = anim(m, "expand", m.expanded ? 1 : 0, m.expanded ? 1 : 0, 14);
        float on = anim(m, "on", m.enabled ? 1 : 0);
        int body = bodyHeight(m);
        int h = HEADER + Math.round(body * exp);
        if (y + h <= top || y >= bottom) return h;

        float hover = anim(m, "hover", over(x, y, w, HEADER) && mouseY >= top && mouseY < bottom ? 1 : 0);
        Draw.round(c, x, y, w, h, 7, mix(mix(Draw.CARD_OFF, Draw.CARD, on), Draw.CARD, hover * 0.7f));

        // klik w nagłówek rozwija, środkowy przycisk ustawia bind
        hit(x, y, w, HEADER, top, bottom, (mx, b) -> {
            if (b == 2) binding = m;
            else toggleExpand(m);
        }, null);

        // przełącznik
        int tx = x + w - 30;
        Draw.round(c, tx, y + 8, 24, 13, 6, mix(Draw.FIELD, Draw.accent(), on));
        Draw.round(c, tx + 2 + 11 * on, y + 10, 9, 9, 4, mix(Draw.DIM, Draw.TEXT, on));
        hit(tx, y + 6, 24, 17, top, bottom, (mx, b) -> m.enabled = !m.enabled, null);

        // strzałka obracana razem z rozwijaniem
        int ax = tx - 15;
        chevron(c, ax, y + 10, exp, mix(Draw.DIM, Draw.TEXT, exp));

        // info: opis po najechaniu
        int ix = ax - 15;
        boolean info = over(ix, y + 10, 10, 10) && mouseY >= top && mouseY < bottom;
        Draw.round(c, ix, y + 10, 10, 10, 5, info ? Draw.TEXT : Draw.DIM);
        Draw.round(c, ix + 1, y + 11, 8, 8, 4, Draw.BG | 0xFF000000);
        Draw.text(c, "i", ix + 5 - Draw.width("i") / 2, y + 11, info ? Draw.TEXT : Draw.DIM);
        if (info) {
            tooltip = m.description;
            tooltipX = ix + 5;
            tooltipY = y + 24;
        }

        // bind: ikona klawiatury albo nazwa klawisza
        String key = binding == m ? "..." : m.key < 0 ? "" : Hud.keyName(m.key);
        int kw = key.isEmpty() ? 10 : Draw.width(key) + 8;
        int kx = ix - 5 - kw;
        if (key.isEmpty()) {
            Draw.icon(c, "keyboard", kx, y + 10, 10, over(kx, y + 8, kw, 14) ? Draw.TEXT : Draw.DIM);
        } else {
            float pulse = binding == m ? (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 150.0)) : 0;
            Draw.round(c, kx, y + 8, kw, 13, 4, mix(Draw.FIELD, Draw.accent(), pulse));
            Draw.text(c, key, kx + 4, y + 11, Draw.TEXT);
        }
        hit(kx, y + 8, kw, 14, top, bottom, (mx, b) -> binding = m, null);

        Draw.text(c, Draw.trim(m.name, kx - x - 12), x + 9, y + 11, Draw.TEXT);

        // treść przycięta do aktualnej wysokości karty
        int clipTop = Math.max(top, y + HEADER), clipBottom = Math.min(bottom, y + h);
        if (clipBottom > clipTop) {
            c.enableScissor(x, clipTop, x + w, clipBottom);
            settings(c, m, x, y + HEADER, w, clipTop, clipBottom);
            c.disableScissor();
        }
        return h;
    }

    private void toggleExpand(Module m) {
        m.expanded = !m.expanded;
        openList = null;
    }

    private void chevron(DrawContext c, int x, int y, float turn, int color) {
        c.getMatrices().push();
        c.getMatrices().translate(x + 5, y + 5, 0);
        c.getMatrices().multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180 * turn));
        c.getMatrices().translate(-x - 5, -y - 5, 0);
        Draw.icon(c, "down", x + 1, y + 1, 8, color);
        c.getMatrices().pop();
    }

    private static boolean segmented(Setting s) { return s.modes != null && s.modes.length <= 2; }

    private int rowHeight(Setting s) {
        if (segmented(s)) return 34;
        if (s.modes != null) {
            float o = anim(s, "list", openList == s ? 1 : 0, 0, 16);
            return 20 + Math.round((s.modes.length * 14 + 4) * o);
        }
        return s.isCheck() ? 20 : 27;
    }

    private int bodyHeight(Module m) {
        int h = 6;
        if (m.settings.isEmpty()) return h + 16;
        for (Setting s : m.settings) h += rowHeight(s);
        return h + 24;
    }

    private void settings(DrawContext c, Module m, int x, int y, int w, int top, int bottom) {
        c.fill(x + 9, y, x + w - 9, y + 1, Draw.LINE);
        int cy = y + 6, sx = x + 9, sw = w - 18;
        if (m.settings.isEmpty()) {
            Draw.text(c, "No settings", sx, cy + 2, Draw.DIM);
            return;
        }
        for (Setting s : m.settings) {
            if (segmented(s)) {
                Draw.text(c, s.name, sx, cy, Draw.TEXT);
                int n = s.modes.length, sel = Math.round(s.value);
                float cell = (float) sw / n, pos = anim(s, "segment", sel);
                Draw.round(c, sx, cy + 12, sw, 17, 5, Draw.FIELD);
                Draw.round(c, sx + pos * cell + 1, cy + 13, cell - 2, 15, 4, fade(Draw.accent(), 0.45f));
                for (int i = 0; i < n; i++) {
                    int index = i, from = sx + Math.round(i * cell);
                    centered(c, s.modes[i], sx + Math.round((i + 0.5f) * cell), cy + 17,
                            i == sel ? Draw.TEXT : Draw.DIM);
                    hit(from, cy + 12, Math.round(cell), 17, top, bottom, (mx, b) -> s.value = index, null);
                }
            } else if (s.modes != null) {
                Draw.text(c, s.name, sx, cy + 3, Draw.TEXT);
                int bw = Math.max(70, sw / 2), bx = x + w - 9 - bw, sel = Math.round(s.value);
                float o = anim(s, "list", openList == s ? 1 : 0, 0, 16);
                Draw.round(c, bx, cy, bw, 15, 4, Draw.FIELD);
                Draw.text(c, s.modes[sel], bx + 6, cy + 4, Draw.TEXT);
                chevron(c, bx + bw - 13, cy + 3, o, Draw.DIM);
                hit(bx, cy, bw, 15, top, bottom, (mx, b) -> openList = openList == s ? null : s, null);
                int listH = Math.round((s.modes.length * 14 + 2) * o);
                int listTop = Math.max(top, cy + 17), listBottom = Math.min(bottom, cy + 17 + listH);
                if (listBottom > listTop) {
                    c.enableScissor(bx, listTop, bx + bw, listBottom);
                    Draw.round(c, bx, cy + 17, bw, listH, 4, Draw.FIELD);
                    for (int i = 0; i < s.modes.length; i++) {
                        int index = i, iy = cy + 18 + i * 14;
                        if (over(bx, iy, bw, 14)) Draw.round(c, bx + 2, iy, bw - 4, 14, 3, Draw.LINE);
                        Draw.text(c, s.modes[i], bx + 6, iy + 3, i == sel ? Draw.accent() : Draw.TEXT);
                        hit(bx, iy, bw, 14, listTop, listBottom, (mx, b) -> {
                            s.value = index;
                            openList = null;
                        }, null);
                    }
                    c.disableScissor();
                }
            } else if (s.isCheck()) {
                Draw.text(c, s.name, sx, cy + 3, Draw.TEXT);
                float t = anim(s, "check", s.on() ? 1 : 0);
                int bx = x + w - 22;
                Draw.round(c, bx, cy + 1, 13, 13, 4, mix(Draw.FIELD, Draw.accent(), t));
                if (t > 0.05f) Draw.icon(c, "check", bx + 2, cy + 3, 9, fade(Draw.TEXT, t));
                hit(sx, cy, sw, 16, top, bottom, (mx, b) -> s.value = s.on() ? 0 : 1, null);
            } else {
                Draw.text(c, s.name, sx, cy, Draw.TEXT);
                String v = Math.round(s.value) + s.unit;
                Draw.text(c, v, x + w - 9 - Draw.width(v), cy, Draw.accent());
                float t = anim(s, "slider", (s.value - s.min) / (s.max - s.min),
                        (s.value - s.min) / (s.max - s.min), 22);
                float fill = sw * t;
                Draw.round(c, sx, cy + 15, sw, 3, 1, Draw.FIELD);
                Draw.round(c, sx, cy + 15, fill, 3, 1, Draw.accent());
                boolean active = (dragging != null && dragging.slider == s) || over(sx, cy + 11, sw, 11);
                float grow = anim(s, "knob", active ? 1 : 0);
                float size = 8 + 2 * grow;
                Draw.round(c, sx + fill - size / 2, cy + 16.5f - size / 2, size, size, 5, Draw.TEXT);
                hit(sx, cy + 11, sw, 11, top, bottom, (mx, b) -> {
                    float p = (float) Math.max(0, Math.min(1, (mx - sx) / sw));
                    s.value = s.min + p * (s.max - s.min);
                }, s);
            }
            cy += rowHeight(s);
        }
        float hover = anim(m, "reset", over(sx, cy + 2, sw, 17) ? 1 : 0);
        Draw.round(c, sx, cy + 2, sw, 17, 5, mix(Draw.FIELD, fade(Draw.accent(), 0.45f), hover));
        centered(c, "\u21BA Reset settings", x + w / 2, cy + 6, Draw.TEXT);
        hit(sx, cy + 2, sw, 17, top, bottom, (mx, b) -> {
            for (Setting s : m.settings) s.value = s.def;
            openList = null;
        }, null);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.has(mx, my)) {
                if (hit.slider != null) dragging = hit;
                hit.action.accept(mx, button);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging == null) return false;
        dragging.action.accept(mx, button);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (vertical * 20)));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (binding != null) {
            // ESC lub Delete usuwa bind
            binding.key = keyCode == InputUtil.GLFW_KEY_ESCAPE || keyCode == InputUtil.GLFW_KEY_DELETE
                    ? -1 : keyCode;
            binding = null;
            swallowChar = true; // litera bindu nie trafia do szukajki
            return true;
        }
        if (keyCode == InputUtil.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
            search = search.substring(0, search.length() - 1);
            openList = null;
            scroll = 0;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        swallowChar = false;
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (!swallowChar && binding == null && search.length() < 20) {
            search += chr;
            scroll = 0;
        }
        return true;
    }

    @Override
    public void removed() { Config.save(); }

    @Override
    public boolean shouldPause() { return false; }
}
