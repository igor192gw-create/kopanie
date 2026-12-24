package pl.autokopanie;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class Config {
    public enum Walk { NONE, FORWARD, BACK, LEFT, RIGHT }

    public enum Heading { AUTO, NORTH, SOUTH, EAST, WEST }

    public boolean auto = true;
    public boolean snow = false;
    public int radius = 16;
    public boolean explore = true;
    public Heading direction = Heading.AUTO;
    /** Kolejnosc = priorytet. Mozna dopisac wlasne ID blokow. */
    public List<String> priority = new ArrayList<>(List.of(
            "ancient_debris", "diamond_ore", "emerald_ore", "gold_ore", "iron_ore",
            "lapis_ore", "redstone_ore", "copper_ore", "coal_ore",
            "nether_quartz_ore", "nether_gold_ore"));
    public List<String> disabled = new ArrayList<>();

    public boolean dropTrash = true;
    /** ID przedmiotow do wyrzucania. Domyslnie nic. */
    public List<String> trash = new ArrayList<>();

    public List<String> activeOres() {
        if (snow) return List.of("snow_block", "snow");
        return priority.stream().filter(id -> !disabled.contains(id)).toList();
    }

    public Walk walk = Walk.NONE;
    public boolean sneak = false;
    public boolean sprint = false;
    public boolean jump = false;
    public boolean onlyBlocks = false;
    public boolean stopOnDamage = true;
    public boolean messages = true;
    public int minDurability = 10; // 0 = wylaczone
    public int minHealth = 10;     // punkty zdrowia (20 = pelne), 0 = wylaczone
    public int minFood = 6;        // punkty glodu (20 = pelne), 0 = wylaczone
    public int timeLimitMin = 0;   // minuty, 0 = bez limitu

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("autokopanie.json");
    }

    public static Config load() {
        try {
            if (Files.exists(path())) {
                Config c = GSON.fromJson(Files.readString(path()), Config.class);
                if (c != null) {
                    if (c.walk == null) c.walk = Walk.NONE;
                    if (c.direction == null) c.direction = Heading.AUTO;
                    Config d = new Config();
                    if (c.priority == null) c.priority = d.priority;
                    if (c.disabled == null) c.disabled = d.disabled;
                    if (c.trash == null) c.trash = d.trash;
                    c.radius = Math.max(4, Math.min(32, c.radius));
                    return c;
                }
            }
        } catch (IOException | RuntimeException e) {
            // Uszkodzony plik: uzyj domyslnych i nie nadpisuj go przy starcie.
            System.err.println("[AutoKopanie] Nie mozna wczytac configu: " + e);
            return new Config();
        }
        Config c = new Config();
        c.save();
        return c;
    }

    public void save() {
        try {
            Files.writeString(path(), GSON.toJson(this));
        } catch (IOException e) {
            System.err.println("[AutoKopanie] Nie mozna zapisac configu: " + e);
        }
    }
}
