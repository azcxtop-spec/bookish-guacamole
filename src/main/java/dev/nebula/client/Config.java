package dev.nebula.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("nebulaclient.json");

    public static void save() {
        JsonObject root = new JsonObject();
        for (Module m : Modules.ALL) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.enabled);
            o.addProperty("key", m.key);
            for (Setting s : m.settings) o.addProperty(s.name, s.value);
            root.add(m.name, o);
        }
        for (Hud.Box b : Hud.BOXES) {
            JsonArray a = new JsonArray();
            a.add(b.x);
            a.add(b.y);
            root.add("pos:" + b.module.name, a);
        }
        root.addProperty("theme", Draw.theme);
        JsonArray friends = new JsonArray();
        Tracers.FRIENDS.forEach(friends::add);
        root.add("friends", friends);
        try {
            Files.writeString(FILE, new Gson().toJson(root));
        } catch (Exception e) {
            NebulaClient.LOG.warn("Nie zapisano configu", e);
        }
    }

    static void load() {
        if (!Files.exists(FILE)) return;
        try {
            JsonObject root = new Gson().fromJson(Files.readString(FILE), JsonObject.class);
            if (root.has("theme")) {
                Draw.setTheme(Math.floorMod(root.get("theme").getAsInt(), Draw.THEMES.length));
            }
            for (Module m : Modules.ALL) {
                JsonObject o = root.getAsJsonObject(m.name);
                if (o == null) continue;
                m.enabled = o.get("enabled").getAsBoolean();
                m.key = o.get("key").getAsInt();
                for (Setting s : m.settings) {
                    if (o.has(s.name)) s.value = o.get(s.name).getAsFloat();
                }
            }
            if (root.has("friends")) {
                root.getAsJsonArray("friends").forEach(f -> Tracers.FRIENDS.add(f.getAsString()));
            }
            for (Hud.Box b : Hud.BOXES) {
                JsonArray a = root.getAsJsonArray("pos:" + b.module.name);
                if (a == null) continue;
                b.x = a.get(0).getAsInt();
                b.y = a.get(1).getAsInt();
            }
        } catch (Exception e) {
            NebulaClient.LOG.warn("Nie wczytano configu", e);
        }
    }
}
