package pl.autokopanie;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    public enum Walk { NONE, FORWARD, BACK, LEFT, RIGHT }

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
