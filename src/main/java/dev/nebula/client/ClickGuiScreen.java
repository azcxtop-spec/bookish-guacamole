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
    private Module.Category category = Module.Category.COMBAT;
    private String search = "";
    private enum Page { MODULES, FRIENDS, THEMES, CONFIGS }
    private List<String> configs = List.of();
    private String configName = "";
    private int rippleX, rippleY;
    private Page page = Page.MODULES;
    private int filter;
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
    private int mouseX, mouseY;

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

    private static final int SIDE = 122, GAP = 8, ROW = 34;
    private static final String[] FILTERS = {"All", "Enabled", "Disabled"};

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        hits.clear();
        Draw.update();
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        long now = System.nanoTime();
        dt = Math.min(0.05f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        float open = anim(this, "open", 1, 0, 12);
        c.fill(0, 0, width, height, fade(0x50000000, open));
        int w = Math.min(520, width - 12), h = Math.min(328, height - 12);
        int x = (width - w) / 2, y = (height - h) / 2 + Math.round((1 - open) * 18);
        int mx0 = x + SIDE + GAP, mw = w - SIDE - GAP;
        if (Modules.GUI_FX.enabled && Modules.FX_SHADER.on()) Shaders.aurora(c, width, height, open);
        // przy zmianie motywu panele na chwilę się rozsuwają
        int kick = Math.round((float) Math.sin(Draw.progress() * Math.PI) * 5);
        Draw.round(c, x - kick, y, SIDE, h, Draw.radius(), Draw.BG);
        Draw.round(c, mx0 + kick, y, mw, h, Draw.radius(), Draw.BG);
        Draw.effect(c, Draw.THEMES[Draw.theme], mx0 + 4, y + 4, mw - 8, h - 8, 36);
        ripple(c, mx0, y, mw, h);
        sidebarPanel(c, x, y, h);

        int left = mx0 + 10, right = mx0 + mw - 10;
        boolean searching = !search.isEmpty();
        String title = searching ? "Search results"
                : page == Page.THEMES ? "Themes" : page == Page.FRIENDS ? "Friends"
                : page == Page.CONFIGS ? "Configs" : nice(category);
        big(c, title, left, y + 10);
        int top = y + 42, bottom = y + h - 8;
        c.fill(left, top - 4, right, top - 3, Draw.LINE);
        maxScroll = 0;

        if (!searching && page == Page.CONFIGS) {
            configList(c, left, top, right, bottom);
            return;
        }
        if (!searching && page == Page.THEMES) {
            themeTiles(c, left, top, right, bottom);
            return;
        }
        if (!searching && page == Page.FRIENDS) {
            friendList(c, left, top, right, bottom);
            return;
        }

        List<Module> list = new ArrayList<>();
        int total = 0, enabled = 0;
        for (Module m : Modules.ALL) {
            boolean match = searching
                    ? m.name.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))
                    : m.category == category;
            if (!match) continue;
            total++;
            if (m.enabled) enabled++;
            if (filter == 0 || (filter == 1) == m.enabled) list.add(m);
        }
        Draw.text(c, enabled + " of " + total + " enabled", left, y + 25, Draw.DIM);

        // filtry w prawym górnym rogu
        int cell = 50, fx = right - cell * FILTERS.length;
        Draw.round(c, fx - 2, y + 11, cell * FILTERS.length + 4, 18, 6, Draw.CARD_OFF);
        float pos = anim(this, "filter", filter);
        Draw.round(c, fx + pos * cell, y + 13, cell, 14, 5, Draw.CARD);
        for (int i = 0; i < FILTERS.length; i++) {
            int index = i, cx = fx + i * cell;
            centered(c, FILTERS[i], cx + cell / 2, y + 16, i == filter ? Draw.TEXT : Draw.DIM);
            hits.add(new Hit(cx, y + 11, cell, 18, (mx, b) -> {
                filter = index;
                scroll = 0;
            }, null));
        }

        float smooth = anim(this, "scroll", scroll);
        int base = top - Math.round(smooth), cy = base;
        c.enableScissor(left, top, right, bottom);
        for (Module m : list) cy += row(c, m, left, cy, right - left, top, bottom) + 4;
        if (list.isEmpty()) Draw.text(c, "Nothing here", left, top + 6, Draw.DIM);
        c.disableScissor();
        maxScroll = Math.max(0, cy - base - (bottom - top));
        scroll = Math.min(scroll, maxScroll);
    }

    /** Fala w kolorze motywu rozchodząca się od klikniętego kafelka. */
    private void ripple(DrawContext c, int x, int y, int w, int h) {
        float p = Draw.progress();
        if (p >= 1) return;
        float r = p * (float) Math.hypot(w, h);
        c.enableScissor(x, y, x + w, y + h);
        Draw.round(c, rippleX - r, rippleY - r, r * 2, r * 2, (int) r + 1, fade(Draw.accent(), 0.35f * (1 - p)));
        c.disableScissor();
    }

    private void sidebarPanel(DrawContext c, int x, int y, int h) {
        int[] dots = {0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840};
        for (int i = 0; i < 3; i++) Draw.round(c, x + 10 + i * 11, y + 10, 7, 7, 4, dots[i]);
        hits.add(new Hit(x + 8, y + 8, 11, 11, (mx, b) -> close(), null)); // czerwona kropka zamyka
        Draw.text(c, "Nebula", x + 48, y + 10, Draw.TEXT);
        // przycisk folderu: configi
        int bx = x + SIDE - 25;
        boolean active = page == Page.CONFIGS;
        Draw.round(c, bx, y + 5, 17, 16, 5, active || over(bx, y + 5, 17, 16) ? Draw.CARD : Draw.CARD_OFF);
        Draw.icon(c, "folder", bx + 4, y + 8, 9, active ? Draw.accent() : Draw.TEXT);
        hits.add(new Hit(bx, y + 5, 17, 16, (mx, b) -> {
            configs = Config.list();
            go(Page.CONFIGS);
        }, null));

        Draw.round(c, x + 8, y + 24, SIDE - 16, 18, 6, Draw.CARD_OFF);
        Draw.icon(c, "search", x + 14, y + 29, 8, Draw.DIM);
        String shown = search.isEmpty() ? "Search..." : Draw.trim(search, SIDE - 46) + "_";
        Draw.text(c, shown, x + 27, y + 29, search.isEmpty() ? Draw.DIM : Draw.TEXT);

        int sy = y + 47;
        for (Module.Category cat : Module.Category.values()) {
            int count = 0;
            for (Module m : Modules.ALL) {
                if (m.category == cat) count++;
            }
            nav(c, x + 8, sy, cat.name().toLowerCase(Locale.ROOT), nice(cat), String.valueOf(count),
                    page == Page.MODULES && category == cat, () -> {
                        category = cat;
                        go(Page.MODULES);
                    });
            sy += 18;
        }
        Draw.text(c, "OTHER", x + 14, sy + 4, Draw.DIM);
        sy += 15;
        nav(c, x + 8, sy, "star", "Friends", String.valueOf(Tracers.FRIENDS.size()), page == Page.FRIENDS,
                () -> go(Page.FRIENDS));
        nav(c, x + 8, sy + 18, "theme", "Themes", "", page == Page.THEMES, () -> go(Page.THEMES));
        nav(c, x + 8, sy + 36, "edit", "Edit HUD", "", false, () -> client.setScreen(new HudEditorScreen()));

        if (client.player != null && y + h - 30 >= sy + 56) {
            Draw.round(c, x + 8, y + h - 30, SIDE - 16, 22, 6, Draw.CARD_OFF);
            PlayerSkinDrawer.draw(c, client.player.getSkinTextures(), x + 12, y + h - 27, 16);
            Draw.text(c, Draw.trim(client.player.getName().getString(), SIDE - 46), x + 33, y + h - 23, Draw.TEXT);
        }
    }

    private void go(Page p) {
        page = p;
        openList = null;
        scroll = 0;
        search = "";
        anims.keySet().removeIf(k -> k.what().equals("scroll"));
    }

    private void nav(DrawContext c, int x, int y, String icon, String label, String count,
                     boolean active, Runnable run) {
        int w = SIDE - 16;
        float a = anim(label, "active", active ? 1 : 0);
        float hover = anim(label, "hover", over(x, y, w, 17) ? 1 : 0);
        float glow = Math.max(a, hover * 0.5f);
        if (glow > 0.02f) Draw.round(c, x, y, w, 17, 5, fade(Draw.CARD, glow));
        Draw.icon(c, icon, x + 6, y + 4, 9, mix(Draw.DIM, Draw.accent(), a));
        Draw.text(c, label, x + 21, y + 5, mix(Draw.DIM, Draw.TEXT, a));
        Draw.text(c, count, x + w - 6 - Draw.width(count), y + 5, Draw.DIM);
        hits.add(new Hit(x, y, w, 17, (mx, b) -> run.run(), null));
    }

    private void big(DrawContext c, String s, int x, int y) {
        c.getMatrices().push();
        c.getMatrices().translate(x, y, 0);
        c.getMatrices().scale(1.4f, 1.4f, 1);
        Draw.text(c, s, 0, 0, Draw.TEXT);
        c.getMatrices().pop();
    }

    /** Każdy kafelek to miniatura menu w kolorach danego motywu. */
    private void themeTiles(DrawContext c, int left, int top, int right, int bottom) {
        int tileW = (right - left - 8) / 2, tileH = Math.max(62, (bottom - top - 16) / 3);
        float smooth = anim(this, "scroll", scroll);
        int base = top + 3 - Math.round(smooth);
        c.enableScissor(left, top, right, bottom);
        for (int t = 0; t < Draw.THEMES.length; t++) {
            Draw.Theme th = Draw.THEMES[t];
            int tx = left + (t % 2) * (tileW + 8), ty = base + (t / 2) * (tileH + 6), index = t;
            boolean selected = t == Draw.theme;
            boolean hovered = over(tx, ty, tileW, tileH) && mouseY >= top && mouseY < bottom;
            float lift = anim(th, "lift", hovered ? 1 : 0);
            float sel = anim(th, "selected", selected ? 1 : 0);
            ty -= Math.round(2 * lift);

            // ramka: akcent dla wybranego, delikatna przy najechaniu
            Draw.round(c, tx - 1, ty - 1, tileW + 2, tileH + 2, 9,
                    mix(mix(Draw.LINE, fade(th.accent(), 0.5f), lift), th.accent(), sel));
            Draw.round(c, tx, ty, tileW, tileH, 8, th.bg() | 0xFF000000);

            // miniatura: pasek boczny i dwa moduły z przełącznikami
            int previewH = tileH - 24, sideW = tileW / 4;
            Draw.round(c, tx + 5, ty + 5, sideW, previewH, 5, th.cardOff() | 0xFF000000);
            for (int i = 0; i < 3; i++) {
                Draw.round(c, tx + 9, ty + 10 + i * 7, sideW - 8, 3, 1, i == 0 ? th.accent() : th.field());
            }
            int rx = tx + sideW + 9, rw = tileW - sideW - 14, rowH = (previewH - 3) / 2;
            for (int i = 0; i < 2; i++) {
                int ry = ty + 5 + i * (rowH + 3);
                Draw.round(c, rx, ry, rw, rowH, 4, th.card() | 0xFF000000);
                Draw.round(c, rx + 5, ry + rowH / 2 - 4, rw / 3, 3, 1, Draw.TEXT);
                Draw.round(c, rx + 5, ry + rowH / 2 + 2, rw / 2, 2, 1, th.dim());
                int sx = rx + rw - 19, sy = ry + rowH / 2 - 4;
                Draw.round(c, sx, sy, 15, 8, 4, i == 0 ? th.accent() : th.field());
                Draw.round(c, sx + (i == 0 ? 8 : 1), sy + 1, 6, 6, 3, i == 0 ? Draw.TEXT : th.dim());
            }

            Draw.round(c, tx + 7, ty + tileH - 13, 7, 7, 4, th.accent());
            Draw.text(c, th.name(), tx + 19, ty + tileH - 14, Draw.TEXT);
            if (selected) {
                Draw.round(c, tx + tileW - 18, ty + tileH - 16, 12, 12, 6, th.accent());
                Draw.icon(c, "check", tx + tileW - 16, ty + tileH - 14, 8, Draw.TEXT);
            }
            hit(tx, ty, tileW, tileH, top, bottom, (mx, b) -> {
                rippleX = (int) (double) mx;
                rippleY = this.mouseY;
                Draw.setTheme(index);
            }, null);
        }
        c.disableScissor();
        maxScroll = Math.max(0, 3 * (tileH + 6) - (bottom - top));
        scroll = Math.min(scroll, maxScroll);
    }

    private void configList(DrawContext c, int left, int top, int right, int bottom) {
        int w = right - left;
        // pole nazwy i przyciski
        Draw.round(c, left, top, w - 110, 20, 6, Draw.CARD_OFF);
        Draw.text(c, configName.isEmpty() ? "Type a name..." : configName + "_", left + 8, top + 6,
                configName.isEmpty() ? Draw.DIM : Draw.TEXT);
        button(c, "Save", right - 106, top, 44, top, bottom, this::saveConfig);
        button(c, "Folder", right - 58, top, 58, top, bottom, () -> {
            try {
                java.nio.file.Files.createDirectories(Config.DIR);
                net.minecraft.util.Util.getOperatingSystem().open(Config.DIR.toFile());
            } catch (java.io.IOException e) {
                NebulaClient.LOG.warn("Nie otwarto folderu", e);
            }
        });

        int listTop = top + 26;
        float smooth = anim(this, "scroll", scroll);
        int base = listTop - Math.round(smooth), cy = base;
        c.enableScissor(left, listTop, right, bottom);
        for (String name : configs) {
            Draw.round(c, left, cy, w, 24, 6, Draw.CARD_OFF);
            Draw.icon(c, "folder", left + 8, cy + 7, 10, Draw.accent());
            Draw.text(c, Draw.trim(name, w - 175), left + 25, cy + 8, Draw.TEXT);
            button(c, "Load", right - 142, cy + 2, 40, listTop, bottom, () -> Config.loadProfile(name));
            button(c, "Save", right - 98, cy + 2, 40, listTop, bottom, () -> Config.saveProfile(name));
            button(c, "Delete", right - 54, cy + 2, 50, listTop, bottom, () -> {
                Config.delete(name);
                configs = Config.list();
            });
            cy += 28;
        }
        if (configs.isEmpty()) Draw.text(c, "No configs yet", left, listTop + 4, Draw.DIM);
        c.disableScissor();
        maxScroll = Math.max(0, cy - base - (bottom - listTop));
        scroll = Math.min(scroll, maxScroll);
    }

    private void button(DrawContext c, String label, int x, int y, int w, int top, int bottom, Runnable run) {
        boolean hover = over(x, y, w, 20) && mouseY >= top && mouseY < bottom;
        Draw.round(c, x, y, w, 20, 5, hover ? fade(Draw.accent(), 0.45f) : Draw.FIELD);
        centered(c, label, x + w / 2, y + 6, Draw.TEXT);
        hit(x, y, w, 20, top, bottom, (mx, b) -> run.run(), null);
    }

    private void saveConfig() {
        String name = configName.trim();
        // bez nazwy: pierwszy wolny "config N"
        for (int i = 1; name.isEmpty(); i++) {
            if (!configs.contains("config " + i)) name = "config " + i;
        }
        Config.saveProfile(name);
        configName = "";
        configs = Config.list();
    }

    private void friendList(DrawContext c, int left, int top, int right, int bottom) {
        float smooth = anim(this, "scroll", scroll);
        int base = top - Math.round(smooth), cy = base;
        c.enableScissor(left, top, right, bottom);
        for (String name : List.copyOf(Tracers.FRIENDS)) {
            Draw.round(c, left, cy, right - left, 22, 6, Draw.CARD_OFF);
            Draw.text(c, name, left + 9, cy + 7, Draw.TEXT);
            Draw.text(c, "Remove", right - 9 - Draw.width("Remove"), cy + 7, Draw.accent());
            hit(right - 55, cy, 55, 22, top, bottom, (mx, b) -> Tracers.FRIENDS.remove(name), null);
            cy += 26;
        }
        if (Tracers.FRIENDS.isEmpty()) {
            Draw.text(c, "Middle click a player with Tracers on", left, top + 6, Draw.DIM);
        }
        c.disableScissor();
        maxScroll = Math.max(0, cy - base - (bottom - top));
        scroll = Math.min(scroll, maxScroll);
    }

    private static String nice(Module.Category cat) {
        return cat == Module.Category.HUD ? "HUD" : cat.name().charAt(0) + cat.name().substring(1).toLowerCase(Locale.ROOT);
    }

    private void centered(DrawContext c, String s, int cx, int y, int color) {
        Draw.text(c, s, cx - Draw.width(s) / 2, y, color);
    }

    private void hit(int x, int y, int w, int h, int top, int bottom, BiConsumer<Double, Integer> a, Setting slider) {
        // przycinamy obszar kliknięcia do widocznej części listy
        int y1 = Math.max(y, top), y2 = Math.min(y + h, bottom);
        if (y2 > y1) hits.add(new Hit(x, y1, w, y2 - y1, a, slider));
    }

    /** Wiersz modułu: nazwa, opis, bind i przełącznik; klik rozwija ustawienia. */
    private int row(DrawContext c, Module m, int x, int y, int w, int top, int bottom) {
        float exp = anim(m, "expand", m.expanded ? 1 : 0, m.expanded ? 1 : 0, 14);
        float on = anim(m, "on", m.enabled ? 1 : 0);
        int h = ROW + Math.round(bodyHeight(m) * exp);
        if (y + h <= top || y >= bottom) return h;

        float hover = anim(m, "hover", over(x, y, w, ROW) && mouseY >= top && mouseY < bottom ? 1 : 0);
        Draw.round(c, x, y, w, h, Draw.radius() * 7 / 10, mix(Draw.CARD_OFF, Draw.CARD, Math.max(exp, hover * 0.6f)));
        hit(x, y, w, ROW, top, bottom, (mx, b) -> {
            if (b == 2) binding = m;
            else toggleExpand(m);
        }, null);

        int tx = x + w - 33;
        Draw.round(c, tx, y + 10, 25, 14, 7, mix(Draw.FIELD, Draw.accent(), on));
        Draw.round(c, tx + 2 + 11 * on, y + 12, 10, 10, 5, mix(Draw.DIM, Draw.TEXT, on));
        hit(tx - 2, y + 8, 29, 18, top, bottom, (mx, b) -> m.enabled = !m.enabled, null);

        String key = binding == m ? "..." : m.key < 0 ? "" : Hud.keyName(m.key);
        int kw = key.isEmpty() ? 10 : Draw.width(key) + 8;
        int kx = tx - 8 - kw;
        if (key.isEmpty()) {
            Draw.icon(c, "keyboard", kx, y + 12, 10, over(kx, y + 10, kw, 14) ? Draw.TEXT : Draw.DIM);
        } else {
            Draw.round(c, kx, y + 11, kw, 13, 4, Draw.FIELD);
            Draw.text(c, key, kx + 4, y + 14, Draw.TEXT);
        }
        hit(kx, y + 10, kw, 14, top, bottom, (mx, b) -> binding = m, null);

        Draw.text(c, m.name, x + 9, y + 7, Draw.TEXT);
        Draw.text(c, Draw.trim(m.description, kx - x - 16), x + 9, y + 20, Draw.DIM);

        int clipTop = Math.max(top, y + ROW), clipBottom = Math.min(bottom, y + h);
        if (clipBottom > clipTop) {
            c.enableScissor(x, clipTop, x + w, clipBottom);
            settings(c, m, x, y + ROW, w, clipTop, clipBottom);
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
                int bw = Math.max(70, Math.min(130, sw / 2)), bx = x + w - 9 - bw, sel = Math.round(s.value);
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
                String v = String.format(Locale.ROOT, "%." + s.decimals + "f", s.value) + s.unit;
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
        if (page == Page.CONFIGS) {
            if (keyCode == InputUtil.GLFW_KEY_BACKSPACE && !configName.isEmpty()) {
                configName = configName.substring(0, configName.length() - 1);
                return true;
            }
            if (keyCode == InputUtil.GLFW_KEY_ENTER) {
                saveConfig();
                return true;
            }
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
        if (page == Page.CONFIGS) {
            // tylko znaki bezpieczne w nazwie pliku
            if (!swallowChar && binding == null && configName.length() < 20
                    && (Character.isLetterOrDigit(chr) || chr == ' ' || chr == '-' || chr == '_')) {
                configName += chr;
            }
            return true;
        }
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
