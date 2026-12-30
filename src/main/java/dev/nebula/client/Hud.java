package dev.nebula.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Hud {
    public static class Box {
        public final Module module;
        public int x, y, w = 60, h = 18;

        Box(Module module, int x, int y) {
            this.module = module;
            this.x = x;
            this.y = y;
        }
    }

    public static final List<Box> BOXES = List.of(
            new Box(Modules.WATERMARK, 6, 6),
            new Box(Modules.EFFECTS, 6, 32),
            new Box(Modules.COOLDOWNS, 130, 32),
            new Box(Modules.COORDS, 6, 100),
            new Box(Modules.BINDS, 6, 126),
            new Box(Modules.TARGET, 160, 150),
            new Box(Modules.KEYSTROKES, 6, 180),
            new Box(Modules.ARMOR, 160, 200));

    private static final List<Long> LEFT = new ArrayList<>(), RIGHT = new ArrayList<>();
    private static boolean leftDown, rightDown;

    /** Liczone co klatkę, żeby nie gubić szybkich kliknięć. */
    private static void clicks(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        boolean l = mc.options.attackKey.isPressed(), r = mc.options.useKey.isPressed();
        if (l && !leftDown) LEFT.add(now);
        if (r && !rightDown) RIGHT.add(now);
        leftDown = l;
        rightDown = r;
        LEFT.removeIf(t -> now - t > 1000);
        RIGHT.removeIf(t -> now - t > 1000);
    }

    private static double lastX, lastZ, speed;

    static void tick(MinecraftClient mc) {
        if (mc.player == null) return;
        double x = mc.player.getX(), z = mc.player.getZ();
        speed = Math.hypot(x - lastX, z - lastZ) * 20;
        lastX = x;
        lastZ = z;
    }

    static void render(DrawContext c, RenderTickCounter counter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden || mc.getDebugHud().shouldShowDebugHud()
                || mc.currentScreen instanceof HudEditorScreen) return;
        Draw.update();
        clicks(mc);
        Esp.render(c, mc, counter.getTickDelta(false));
        Tracers.render(c, mc, counter.getTickDelta(false));
        draw(c, counter.getTickDelta(false), false);
    }

    /** preview = true w edytorze HUD: rysuje też puste panele. */
    static void draw(DrawContext c, float tickDelta, boolean preview) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        for (Box b : BOXES) {
            if (!b.module.enabled) continue;
            b.x = Math.max(0, Math.min(b.x, c.getScaledWindowWidth() - b.w));
            b.y = Math.max(0, Math.min(b.y, c.getScaledWindowHeight() - b.h));
            if (b.module == Modules.WATERMARK) watermark(c, mc, b);
            else if (b.module == Modules.EFFECTS) effects(c, mc, b);
            else if (b.module == Modules.COOLDOWNS) cooldowns(c, mc, b, tickDelta);
            else if (b.module == Modules.COORDS) coords(c, mc, b);
            else if (b.module == Modules.BINDS) binds(c, b);
            else if (b.module == Modules.TARGET) target(c, mc, b, preview);
            else if (b.module == Modules.KEYSTROKES) keystrokes(c, mc, b);
            else armor(c, mc, b, preview);
        }
        if (Modules.LIST.enabled) moduleList(c);
    }

    private static void watermark(DrawContext c, MinecraftClient mc, Box b) {
        String fps = mc.getCurrentFps() + "fps";
        String clock = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        b.w = 30 + 9 + 12 + Draw.width(fps) + 9 + 12 + Draw.width(clock) + 8;
        b.h = 22;
        Draw.round(c, b.x, b.y, b.w, b.h, 7, Draw.BG);
        Draw.icon(c, "n", b.x + 8, b.y + 5, 12, Draw.TEXT);
        int x = b.x + 26;
        x = segment(c, "fps", fps, x, b.y);
        segment(c, "clock", clock, x, b.y);
    }

    /** Kreska, ikona i napis; zwraca x za segmentem. */
    private static int segment(DrawContext c, String icon, String s, int x, int y) {
        c.fill(x, y + 6, x + 1, y + 16, Draw.FIELD);
        Draw.icon(c, icon, x + 6, y + 7, 8, Draw.DIM);
        Draw.text(c, s, x + 18, y + 7, Draw.TEXT);
        return x + 21 + Draw.width(s) + 3;
    }

    /** Panel z tytułem i wierszami {lewa, prawa}. */
    private static void panel(DrawContext c, Box b, String title, List<String[]> rows) {
        int w = 90;
        for (String[] r : rows) w = Math.max(w, Draw.width(r[0]) + Draw.width(r[1]) + 28);
        b.w = w;
        b.h = 22 + Math.max(1, rows.size()) * 12;
        Draw.round(c, b.x, b.y, b.w, b.h, 5, Draw.BG);
        Draw.text(c, title, b.x + 7, b.y + 6, Draw.TEXT);
        int y = b.y + 20;
        if (rows.isEmpty()) Draw.text(c, "Empty", b.x + 7, y, Draw.DIM);
        for (String[] r : rows) {
            Draw.text(c, r[0], b.x + 7, y, Draw.DIM);
            Draw.text(c, r[1], b.x + b.w - 7 - Draw.width(r[1]), y, Draw.TEXT);
            y += 12;
        }
    }

    private static String time(int ticks) {
        int s = ticks / 20;
        return String.format("%d:%02d", s / 60, s % 60);
    }

    private static void effects(DrawContext c, MinecraftClient mc, Box b) {
        List<String[]> rows = new ArrayList<>();
        for (StatusEffectInstance e : mc.player.getStatusEffects()) {
            String name = e.getEffectType().value().getName().getString();
            if (e.getAmplifier() > 0) name += " " + (e.getAmplifier() + 1);
            rows.add(new String[]{name, e.isInfinite() ? "∞" : time(e.getDuration())});
        }
        panel(c, b, "Effects", rows);
    }

    private static void cooldowns(DrawContext c, MinecraftClient mc, Box b, float tickDelta) {
        Map<String, String> found = new LinkedHashMap<>();
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            float p = mc.player.getItemCooldownManager().getCooldownProgress(stack, tickDelta);
            if (p > 0) found.put(stack.getName().getString(), Math.round(p * 100) + "%");
        }
        List<String[]> rows = new ArrayList<>();
        found.forEach((k, v) -> rows.add(new String[]{k, v}));
        panel(c, b, "Cooldowns", rows);
    }

    private static void coords(DrawContext c, MinecraftClient mc, Box b) {
        String s = String.format(Locale.ROOT, "%dx %dy %dz  |  %.1f b/s",
                mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ(), speed);
        b.w = Draw.width(s) + 14;
        b.h = 20;
        Draw.round(c, b.x, b.y, b.w, b.h, 5, Draw.BG);
        Draw.text(c, s, b.x + 7, b.y + 6, Draw.TEXT);
    }

    static String keyName(int key) {
        return InputUtil.fromKeyCode(key, 0).getLocalizedText().getString();
    }

    private static void binds(DrawContext c, Box b) {
        List<String[]> rows = new ArrayList<>();
        for (Module m : Modules.ALL) {
            if (m.key >= 0) rows.add(new String[]{m.name, keyName(m.key)});
        }
        panel(c, b, "Binds", rows);
    }

    private static void target(DrawContext c, MinecraftClient mc, Box b, boolean preview) {
        LivingEntity t = mc.targetedEntity instanceof LivingEntity l && !l.isInvisible() ? l : null;
        if (t == null && preview) t = mc.player;
        if (t == null) return;
        b.w = 130;
        b.h = 42;
        Draw.round(c, b.x, b.y, b.w, b.h, 6, Draw.BG);
        String name = Draw.trim(t.getName().getString(), 80);
        Draw.text(c, name, b.x + 8, b.y + 7, Draw.TEXT);
        Draw.text(c, String.format(Locale.ROOT, "%.1f hp", t.getHealth()), b.x + 8, b.y + 18, Draw.DIM);
        float ratio = Math.max(0, Math.min(1, t.getHealth() / t.getMaxHealth()));
        Draw.round(c, b.x + 8, b.y + 31, 80, 4, 2, Draw.FIELD);
        if (ratio > 0) Draw.round(c, b.x + 8, b.y + 31, Math.max(4, (int) (80 * ratio)), 4, 2, Draw.TEXT);
        if (t instanceof AbstractClientPlayerEntity p) {
            PlayerSkinDrawer.draw(c, p.getSkinTextures(), b.x + 94, b.y + 7, 28);
        }
    }

    private static void key(DrawContext c, String label, boolean down, int x, int y, int w) {
        Draw.round(c, x, y, w, 20, 4, down ? Draw.accent() : Draw.BG);
        Draw.text(c, label, x + (w - Draw.width(label)) / 2, y + 6, Draw.TEXT);
    }

    private static void keystrokes(DrawContext c, MinecraftClient mc, Box b) {
        b.w = 64;
        b.h = 64;
        key(c, "W", mc.options.forwardKey.isPressed(), b.x + 22, b.y, 20);
        key(c, "A", mc.options.leftKey.isPressed(), b.x, b.y + 22, 20);
        key(c, "S", mc.options.backKey.isPressed(), b.x + 22, b.y + 22, 20);
        key(c, "D", mc.options.rightKey.isPressed(), b.x + 44, b.y + 22, 20);
        key(c, LEFT.size() + " L", leftDown, b.x, b.y + 44, 31);
        key(c, RIGHT.size() + " P", rightDown, b.x + 33, b.y + 44, 31);
    }

    private static void armor(DrawContext c, MinecraftClient mc, Box b, boolean preview) {
        List<ItemStack> items = new ArrayList<>();
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack s = mc.player.getEquippedStack(slot);
            if (!s.isEmpty()) items.add(s);
        }
        if (items.isEmpty() && !preview) return;
        b.w = Math.max(60, items.size() * 20 + 8);
        b.h = 24;
        Draw.round(c, b.x, b.y, b.w, b.h, 6, Draw.BG);
        int x = b.x + 6;
        for (ItemStack s : items) {
            c.drawItem(s, x, b.y + 4);
            c.drawStackOverlay(mc.textRenderer, s, x, b.y + 4);
            x += 20;
        }
    }

    private static void moduleList(DrawContext c) {
        List<Module> on = new ArrayList<>(Modules.ALL.stream().filter(m -> m.enabled).toList());
        on.sort(Comparator.comparingInt((Module m) -> Draw.width(m.name)).reversed());
        int y = 6;
        for (Module m : on) {
            int w = Draw.width(m.name) + 10;
            int x = c.getScaledWindowWidth() - w - 6;
            Draw.round(c, x, y, w, 13, 3, Draw.BG);
            Draw.text(c, m.name, x + 5, y + 3, Draw.TEXT);
            y += 13;
        }
    }
}
