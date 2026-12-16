package kyofishing.manager;

import kyoeconomy.api.KyoEconomyAPI;
import kyofishing.config.KyoFishingConfig;
import kyofishing.data.KyoFishingState;
import kyofishing.lang.KyoLang;
import kyofishing.util.MoneyFormatter;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class JackpotManager {
  private static final Random RANDOM = new Random();
  private static final Map<UUID, Long> LAST_BROADCAST_TIME = new ConcurrentHashMap<>();

  public static void roll(ServerPlayer player, ServerLevel level) {
    Holder<Enchantment> luckOfSeaHolder = level.registryAccess()
            .lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.LUCK_OF_THE_SEA);

    // 1. LẤY CẤP ĐỘ PHÙ PHÉP "MAY MẮN CỦA BIỂN CẢ"
    ItemStack mainHand = player.getMainHandItem();
    int luckLevel = EnchantmentHelper.getItemEnchantmentLevel(luckOfSeaHolder, mainHand);

    if (luckLevel == 0) {
      ItemStack offHand = player.getOffhandItem();
      luckLevel = EnchantmentHelper.getItemEnchantmentLevel(luckOfSeaHolder, offHand);
    }

    // 2. TÍNH TOÁN TỶ LỆ NỔ HŨ (Cơ bản + Bonus từ bùa)
    double baseChance = KyoFishingConfig.data.jackpotMoneyChance;
    double bonusChance = luckLevel * 2.0;
    double finalChance = baseChance + bonusChance;

    double roll = RANDOM.nextDouble() * 100.0;

    // 3. KIỂM TRA TRÚNG TÚI TIỀN
    if (roll <= finalChance) {
      KyoFishingTournamentManager.recordJackpot(player);

      KyoFishingState state = KyoFishingState.getServerState(level.getServer());
      int fishingLevel = state.getFishingLevel(player.getUUID());

      long rawMultiplier = Math.max(1L, fishingLevel / 10L);
      long milestoneMultiplier = Math.min(KyoFishingConfig.data.maxJackpotMultiplier, rawMultiplier);

      long min = KyoFishingConfig.data.jackpotMoneyMin * milestoneMultiplier;
      long max = Math.max(min, KyoFishingConfig.data.jackpotMoneyMax * milestoneMultiplier);

      long bonusMoney = min + (long) (RANDOM.nextDouble() * (max - min + 1));

      if (luckLevel > 0) {
        bonusMoney += (luckLevel * 50L * milestoneMultiplier);
      }

      // Nạp tiền vào tài khoản KyoEconomy
      KyoEconomyAPI.addMoneyInHao(level.getServer(), player.getUUID(), bonusMoney);

      // Hiệu ứng âm thanh & hạt cá nhân
      level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.0f);
      level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1, player.getZ(), 25, 0.5, 0.5, 0.5, 0.1);

      String personalTitle = getFishingTitleTag(player, fishingLevel);
      String personalMoney = MoneyFormatter.format(player, bonusMoney);

      // [HIỂN THỊ CÁ NHÂN]: Chat + Actionbar theo ngôn ngữ của người trúng
      String personalKey = (luckLevel > 0) ? "jackpot.personal.luck" : "jackpot.personal.normal";
      player.sendSystemMessage(Component.literal(KyoLang.tr(
              player, personalKey,
              "{title}", personalTitle,
              "{money}", personalMoney
      )));
      player.sendOverlayMessage(Component.literal(KyoLang.tr(
              player, "jackpot.personal.actionbar",
              "{money}", personalMoney
      )));

      // [PHÁT SÓNG TOÀN SERVER]: Mỗi người nhận thông báo theo ngôn ngữ riêng
      if (fishingLevel >= KyoFishingConfig.data.broadcastMinLevel && canBroadcast(player.getUUID())) {
        broadcastToAllServer(level, player, fishingLevel, bonusMoney);
      }
    }
  }

  private static boolean canBroadcast(UUID uuid) {
    long now = System.currentTimeMillis();
    long cooldownMs = Math.max(0L, KyoFishingConfig.data.broadcastCooldownSeconds * 1000L);
    long lastTime = LAST_BROADCAST_TIME.getOrDefault(uuid, 0L);

    if (now - lastTime >= cooldownMs) {
      LAST_BROADCAST_TIME.put(uuid, now);
      return true;
    }
    return false;
  }

  private static void broadcastToAllServer(ServerLevel level, ServerPlayer winner, int fishingLevel, long bonusMoney) {
    String tierKey;
    SoundEvent serverSound;
    float volume = 0.3f;
    float pitch = 1.0f;

    if (fishingLevel >= 3000) {
      tierKey = "3000";
      serverSound = SoundEvents.WITHER_DEATH;
      volume = 0.2f;
    } else if (fishingLevel >= 2000) {
      tierKey = "2000";
      serverSound = SoundEvents.ENDER_DRAGON_GROWL;
      volume = 0.25f;
    } else if (fishingLevel >= 1000) {
      tierKey = "1000";
      serverSound = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value();
    } else if (fishingLevel >= 500) {
      tierKey = "500";
      serverSound = SoundEvents.PLAYER_LEVELUP;
      pitch = 0.8f;
    } else if (fishingLevel >= 200) {
      tierKey = "200";
      serverSound = SoundEvents.PLAYER_LEVELUP;
      pitch = 1.2f;
    } else if (fishingLevel >= 100) {
      tierKey = "100";
      serverSound = SoundEvents.ANVIL_LAND;
      pitch = 1.1f;
    } else {
      tierKey = "0";
      serverSound = SoundEvents.ANVIL_LAND;
      pitch = 1.5f;
    }

    String winnerName = winner.getScoreboardName();

    for (ServerPlayer onlinePlayer : level.getServer().getPlayerList().getPlayers()) {
      String titleTag = getFishingTitleTag(onlinePlayer, fishingLevel);
      String displayMoney = MoneyFormatter.format(onlinePlayer, bonusMoney);

      String border = KyoLang.tr(onlinePlayer, "jackpot.broadcast." + tierKey + ".border");
      String announceMessage = KyoLang.tr(
              onlinePlayer,
              "jackpot.broadcast." + tierKey + ".msg",
              "{title}", titleTag,
              "{player}", winnerName,
              "{money}", displayMoney
      );

      onlinePlayer.sendSystemMessage(Component.literal(border));
      onlinePlayer.sendSystemMessage(Component.literal(announceMessage));
      onlinePlayer.sendSystemMessage(Component.literal(border));

      onlinePlayer.level().playSound(null, onlinePlayer.blockPosition(), serverSound, SoundSource.RECORDS, volume, pitch);
    }
  }

  private static String getFishingTitleTag(ServerPlayer viewer, int level) {
    if (level >= 3000) return KyoLang.tr(viewer, "jackpot.title.3000");
    if (level >= 2000) return KyoLang.tr(viewer, "jackpot.title.2000");
    if (level >= 1000) return KyoLang.tr(viewer, "jackpot.title.1000");
    if (level >= 500) return KyoLang.tr(viewer, "jackpot.title.500");
    if (level >= 200) return KyoLang.tr(viewer, "jackpot.title.200");
    if (level >= 100) return KyoLang.tr(viewer, "jackpot.title.100");
    if (level >= 50) return KyoLang.tr(viewer, "jackpot.title.50");
    return KyoLang.tr(viewer, "jackpot.title.0");
  }
}