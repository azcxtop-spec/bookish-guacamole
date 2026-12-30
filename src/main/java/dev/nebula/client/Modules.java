package dev.nebula.client;

import dev.nebula.client.mixin.SimpleOptionAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.text.Text;
import net.minecraft.client.util.InputUtil;

import java.util.List;

import static dev.nebula.client.Module.Category.*;

public final class Modules {
    public static final Module WATERMARK = new Module("Watermark", "Logo, FPS i godzina", HUD, true);
    public static final Module LIST = new Module("Module List", "Lista włączonych modułów", HUD, true);
    public static final Module EFFECTS = new Module("Effects", "Efekty mikstur", HUD, true);
    public static final Module COOLDOWNS = new Module("Cooldowns", "Cooldowny przedmiotów", HUD, true);
    public static final Module COORDS = new Module("Coords", "Koordynaty i prędkość", HUD, true);
    public static final Module BINDS = new Module("Binds", "Przypisane klawisze", HUD, true);
    public static final Module TARGET = new Module("Target HUD", "HP gracza/moba pod celownikiem", HUD, true);
    public static final Module SPRINT = new Module("AutoSprint", "Sprint bez trzymania klawisza", MOVEMENT, false);
    public static final Module KEYSTROKES = new Module("Keystrokes", "Klawisze WASD i CPS", HUD, false);
    public static final Module ARMOR = new Module("Armor HUD", "Zbroja i jej wytrzymałość", HUD, false);

    public static final Module SNEAK = new Module("ToggleSneak", "Kucanie bez trzymania klawisza", MOVEMENT, false);

    public static final Setting BF_SPEED = Setting.slider("Prędkość", 5, 40, 15).unit(" b/s");
    public static final Setting BF_VERTICAL = Setting.slider("Góra/dół", 2, 20, 6).unit(" b/s");
    public static final Setting BF_GLIDE = Setting.slider("Opadanie", 0, 10, 0).unit(" b/s");
    public static final Module BOAT_FLY = new Module("BoatFly", "Spacja w górę, shift w dół. Wyłącz, by wysiąść", MOVEMENT, false)
            .with(BF_SPEED, BF_VERTICAL, BF_GLIDE);

    public static final Module RESPAWN = new Module("AutoRespawn", "Odradza od razu po śmierci", PLAYER, false);
    public static final Setting DURA_LIMIT = Setting.slider("Próg", 5, 50, 10).unit("%");
    public static final Module DURABILITY = new Module("Durability Alert", "Ostrzega o niszczącym się przedmiocie", PLAYER, false)
            .with(DURA_LIMIT);

    public static final Module FULLBRIGHT = new Module("Fullbright", "Jasno w ciemnych miejscach", RENDER, false);
    public static final Module NO_HURT_CAM = new Module("NoHurtCam", "Brak trzęsienia kamery po obrażeniach", RENDER, false);
    public static final Module CLEAR_WEATHER = new Module("Clear Weather", "Ukrywa deszcz i śnieg", RENDER, false);
    public static final Setting TIME_MODE = Setting.mode("Pora", "Dzień", "Zachód", "Noc");
    public static final Module TIME = new Module("Time Changer", "Własna pora dnia (tylko u ciebie)", RENDER, false)
            .with(TIME_MODE);

