package kyofishing.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import kyofishing.KyoFishing;
import kyofishing.lang.KyoLang;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class KyoFishingConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final Path CONFIG_ROOT = FabricLoader.getInstance().getConfigDir();
    private static final Path LEGACY_CONFIG_FILE = CONFIG_ROOT.resolve("kyofishing.json");
    private static final Path MOD_CONFIG_DIR = CONFIG_ROOT.resolve("kyofishing");

    private static final Path SETTINGS_FILE = MOD_CONFIG_DIR.resolve("settings.json");
    private static final Path TOURNAMENT_FILE = MOD_CONFIG_DIR.resolve("tournament.json");
    private static final Path ITEMS_FILE = MOD_CONFIG_DIR.resolve("items.json");

    public static ConfigData data = new ConfigData();

    public static class ConfigData {
        // Settings
        public double jackpotMoneyChance = 5.0;
        public long jackpotMoneyMin = 100L;
        public long jackpotMoneyMax = 1000L;
        public int maxJackpotMultiplier = 20;
        public double levelDifficultyDivisor = 5.0;
        public int broadcastMinLevel = 200;
        public int broadcastCooldownSeconds = 300;

        // Tournament
        public boolean tournamentAutoEnabled = true;
        public int tournamentMinIntervalMinutes = 60;
        public int tournamentMaxIntervalMinutes = 150;
        public int tournamentMinDurationMinutes = 10;
        public int tournamentMaxDurationMinutes = 20;
        public int tournamentMinPlayers = 2;
        public long tournamentRewardTop1 = 50000L;
        public long tournamentRewardTop2 = 25000L;
        public long tournamentRewardTop3 = 10000L;

        // Items
        public Map<String, Long> fishPrices = createDefaultFishPrices();
        public List<String> trashItems = createDefaultTrashItems();
    }

    private static class SettingsJson {
        public double jackpotMoneyChance = 5.0;
        public long jackpotMoneyMin = 100L;
        public long jackpotMoneyMax = 1000L;
        public int maxJackpotMultiplier = 20;
        public double levelDifficultyDivisor = 5.0;
        public int broadcastMinLevel = 200;
        public int broadcastCooldownSeconds = 300;
    }

    private static class TournamentJson {
        public boolean tournamentAutoEnabled = true;
        public int tournamentMinIntervalMinutes = 60;
        public int tournamentMaxIntervalMinutes = 150;
        public int tournamentMinDurationMinutes = 10;
        public int tournamentMaxDurationMinutes = 20;
        public int tournamentMinPlayers = 2;
        public long tournamentRewardTop1 = 50000L;
        public long tournamentRewardTop2 = 25000L;
        public long tournamentRewardTop3 = 10000L;
    }

    private static class ItemsJson {
        public Map<String, Long> fishPrices = createDefaultFishPrices();
        public List<String> trashItems = createDefaultTrashItems();
    }

    private static Map<String, Long> createDefaultFishPrices() {
        Map<String, Long> prices = new LinkedHashMap<>();
        prices.put("minecraft:cod", 50L);
        prices.put("minecraft:salmon", 80L);
        prices.put("minecraft:tropical_fish", 250L);
        prices.put("minecraft:pufferfish", 150L);
        return prices;
    }

    private static List<String> createDefaultTrashItems() {
        return new ArrayList<>(List.of(
                "minecraft:lily_pad",
                "minecraft:bowl",
                "minecraft:leather",
                "minecraft:leather_boots",
                "minecraft:rotten_flesh",
                "minecraft:stick",
                "minecraft:string",
                "minecraft:potion",
                "minecraft:bone",
                "minecraft:ink_sac",
                "minecraft:tripwire_hook",
                "minecraft:bamboo"
        ));
    }

    // --- CÁC HÀM CẬP NHẬT NHANH CHO ADMIN GUI & LỆNH ---
    public static synchronized void setFishPrice(String itemId, long priceInHao) {
        data.trashItems.remove(itemId);
        data.fishPrices.put(itemId, priceInHao);
        save();
    }

    public static synchronized void addTrashItem(String itemId) {
        data.fishPrices.remove(itemId);
        if (!data.trashItems.contains(itemId)) {
            data.trashItems.add(itemId);
        }
        save();
    }

    public static synchronized boolean removeItemConfig(String itemId) {
        boolean removedFish = data.fishPrices.remove(itemId) != null;
        boolean removedTrash = data.trashItems.remove(itemId);
        if (removedFish || removedTrash) {
            save();
            return true;
        }
        return false;
    }

    public static void load() {
        try {
            Files.createDirectories(MOD_CONFIG_DIR);
        } catch (Exception e) {
            KyoFishing.LOGGER.error("[KyoFishing] Không thể tạo thư mục config/kyofishing!", e);
        }

        KyoLang.load();
        migrateLegacyConfigIfPresent();

        SettingsJson settings = readOrDefault(SETTINGS_FILE, SettingsJson.class, new SettingsJson());
        TournamentJson tournament = readOrDefault(TOURNAMENT_FILE, TournamentJson.class, new TournamentJson());
        ItemsJson items = readOrDefault(ITEMS_FILE, ItemsJson.class, new ItemsJson());

        ConfigData merged = new ConfigData();
        merged.jackpotMoneyChance = settings.jackpotMoneyChance;
        merged.jackpotMoneyMin = settings.jackpotMoneyMin;
        merged.jackpotMoneyMax = settings.jackpotMoneyMax;
        merged.maxJackpotMultiplier = settings.maxJackpotMultiplier;
        merged.levelDifficultyDivisor = settings.levelDifficultyDivisor;
        merged.broadcastMinLevel = settings.broadcastMinLevel;
        merged.broadcastCooldownSeconds = settings.broadcastCooldownSeconds;

        merged.tournamentAutoEnabled = tournament.tournamentAutoEnabled;
        merged.tournamentMinIntervalMinutes = tournament.tournamentMinIntervalMinutes;
        merged.tournamentMaxIntervalMinutes = tournament.tournamentMaxIntervalMinutes;
        merged.tournamentMinDurationMinutes = tournament.tournamentMinDurationMinutes;
        merged.tournamentMaxDurationMinutes = tournament.tournamentMaxDurationMinutes;
        merged.tournamentMinPlayers = tournament.tournamentMinPlayers;
        merged.tournamentRewardTop1 = tournament.tournamentRewardTop1;
        merged.tournamentRewardTop2 = tournament.tournamentRewardTop2;
        merged.tournamentRewardTop3 = tournament.tournamentRewardTop3;

        merged.fishPrices = (items.fishPrices != null) ? items.fishPrices : createDefaultFishPrices();
        merged.trashItems = (items.trashItems != null) ? items.trashItems : createDefaultTrashItems();

        validateAndNormalize(merged);
        data = merged;
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(MOD_CONFIG_DIR);
        } catch (Exception e) {
            KyoFishing.LOGGER.error("[KyoFishing] Không thể tạo thư mục config/kyofishing!", e);
            return;
        }

        SettingsJson settings = new SettingsJson();
        settings.jackpotMoneyChance = data.jackpotMoneyChance;
        settings.jackpotMoneyMin = data.jackpotMoneyMin;
        settings.jackpotMoneyMax = data.jackpotMoneyMax;
        settings.maxJackpotMultiplier = data.maxJackpotMultiplier;
        settings.levelDifficultyDivisor = data.levelDifficultyDivisor;
        settings.broadcastMinLevel = data.broadcastMinLevel;
        settings.broadcastCooldownSeconds = data.broadcastCooldownSeconds;

        TournamentJson tournament = new TournamentJson();
        tournament.tournamentAutoEnabled = data.tournamentAutoEnabled;
        tournament.tournamentMinIntervalMinutes = data.tournamentMinIntervalMinutes;
        tournament.tournamentMaxIntervalMinutes = data.tournamentMaxIntervalMinutes;
        tournament.tournamentMinDurationMinutes = data.tournamentMinDurationMinutes;
        tournament.tournamentMaxDurationMinutes = data.tournamentMaxDurationMinutes;
        tournament.tournamentMinPlayers = data.tournamentMinPlayers;
        tournament.tournamentRewardTop1 = data.tournamentRewardTop1;
        tournament.tournamentRewardTop2 = data.tournamentRewardTop2;
        tournament.tournamentRewardTop3 = data.tournamentRewardTop3;

        ItemsJson items = new ItemsJson();
        items.fishPrices = data.fishPrices;
        items.trashItems = data.trashItems;

        writeJson(SETTINGS_FILE, settings);
        writeJson(TOURNAMENT_FILE, tournament);
        writeJson(ITEMS_FILE, items);
    }

    private static void migrateLegacyConfigIfPresent() {
        if (!Files.exists(LEGACY_CONFIG_FILE)) return;

        try (BufferedReader reader = Files.newBufferedReader(LEGACY_CONFIG_FILE, StandardCharsets.UTF_8)) {
            ConfigData legacy = GSON.fromJson(reader, ConfigData.class);
            if (legacy != null) {
                validateAndNormalize(legacy);
                data = legacy;
                save();
                Files.deleteIfExists(LEGACY_CONFIG_FILE);
                KyoFishing.LOGGER.info("[KyoFishing] Đã di chuyển cấu hình từ config/kyofishing.json vào thư mục config/kyofishing/!");
            }
        } catch (Exception e) {
            KyoFishing.LOGGER.error("[KyoFishing] Lỗi chuyển đổi file config/kyofishing.json cũ!", e);
        }
    }

    private static void validateAndNormalize(ConfigData cfg) {
        if (cfg.fishPrices == null) cfg.fishPrices = createDefaultFishPrices();
        if (cfg.trashItems == null) cfg.trashItems = createDefaultTrashItems();
        if (cfg.levelDifficultyDivisor <= 0) cfg.levelDifficultyDivisor = 5.0;
        if (cfg.maxJackpotMultiplier < 1) cfg.maxJackpotMultiplier = 20;
        if (cfg.tournamentMinIntervalMinutes < 5) cfg.tournamentMinIntervalMinutes = 60;
        if (cfg.tournamentMaxIntervalMinutes < cfg.tournamentMinIntervalMinutes) {
            cfg.tournamentMaxIntervalMinutes = cfg.tournamentMinIntervalMinutes + 30;
        }
        if (cfg.tournamentMinDurationMinutes < 1) cfg.tournamentMinDurationMinutes = 10;
        if (cfg.tournamentMaxDurationMinutes < cfg.tournamentMinDurationMinutes) {
            cfg.tournamentMaxDurationMinutes = cfg.tournamentMinDurationMinutes;
        }
        if (cfg.tournamentMinPlayers < 1) cfg.tournamentMinPlayers = 2;
    }

    private static <T> T readOrDefault(Path file, Class<T> clazz, T fallback) {
        if (!Files.exists(file)) {
            return fallback;
        }
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            T loaded = GSON.fromJson(reader, clazz);
            return loaded != null ? loaded : fallback;
        } catch (Exception e) {
            KyoFishing.LOGGER.error("[KyoFishing] Lỗi đọc file " + file.getFileName() + ", dùng giá trị mặc định!", e);
            return fallback;
        }
    }

    private static void writeJson(Path file, Object payload) {
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(payload, writer);
        } catch (Exception e) {
            KyoFishing.LOGGER.error("[KyoFishing] Không thể lưu file " + file.getFileName() + "!", e);
        }
    }
}