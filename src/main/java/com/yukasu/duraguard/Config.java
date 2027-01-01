package com.yukasu.duraguard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.yukasu.duraguard.gui.Theme;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** config/duraguard.json içeriği. Alanlar Gson ile doğrudan yazılır. */
public final class Config {
    public static final int HUD_LEFT = 0, HUD_RIGHT = 1, HUD_CROSSHAIR = 2;

    /** Tek bir eşya türüne özel davranış. */
    public static final class Rule {
        public String id;
        /** Kapalıysa eşya korunmaz ("Tüm itemler" kapsamında muaf olur). */
        public boolean on = true;
        /** Kalan dayanıklılık sınırı; 0 ise genel sınır geçerli. */
        public int limit;

        public Rule() {}

        public Rule(String id) {
            this.id = id;
        }
    }

    public boolean enabled = true;
    /** true: dayanıklılığı olan her eşya korunur. false: yalnızca listedekiler. */
    public boolean all = true;
    // Sınır
    public boolean percent = false;
    public int points = 100;
    public int pct = 10;
    // Engellenen işler
    public boolean mine = true;
    public boolean attack = true;
    public boolean use = true;
    public boolean swap = false;
    // Uyarılar
    public boolean armor = true;
    /** Sınıra bu kadar puan kala önceden uyar; 0 = kapalı. */
    public int early = 50;
    public boolean cards = true;
    public boolean vignette = true;
    public boolean hud = true;
    public boolean hotbar = true;
    public int hudPos = HUD_LEFT;
    public boolean sound = true;
    public int soundKind = 0;
    public float volume = 0.6f;
    // Menü
    public int theme = 0;
    public boolean uiSounds = true;
    /** Şimdiye kadar kaç kez araya girildi. */
    public int saves = 0;

    public List<Rule> rules = new ArrayList<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance;

    public static Config get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("duraguard.json");
    }

    private static Config load() {
        Path f = file();
        if (Files.exists(f)) {
            try {
                Config c = GSON.fromJson(Files.readString(f), Config.class);
                if (c != null) {
                    c.sanitize();
                    return c;
                }
            } catch (IOException | RuntimeException e) {
                DuraGuardClient.LOGGER.warn("Ayar dosyası okunamadı, varsayılanlar kullanılıyor (eskisi .bozuk olarak saklandı)", e);
                try {
                    Files.move(f, f.resolveSibling("duraguard.json.bozuk"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                }
            }
        }
        return new Config();
    }

    private void sanitize() {
        if (rules == null) rules = new ArrayList<>();
        rules.removeIf(r -> r == null || r.id == null);
        for (Rule r : rules) r.limit = Math.max(0, r.limit);
        points = Math.clamp(points, Guard.MIN_LIMIT, 1000);
        pct = Math.clamp(pct, 1, 90);
        early = Math.clamp(early, 0, 500);
        hudPos = Math.clamp(hudPos, 0, 2);
        soundKind = Math.clamp(soundKind, 0, Alerts.SOUND_NAMES.length - 1);
        volume = Math.clamp(volume, 0f, 1f);
        theme = Math.floorMod(theme, Theme.ALL.length);
    }

    public void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(this));
        } catch (IOException e) {
            DuraGuardClient.LOGGER.warn("Ayarlar kaydedilemedi", e);
        }
    }

    public Rule find(String id) {
        for (Rule r : rules) if (r.id.equals(id)) return r;
        return null;
    }
}
