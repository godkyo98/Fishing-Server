package kyofishing.manager;

import kyoeconomy.api.KyoEconomyAPI;
import kyofishing.config.KyoFishingConfig;
import kyofishing.lang.KyoLang;
import kyofishing.util.MoneyFormatter;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class KyoFishingTournamentManager {

  public enum TournamentMode {
    MOST_FISH("tournament.mode.most_fish", "tournament.unit.most_fish", "§b", BossEvent.BossBarColor.BLUE),
    MOST_JACKPOTS("tournament.mode.most_jackpots", "tournament.unit.most_jackpots", "§6", BossEvent.BossBarColor.YELLOW);

    public final String modeKey;
    public final String unitKey;
    public final String color;
    public final BossEvent.BossBarColor barColor;

    TournamentMode(String modeKey, String unitKey, String color, BossEvent.BossBarColor barColor) {
      this.modeKey = modeKey;
      this.unitKey = unitKey;
      this.color = color;
      this.barColor = barColor;
    }
  }

  private record RankEntry(UUID uuid, int score) {}

  private static final String CHAT_BORDER = "§6▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬";

  private static final Map<UUID, Integer> SCORES = new ConcurrentHashMap<>();
  private static final Map<UUID, String> PARTICIPANT_NAMES = new ConcurrentHashMap<>();

  // Quản lý BossBar riêng theo từng nhóm ngôn ngữ để mỗi người chơi thấy đúng tiếng của mình
  private static final Map<String, ServerBossEvent> BOSS_BARS = new ConcurrentHashMap<>();

  private static boolean active = false;
  private static TournamentMode currentMode = TournamentMode.MOST_FISH;
  private static TournamentMode lastPlayedMode = null;
  private static double rewardMultiplier = 1.0;
  private static String rewardTierKey = "tournament.tier.standard";

  private static long endTimeMillis = 0L;
  private static long totalDurationMillis = 0L;
  private static long nextAutoStartMillis = 0L;
  private static int tickCounter = 0;

  private static UUID currentLeaderUuid = null;
  private static long lastLeadAnnounceMillis = 0L;

  public static void tick(MinecraftServer server) {
    if (++tickCounter < 20) return;
    tickCounter = 0;

    long now = System.currentTimeMillis();

    // 1. TỰ ĐỘNG MỞ GIẢI THEO KHUNG GIỜ NGẪU NHIÊN
    if (!active) {
      if (!KyoFishingConfig.data.tournamentAutoEnabled) {
        return;
      }
      if (nextAutoStartMillis == 0L) {
        scheduleNextRandomStart(now);
        return;
      }
      if (now >= nextAutoStartMillis) {
        int onlineCount = server.getPlayerList().getPlayers().size();
        if (onlineCount >= KyoFishingConfig.data.tournamentMinPlayers) {
          startTournament(server, 0, null);
        } else {
          int retryMins = ThreadLocalRandom.current().nextInt(3, 9);
          nextAutoStartMillis = now + retryMins * 60_000L;
        }
      }
      return;
    }

    // 2. CẬP NHẬT GIẢI ĐẤU ĐANG DIỄN RA
    long remainingMillis = endTimeMillis - now;
    if (remainingMillis <= 0L) {
      endTournament(server, false);
      return;
    }

    // Gắn từng người chơi vào BossBar khớp với ngôn ngữ Client của họ
    Set<String> activeLocales = new HashSet<>();
    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
      String locale = KyoLang.resolveLocale(player);
      activeLocales.add(locale);

      for (Map.Entry<String, ServerBossEvent> barEntry : BOSS_BARS.entrySet()) {
        if (!barEntry.getKey().equals(locale)) {
          barEntry.getValue().removePlayer(player);
        }
      }

      ServerBossEvent bar = BOSS_BARS.computeIfAbsent(locale, k -> new ServerBossEvent(
              UUID.randomUUID(),
              Component.literal(currentMode.color + "§l🎣 " + KyoLang.trLocale(k, currentMode.modeKey)),
              currentMode.barColor,
              BossEvent.BossBarOverlay.PROGRESS
      ));
      bar.addPlayer(player);
    }

    // Dọn dẹp BossBar của các ngôn ngữ không còn người online
    BOSS_BARS.entrySet().removeIf(entry -> {
      if (!activeLocales.contains(entry.getKey())) {
        entry.getValue().removeAllPlayers();
        entry.getValue().setVisible(false);
        return true;
      }
      return false;
    });

    RankEntry[] ranking = getSortedRanking();
    long totalSeconds = remainingMillis / 1000L;
    String timeFormatted = String.format("%02d:%02d", totalSeconds / 60L, totalSeconds % 60L);

    boolean finalMinute = remainingMillis <= 60_000L;
    BossEvent.BossBarColor barColor = finalMinute ? BossEvent.BossBarColor.RED : currentMode.barColor;
    String timeColor = finalMinute ? "§c§l" : "§a";
    float progress = Math.max(0.0f, Math.min(1.0f, (float) remainingMillis / (float) totalDurationMillis));

    for (Map.Entry<String, ServerBossEvent> barEntry : BOSS_BARS.entrySet()) {
      String locale = barEntry.getKey();
      ServerBossEvent bar = barEntry.getValue();

      String leaderSegment;
      if (ranking.length == 0) {
        leaderSegment = KyoLang.trLocale(locale, "tournament.bossbar.waiting");
      } else {
        RankEntry top1 = ranking[0];
        String name = PARTICIPANT_NAMES.getOrDefault(top1.uuid(), KyoLang.trLocale(locale, "common.anonymous"));
        String scoreText = formatScoreLocale(locale, currentMode, top1.score());
        leaderSegment = KyoLang.trLocale(locale, "tournament.bossbar.leader",
                "{player}", name,
                "{color}", currentMode.color,
                "{score}", scoreText);
      }

      String modeName = KyoLang.trLocale(locale, currentMode.modeKey);
      bar.setColor(barColor);
      bar.setProgress(progress);
      bar.setName(Component.literal(KyoLang.trLocale(locale, "tournament.bossbar.title",
              "{color}", currentMode.color,
              "{mode}", modeName,
              "{leader}", leaderSegment,
              "{timeColor}", timeColor,
              "{time}", timeFormatted)));
    }
  }

  public static boolean startTournament(MinecraftServer server, int requestedMinutes, TournamentMode forcedMode) {
    if (active) return false;

    SCORES.clear();
    PARTICIPANT_NAMES.clear();
    clearAllBossBars();
    currentLeaderUuid = null;
    lastLeadAnnounceMillis = 0L;

    ThreadLocalRandom rng = ThreadLocalRandom.current();

    // 1. Chọn thể thức ngẫu nhiên có chống lặp (80% ưu tiên đổi thể thức khác ván trước)
    if (forcedMode != null) {
      currentMode = forcedMode;
    } else if (lastPlayedMode != null && rng.nextInt(100) < 80) {
      currentMode = (lastPlayedMode == TournamentMode.MOST_FISH)
              ? TournamentMode.MOST_JACKPOTS
              : TournamentMode.MOST_FISH;
    } else {
      TournamentMode[] modes = TournamentMode.values();
      currentMode = modes[rng.nextInt(modes.length)];
    }
    lastPlayedMode = currentMode;

    // 2. Chọn thời lượng
    int validMinutes;
    if (requestedMinutes > 0) {
      validMinutes = requestedMinutes;
    } else {
      int minDur = Math.max(1, KyoFishingConfig.data.tournamentMinDurationMinutes);
      int maxDur = Math.max(minDur, KyoFishingConfig.data.tournamentMaxDurationMinutes);
      validMinutes = (minDur == maxDur) ? minDur : rng.nextInt(minDur, maxDur + 1);
    }

    // 3. Quay ngẫu nhiên Gói Giải Thưởng
    int tierRoll = rng.nextInt(100);
    if (tierRoll < 10) {
      rewardMultiplier = 2.0;
      rewardTierKey = "tournament.tier.gold";
    } else if (tierRoll < 40) {
      rewardMultiplier = 1.5;
      rewardTierKey = "tournament.tier.bountiful";
    } else {
      rewardMultiplier = 1.0;
      rewardTierKey = "tournament.tier.standard";
    }

    totalDurationMillis = validMinutes * 60_000L;
    endTimeMillis = System.currentTimeMillis() + totalDurationMillis;
    active = true;

    long top1Prize = Math.round(KyoFishingConfig.data.tournamentRewardTop1 * rewardMultiplier);

    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
      String locale = KyoLang.resolveLocale(player);
      ServerBossEvent bar = BOSS_BARS.computeIfAbsent(locale, k -> new ServerBossEvent(
              UUID.randomUUID(),
              Component.literal(currentMode.color + "§l🎣 " + KyoLang.trLocale(k, currentMode.modeKey)),
              currentMode.barColor,
              BossEvent.BossBarOverlay.PROGRESS
      ));
      bar.setProgress(1.0f);
      bar.addPlayer(player);

      String modeName = KyoLang.tr(player, currentMode.modeKey);
      String tierLabel = KyoLang.tr(player, rewardTierKey);
      String prizeFormatted = MoneyFormatter.format(player, top1Prize);

      player.sendSystemMessage(Component.literal(CHAT_BORDER));
      player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.start.header",
              "{minutes}", String.valueOf(validMinutes))));
      player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.start.mode",
              "{color}", currentMode.color,
              "{mode}", modeName)));
      player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.start.tier",
              "{tier}", tierLabel,
              "{prize}", prizeFormatted)));
      player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.start.hint")));
      player.sendSystemMessage(Component.literal(CHAT_BORDER));
      player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.RECORDS, 0.5f, 1.0f);
    }
    return true;
  }

  public static void endTournament(MinecraftServer server, boolean forcedStop) {
    if (!active) return;

    active = false;
    scheduleNextRandomStart(System.currentTimeMillis());
    clearAllBossBars();

    RankEntry[] ranking = getSortedRanking();
    long[] rewards = {
            Math.round(KyoFishingConfig.data.tournamentRewardTop1 * rewardMultiplier),
            Math.round(KyoFishingConfig.data.tournamentRewardTop2 * rewardMultiplier),
            Math.round(KyoFishingConfig.data.tournamentRewardTop3 * rewardMultiplier)
    };
    String[] rankBadges = {"§e§l🥇 #1", "§f§l🥈 #2", "§6§l🥉 #3"};

    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
      String modeName = KyoLang.tr(player, currentMode.modeKey);

      player.sendSystemMessage(Component.literal(CHAT_BORDER));
      player.sendSystemMessage(Component.literal(
              forcedStop
                      ? KyoLang.tr(player, "tournament.end.forced")
                      : KyoLang.tr(player, "tournament.end.finished", "{mode}", modeName)
      ));

      if (ranking.length == 0) {
        player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.end.no_participants")));
      } else {
        int limit = Math.min(3, ranking.length);
        for (int i = 0; i < limit; i++) {
          RankEntry entry = ranking[i];
          String name = PARTICIPANT_NAMES.getOrDefault(entry.uuid(), KyoLang.tr(player, "common.anonymous"));
          String scoreStr = formatScore(player, currentMode, entry.score());
          String rewardStr = MoneyFormatter.format(player, rewards[i]);
          player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.end.rank_line",
                  "{badge}", rankBadges[i],
                  "{player}", name,
                  "{color}", currentMode.color,
                  "{score}", scoreStr,
                  "{prize}", rewardStr)));
        }
      }
      player.sendSystemMessage(Component.literal(CHAT_BORDER));
      player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), SoundSource.RECORDS, 0.4f, 1.0f);
    }

    int payoutLimit = Math.min(3, ranking.length);
    for (int i = 0; i < payoutLimit; i++) {
      if (rewards[i] > 0) {
        KyoEconomyAPI.addMoneyInHao(server, ranking[i].uuid(), rewards[i]);
      }
    }

    SCORES.clear();
    PARTICIPANT_NAMES.clear();
    currentLeaderUuid = null;
  }

  // --- GHI NHẬN THÀNH TÍCH ---
  public static void recordCatch(ServerPlayer player) {
    if (!active || currentMode != TournamentMode.MOST_FISH) return;
    addScore(player, 1);
  }

  public static void recordJackpot(ServerPlayer player) {
    if (!active || currentMode != TournamentMode.MOST_JACKPOTS) return;
    addScore(player, 1);
  }

  private static void addScore(ServerPlayer player, int delta) {
    UUID uuid = player.getUUID();
    PARTICIPANT_NAMES.put(uuid, player.getScoreboardName());
    int newScore = SCORES.merge(uuid, delta, Integer::sum);

    RankEntry[] ranking = getSortedRanking();
    if (ranking.length > 0 && ranking[0].uuid().equals(uuid)) {
      if (currentLeaderUuid != null && !currentLeaderUuid.equals(uuid) && ranking.length >= 2) {
        long now = System.currentTimeMillis();
        if (now - lastLeadAnnounceMillis >= 15_000L) {
          lastLeadAnnounceMillis = now;
          MinecraftServer server = player.level().getServer();
          if (server != null) {
            String leaderName = player.getScoreboardName();
            for (ServerPlayer online : server.getPlayerList().getPlayers()) {
              String scoreStr = formatScore(online, currentMode, newScore);
              online.sendSystemMessage(Component.literal(KyoLang.tr(online, "tournament.lead.overtake",
                      "{player}", leaderName,
                      "{color}", currentMode.color,
                      "{score}", scoreStr)));
            }
          }
        }
      }
      currentLeaderUuid = uuid;
    }
  }

  public static void removePlayerFromBar(ServerPlayer player) {
    for (ServerBossEvent bar : BOSS_BARS.values()) {
      bar.removePlayer(player);
    }
  }

  public static void sendStatusToPlayer(ServerPlayer player) {
    if (!active) {
      long minsLeft = Math.max(1L, (nextAutoStartMillis - System.currentTimeMillis()) / 60_000L);
      player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.status.inactive",
              "{minutes}", String.valueOf(minsLeft))));
      return;
    }

    RankEntry[] ranking = getSortedRanking();
    long remainingSec = Math.max(0L, (endTimeMillis - System.currentTimeMillis()) / 1000L);
    String timeStr = String.format("%02d:%02d", remainingSec / 60L, remainingSec % 60L);
    String modeName = KyoLang.tr(player, currentMode.modeKey);

    player.sendSystemMessage(Component.literal(CHAT_BORDER));
    player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.status.header",
            "{mode}", modeName,
            "{time}", timeStr)));

    int limit = Math.min(5, ranking.length);
    if (limit == 0) {
      player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.status.empty")));
    } else {
      for (int i = 0; i < limit; i++) {
        RankEntry entry = ranking[i];
        String name = PARTICIPANT_NAMES.getOrDefault(entry.uuid(), KyoLang.tr(player, "common.anonymous"));
        String scoreStr = formatScore(player, currentMode, entry.score());
        player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.status.entry",
                "{rank}", String.valueOf(i + 1),
                "{player}", name,
                "{color}", currentMode.color,
                "{score}", scoreStr)));
      }
    }

    int myScore = SCORES.getOrDefault(player.getUUID(), 0);
    String myScoreStr = formatScore(player, currentMode, myScore);
    player.sendSystemMessage(Component.literal(KyoLang.tr(player, "tournament.status.self",
            "{color}", currentMode.color,
            "{score}", myScoreStr)));
    player.sendSystemMessage(Component.literal(CHAT_BORDER));
  }

  private static void clearAllBossBars() {
    for (ServerBossEvent bar : BOSS_BARS.values()) {
      bar.removeAllPlayers();
      bar.setVisible(false);
    }
    BOSS_BARS.clear();
  }

  private static void scheduleNextRandomStart(long nowMillis) {
    int minMins = Math.max(5, KyoFishingConfig.data.tournamentMinIntervalMinutes);
    int maxMins = Math.max(minMins, KyoFishingConfig.data.tournamentMaxIntervalMinutes);
    int chosenMins = (minMins == maxMins)
            ? minMins
            : ThreadLocalRandom.current().nextInt(minMins, maxMins + 1);
    nextAutoStartMillis = nowMillis + chosenMins * 60_000L;
  }

  private static RankEntry[] getSortedRanking() {
    RankEntry[] buffer = new RankEntry[SCORES.size()];
    int index = 0;
    for (var entry : SCORES.entrySet()) {
      if (index >= buffer.length) {
        buffer = Arrays.copyOf(buffer, buffer.length + 8);
      }
      buffer[index++] = new RankEntry(entry.getKey(), entry.getValue());
    }
    RankEntry[] ranking = Arrays.copyOf(buffer, index);
    Arrays.sort(ranking, (a, b) -> Integer.compare(b.score(), a.score()));
    return ranking;
  }

  private static String formatScore(ServerPlayer viewer, TournamentMode mode, int value) {
    return formatScoreLocale(KyoLang.resolveLocale(viewer), mode, value);
  }

  private static String formatScoreLocale(String locale, TournamentMode mode, int value) {
    String unit = KyoLang.trLocale(locale, mode.unitKey);
    return String.format("%,d %s", value, unit);
  }
}