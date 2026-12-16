package kyofishing;

import eu.pb4.placeholders.api.PlaceholderResult;
import eu.pb4.placeholders.api.Placeholders;
import kyofishing.command.KyoFishingCommand;
import kyofishing.config.KyoFishingConfig;
import kyofishing.data.KyoFishingState;
import kyofishing.lang.KyoLang;
import kyofishing.manager.AutoSellManager;
import kyofishing.manager.KyoFishingTournamentManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class KyoFishing implements ModInitializer {
	public static final String MOD_ID = "kyofishing";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("[KyoFishing] Đang khởi động hệ thống Cày Cuốc...");

		// 1. Nạp Config & Gói Ngôn Ngữ (config/kyofishing/)
		KyoFishingConfig.load();

		// 2. Khởi tạo Lệnh
		KyoFishingCommand.register();

		// 3. Placeholder cho Cấp độ: %kyofishing:level% (CÓ TỰ ĐỘNG ĐỔI MÀU)
		Placeholders.registerServer(Identifier.fromNamespaceAndPath(MOD_ID, "level"), (context, arg) -> {
			if (!context.hasPlayer()) return PlaceholderResult.invalid("No player");
			ServerPlayer player = (ServerPlayer) context.player();
			KyoFishingState state = KyoFishingState.getServerState(player.level().getServer());

			int level = state.getFishingLevel(player.getUUID());
			String colorCode = "§f";

			if (level >= 3000) {
				colorCode = "§4§l";
			} else if (level >= 2000) {
				colorCode = "§c";
			} else if (level >= 1000) {
				colorCode = "§6";
			} else if (level >= 500) {
				colorCode = "§e";
			} else if (level >= 200) {
				colorCode = "§b";
			} else if (level >= 100) {
				colorCode = "§a";
			} else if (level >= 50) {
				colorCode = "§2";
			}

			return PlaceholderResult.value(colorCode + level);
		});

		// 4. Placeholder cho Số cá câu được: %kyofishing:caught% (CÓ TỰ ĐỘNG ĐỔI MÀU)
		Placeholders.registerServer(Identifier.fromNamespaceAndPath(MOD_ID, "caught"), (context, arg) -> {
			if (!context.hasPlayer()) return PlaceholderResult.invalid("No player");
			ServerPlayer player = (ServerPlayer) context.player();
			KyoFishingState state = KyoFishingState.getServerState(player.level().getServer());

			int caught = state.getFishCount(player.getUUID());
			String colorCode = "§f";

			if (caught >= 1000000) {
				colorCode = "§5";
			} else if (caught >= 500000) {
				colorCode = "§d";
			} else if (caught >= 100000) {
				colorCode = "§3";
			} else if (caught >= 10000) {
				colorCode = "§9";
			}

			return PlaceholderResult.value(colorCode + caught);
		});

		// 5. Cập nhật tên người chơi & nhắc trạng thái Auto-Sell theo ngôn ngữ từng người
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			KyoFishingState.getServerState(server).updatePlayerName(player.getUUID(), player.getScoreboardName());

			if (AutoSellManager.isEnabled(server, player.getUUID())) {
				player.sendSystemMessage(Component.literal(KyoLang.tr(player, "fishing.autosell.join_reminder")));
			}
		});

		// 6. Vòng lặp Giải Đấu Câu Cá Tự Động (BossBar đa ngôn ngữ)
		ServerTickEvents.END_SERVER_TICK.register(KyoFishingTournamentManager::tick);

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			KyoFishingTournamentManager.removePlayerFromBar(handler.getPlayer());
		});
	}
}