    public static final Setting TB_COOLDOWN = Setting.slider("Cooldown", 50, 100, 95).unit("%");
    public static final Setting TB_PLAYERS = Setting.check("Tylko gracze", true);
    public static final Setting TB_ONLY_WEAPON = Setting.check("Tylko z bronią", false);
    public static final Module TRIGGER = new Module("Trigger Bot", "Atakuje cel pod celownikiem", COMBAT, false)
            .with(TB_COOLDOWN, TB_PLAYERS, TB_ONLY_WEAPON);
    public static final Module TOTEM = new Module("AutoTotem", "Wkłada totem do drugiej ręki", COMBAT, false);
    public static final Setting AURA_RANGE = Setting.slider("Zasięg", 2, 6, 3).decimals(1);
    public static final Setting AURA_FOV = Setting.slider("FOV", 30, 360, 180).unit("°");
    public static final Setting AURA_SORT = Setting.mode("Cel", "Najbliższy", "Najmniej HP", "Celownik");
    public static final Setting AURA_WEAPON = Setting.mode("Auto broń", "Nie", "Miecz", "Topór");
    public static final Setting AURA_ONLY_WEAPON = Setting.check("Tylko z bronią", true);
    public static final Setting AURA_CRIT = Setting.check("Krytyki", true);
    public static final Setting AURA_SHIELD = Setting.check("Przebijaj tarczę", true);
    public static final Setting AURA_PAUSE = Setting.check("Pauza przy jedzeniu", true);
    public static final Setting AURA_LOCK = Setting.check("Trzymaj cel", true);
    public static final Setting AURA_ROTATE = Setting.check("Obracaj kamerę", true);
    public static final Setting AURA_PLAYERS = Setting.check("Gracze", true);
    public static final Setting AURA_MONSTERS = Setting.check("Potwory", false);
    public static final Setting AURA_ANIMALS = Setting.check("Zwierzęta", false);
    public static final Module AURA = new Module("Aura", "Sama atakuje widoczne cele w zasięgu", COMBAT, false)
            .with(AURA_RANGE, AURA_FOV, AURA_SORT, AURA_WEAPON, AURA_ONLY_WEAPON, AURA_CRIT, AURA_SHIELD,
                    AURA_PAUSE, AURA_LOCK, AURA_ROTATE, AURA_PLAYERS, AURA_MONSTERS, AURA_ANIMALS);

    public static final Setting FX_SHADER = Setting.check("Shader tła", true);
    public static final Module GUI_FX = new Module("GUI Effects", "Zorza w tle menu", RENDER, true)
            .with(FX_SHADER);

    public static final Setting ESP_STYLE = Setting.mode("Ramka", "Rogi", "Pełna");
    public static final Setting ESP_FILL = Setting.check("Wypełnienie", false);
    public static final Setting ESP_HEALTH = Setting.check("Pasek życia", true);
    public static final Setting ESP_NAME = Setting.check("Nick i dystans", true);
    public static final Setting ESP_MOBS = Setting.check("Także moby", false);
    public static final Setting ESP_GLOW = Setting.check("Poświata", false);
    public static final Setting ESP_RANGE = Setting.slider("Zasięg", 16, 256, 128).unit(" m");
    public static final Module ESP = new Module("ESP", "Ramki graczy widoczne przez ściany", RENDER, false)
            .with(ESP_STYLE, ESP_FILL, ESP_HEALTH, ESP_NAME, ESP_MOBS, ESP_GLOW, ESP_RANGE);

    public static final Setting TR_HEIGHT = Setting.slider("Wysokość", 0, 100, 0).unit("%");
    public static final Setting TR_COLOR = Setting.mode("Kolor", "Czerwony", "Motyw", "Biały", "Żółty", "Niebieski");
    public static final Setting TR_FRIENDS = Setting.check("Znajomi", true);
    public static final Module TRACERS = new Module("Tracers", "Linie do graczy; środkowy przycisk na graczu = znajomy", RENDER, false)
            .with(TR_HEIGHT, TR_COLOR, TR_FRIENDS);

    public static final List<Module> ALL = List.of(
            AURA, TRIGGER, TOTEM, ESP, TRACERS,
            SPRINT, SNEAK, BOAT_FLY, RESPAWN, DURABILITY, FULLBRIGHT, NO_HURT_CAM, CLEAR_WEATHER, TIME, GUI_FX,
            WATERMARK, LIST, EFFECTS, COOLDOWNS, COORDS, BINDS, TARGET, KEYSTROKES, ARMOR);

    private static boolean sneakHeld;
    private static Double oldGamma;
    private static int alertDelay;
    private static AbstractBoatEntity flyingBoat;

