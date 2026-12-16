package kyofishing.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import kyofishing.config.KyoFishingConfig;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class KyoFishingState extends SavedData {

    // Lưu trữ số lượng item đã câu được của từng người chơi
    public final HashMap<UUID, Integer> fishCaught = new HashMap<>();

    // Lưu trữ danh sách người chơi đã bật Auto-Sell
    public final Set<UUID> autoSellPlayers = new HashSet<>();

    // Lưu trữ tên người chơi phục vụ bảng xếp hạng /kyofish top
    public final HashMap<UUID, String> playerNames = new HashMap<>();

    // Lưu trữ danh sách itemId người chơi tích bỏ trong GUI (giữ lại, không tự bán/hủy)
    public final HashMap<UUID, Set<String>> ignoredAutoSellItems = new HashMap<>();

    private static final Codec<UUID> UUID_CODEC = Codec.STRING.xmap(UUID::fromString, UUID::toString);

    public static final Codec<KyoFishingState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(UUID_CODEC, Codec.INT).fieldOf("fish_caught").forGetter(state -> state.fishCaught),
            UUID_CODEC.listOf().optionalFieldOf("auto_sell_players", List.of()).forGetter(state -> new ArrayList<>(state.autoSellPlayers)),
            Codec.unboundedMap(UUID_CODEC, Codec.STRING).optionalFieldOf("player_names", Map.of()).forGetter(state -> state.playerNames),
            Codec.unboundedMap(UUID_CODEC, Codec.STRING.listOf()).optionalFieldOf("ignored_autosell_items", Map.of()).forGetter(state -> {
                Map<UUID, List<String>> encoded = new HashMap<>();
                for (var entry : state.ignoredAutoSellItems.entrySet()) {
                    if (!entry.getValue().isEmpty()) {
                        encoded.put(entry.getKey(), new ArrayList<>(entry.getValue()));
                    }
                }
                return encoded;
            })
    ).apply(instance, (map, autoSellList, namesMap, ignoredMap) -> {
        KyoFishingState state = new KyoFishingState();
        state.fishCaught.putAll(map);
        state.autoSellPlayers.addAll(autoSellList);
        state.playerNames.putAll(namesMap);
        ignoredMap.forEach((uuid, list) -> state.ignoredAutoSellItems.put(uuid, new HashSet<>(list)));
        return state;
    }));

    private static final SavedDataType<KyoFishingState> TYPE = new SavedDataType<>(
            Identifier.parse("kyofishing:stats"),
            KyoFishingState::new,
            CODEC,
            null
    );

    public static KyoFishingState getServerState(MinecraftServer server) {
        SavedDataStorage dataStorage = server.overworld().getDataStorage();
        return dataStorage.computeIfAbsent(TYPE);
    }

    // --- CÁC HÀM TIỆN ÍCH CÂU CÁ ---
    public int getFishCount(UUID uuid) {
        return fishCaught.getOrDefault(uuid, 0);
    }

    public void addFish(UUID uuid, int amount) {
        fishCaught.put(uuid, getFishCount(uuid) + amount);
        this.setDirty();
    }

    public int getFishingLevel(UUID uuid) {
        int count = getFishCount(uuid);
        if (count < 50) {
            return 1;
        }
        double divisor = Math.max(1.0, KyoFishingConfig.data.levelDifficultyDivisor);
        return 2 + (int) Math.sqrt((count - 50) / divisor);
    }

    // --- CÁC HÀM TIỆN ÍCH AUTO-SELL & LỌC ĐỒ ---
    public boolean isAutoSellEnabled(UUID uuid) {
        return autoSellPlayers.contains(uuid);
    }

    public boolean toggleAutoSell(UUID uuid) {
        boolean enabled;
        if (autoSellPlayers.contains(uuid)) {
            autoSellPlayers.remove(uuid);
            enabled = false;
        } else {
            autoSellPlayers.add(uuid);
            enabled = true;
        }
        this.setDirty();
        return enabled;
    }

    public boolean isItemIgnored(UUID uuid, String itemId) {
        Set<String> set = ignoredAutoSellItems.get(uuid);
        return set != null && set.contains(itemId);
    }

    public boolean toggleIgnoredItem(UUID uuid, String itemId) {
        Set<String> set = ignoredAutoSellItems.computeIfAbsent(uuid, k -> new HashSet<>());
        boolean ignored;
        if (set.contains(itemId)) {
            set.remove(itemId);
            ignored = false;
        } else {
            set.add(itemId);
            ignored = true;
        }
        this.setDirty();
        return ignored;
    }

    public void setAllItemsIgnored(UUID uuid, boolean ignoreAll, Collection<String> allItemIds) {
        if (ignoreAll) {
            ignoredAutoSellItems.put(uuid, new HashSet<>(allItemIds));
        } else {
            ignoredAutoSellItems.remove(uuid);
        }
        this.setDirty();
    }

    // --- CÁC HÀM TIỆN ÍCH TÊN NGƯỜI CHƠI ---
    public void updatePlayerName(UUID uuid, String name) {
        if (name != null && !name.equals(playerNames.get(uuid))) {
            playerNames.put(uuid, name);
            this.setDirty();
        }
    }

    public String getPlayerName(UUID uuid) {
        return playerNames.getOrDefault(uuid, "Cần Thủ Ẩn Danh");
    }
}