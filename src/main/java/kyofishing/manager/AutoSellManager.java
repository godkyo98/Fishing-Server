package kyofishing.manager;

import kyofishing.data.KyoFishingState;
import net.minecraft.server.MinecraftServer;

import java.util.Collection;
import java.util.UUID;

public class AutoSellManager {

    public static boolean toggle(MinecraftServer server, UUID uuid) {
        if (server == null) return false;
        return KyoFishingState.getServerState(server).toggleAutoSell(uuid);
    }

    public static boolean isEnabled(MinecraftServer server, UUID uuid) {
        if (server == null) return false;
        return KyoFishingState.getServerState(server).isAutoSellEnabled(uuid);
    }

    public static boolean isItemIgnored(MinecraftServer server, UUID uuid, String itemId) {
        if (server == null) return false;
        return KyoFishingState.getServerState(server).isItemIgnored(uuid, itemId);
    }

    public static boolean toggleIgnoredItem(MinecraftServer server, UUID uuid, String itemId) {
        if (server == null) return false;
        return KyoFishingState.getServerState(server).toggleIgnoredItem(uuid, itemId);
    }

    public static void setAllItemsIgnored(MinecraftServer server, UUID uuid, boolean ignoreAll, Collection<String> allItemIds) {
        if (server == null) return;
        KyoFishingState.getServerState(server).setAllItemsIgnored(uuid, ignoreAll, allItemIds);
    }
}