    /** Czy gracz właśnie steruje łódką z włączonym BoatFly. */
    public static boolean flyingInBoat() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return BOAT_FLY.enabled && mc.player != null
                && mc.player.getVehicle() instanceof AbstractBoatEntity b
                && b.getControllingPassenger() == mc.player;
    }

    private static void boatFly(MinecraftClient mc) {
        AbstractBoatEntity boat = BOAT_FLY.enabled && mc.player.getVehicle() instanceof AbstractBoatEntity b
                && b.getControllingPassenger() == mc.player ? b : null;
        // po wyłączeniu lub wyjściu z łódki wraca grawitacja
        if (flyingBoat != null && flyingBoat != boat) flyingBoat.setNoGravity(false);
        flyingBoat = boat;
        if (boat == null) return;
        boat.setNoGravity(true);

        double forward = 0, up = 0;
        if (mc.currentScreen == null) {
            if (mc.options.forwardKey.isPressed()) forward += 1;
            if (mc.options.backKey.isPressed()) forward -= 1;
            if (mc.options.jumpKey.isPressed()) up += 1;
            if (mc.options.sneakKey.isPressed()) up -= 1;
        }
        double yaw = Math.toRadians(boat.getYaw());
        double speed = forward * BF_SPEED.value / 20; // bloki na tick
        double x = -Math.sin(yaw) * speed, z = Math.cos(yaw) * speed;
        double y = up != 0 ? up * BF_VERTICAL.value / 20 : -BF_GLIDE.value / 20;
        boat.setVelocity(x, y, z);
    }

    static void restoreGamma(MinecraftClient mc) {
        if (oldGamma == null) return;
        ((SimpleOptionAccessor) (Object) mc.options.getGamma()).nebula$setValue(oldGamma);
        oldGamma = null;
    }

    static void tick(MinecraftClient mc) {
        if (mc.player == null) return;
        long window = mc.getWindow().getHandle();
        for (Module m : ALL) {
            boolean down = m.key >= 0 && InputUtil.isKeyPressed(window, m.key);
            if (down && !m.keyWasDown && mc.currentScreen == null) {
                m.enabled = !m.enabled;
                Config.save();
            }
            m.keyWasDown = down;
        }
        if (SPRINT.enabled && mc.options.forwardKey.isPressed()
                && !mc.player.isSneaking() && !mc.player.isUsingItem()
                && !mc.player.horizontalCollision
                && mc.player.getHungerManager().getFoodLevel() > 6) {
            mc.player.setSprinting(true);
        }

        boolean flying = flyingInBoat();
        if (SNEAK.enabled && mc.currentScreen == null && !flying) {
            mc.options.sneakKey.setPressed(true);
            sneakHeld = true;
        } else if ((!SNEAK.enabled || flying) && sneakHeld) {
            mc.options.sneakKey.setPressed(false);
            sneakHeld = false;
        }

        boatFly(mc);
        Aura.tick(mc);
        Tracers.tick(mc);

        if (RESPAWN.enabled && mc.currentScreen instanceof DeathScreen) {
            mc.player.requestRespawn();
            mc.setScreen(null);
        }

        if (FULLBRIGHT.enabled) {
            if (oldGamma == null) oldGamma = mc.options.getGamma().getValue();
            ((SimpleOptionAccessor) (Object) mc.options.getGamma()).nebula$setValue(16.0);
        } else {
            restoreGamma(mc);
        }

        if (TRIGGER.enabled && mc.currentScreen == null && !mc.player.isUsingItem()
                && mc.targetedEntity instanceof LivingEntity target && target.isAlive()
                && (!TB_PLAYERS.on() || target instanceof PlayerEntity)
                && (!TB_ONLY_WEAPON.on() || mc.player.getMainHandStack().isIn(ItemTags.SWORDS)
                        || mc.player.getMainHandStack().isIn(ItemTags.AXES))
                && mc.player.getAttackCooldownProgress(0.5f) * 100 >= TB_COOLDOWN.value) {
            mc.interactionManager.attackEntity(mc.player, target);
            mc.player.swingHand(Hand.MAIN_HAND);
        }

        if (TOTEM.enabled && mc.currentScreen == null
                && !mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            for (int i = 0; i < 36; i++) {
                if (!mc.player.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) continue;
                // sloty 0-8 (hotbar) w ekranie ekwipunku to 36-44; 40 = druga ręka
                mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId,
                        i < 9 ? i + 36 : i, 40, SlotActionType.SWAP, mc.player);
                break;
            }
        }

        if (alertDelay > 0) alertDelay--;
        ItemStack held = mc.player.getMainHandStack();
        if (DURABILITY.enabled && alertDelay == 0 && held.isDamageable()) {
            int left = (held.getMaxDamage() - held.getDamage()) * 100 / held.getMaxDamage();
            if (left <= DURA_LIMIT.value) {
                mc.player.sendMessage(Text.literal("Uwaga: " + held.getName().getString() + " ma " + left + "%"), true);
                alertDelay = 40;
            }
        }
    }
}
