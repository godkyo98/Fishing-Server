package kyofishing.lang;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import kyofishing.KyoFishing;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

public class KyoLang {
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  private static final Type MAP_TYPE = new TypeToken<LinkedHashMap<String, String>>() {}.getType();
  private static final Path LANG_DIR = FabricLoader.getInstance().getConfigDir().resolve("kyofishing/lang");

  // Danh sách các chuỗi mặc định cũ của mod để tự động nâng cấp mà không ghi đè chỉnh sửa tay của Admin
  private static final Set<String> OUTDATED_DEFAULTS = Set.of(
          "Admin: Fish Prices & Trash",
          "Admin: Giá Cá & Danh Sách Rác",
          "§8Fishing Config §7({mode}§7) §8[{page}/{total}]",
          "§8Cấu Hình Câu Cá §7({mode}§7) §8[{page}/{total}]",
          "Enable Delete Mode below to remove",
          "Bật Chế Độ Xóa ở hàng dưới để gỡ",
          "Delete Mode: ENABLED",
          "Chế Độ Xóa: ĐANG BẬT",
          "Delete Mode: DISABLED",
          "Chế Độ Xóa: ĐANG TẮT",
          "Click to unlock item removal in this GUI",
          "Click để mở khóa tính năng gỡ vật phẩm",
          "Quick Command Guide",
          "Hướng Dẫn Lệnh Nhanh",
          "Quick Controls & Commands",
          "Thao Tác Nhanh & Lệnh",
          "Thao Tác Nhanh Trong GUI",
          "/kyofish addfish <xu> - Set fish price",
          "/kyofish addfish <xu> - Đặt giá cá đang cầm",
          "Inv L-Click: Add Fish (50 Hao / 0.05 Xu)",
          "Click túi đồ (Trái): Thêm Cá (50 Hào / 0.05 Xu)",
          "/kyofish addtrash - Add item to trash list",
          "/kyofish addtrash - Thêm đồ đang cầm vào rác",
          "Inv R-Click: Add to Auto-Trash",
          "Click túi đồ (Phải): Thêm Rác Tự Hủy",
          "/kyofish removeitem - Remove held item",
          "/kyofish removeitem - Gỡ đồ đang cầm",
          "/kyofish addfish <xu> | /kyofish addtrash"
  );

  private static volatile Map<String, Map<String, String>> dictionaries = Map.of();

  public static void load() {
    try {
      Files.createDirectories(LANG_DIR);
    } catch (Exception e) {
      KyoFishing.LOGGER.error("[KyoFishing] Không thể tạo thư mục ngôn ngữ: " + LANG_DIR, e);
      return;
    }

    // 1. Tạo sẵn, tự động nâng cấp chuỗi mặc định cũ và dọn key thừa cho 2 gói gốc
    mergeDefaultFile(LANG_DIR.resolve("en_us.json"), createDefaultEn());
    mergeDefaultFile(LANG_DIR.resolve("vi_vn.json"), createDefaultVi());

    // 2. Tự động quét toàn bộ file *.json trong config/kyofishing/lang/
    Map<String, Map<String, String>> loadedAll = new LinkedHashMap<>();
    try (Stream<Path> files = Files.list(LANG_DIR)) {
      files.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
              .forEach(path -> {
                String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
                String localeKey = fileName.substring(0, fileName.length() - 5);
                Map<String, String> entries = readJsonMap(path);
                if (!entries.isEmpty()) {
                  loadedAll.put(localeKey, Collections.unmodifiableMap(entries));
                }
              });
    } catch (Exception e) {
      KyoFishing.LOGGER.error("[KyoFishing] Lỗi quét thư mục ngôn ngữ: " + LANG_DIR, e);
    }

    dictionaries = Collections.unmodifiableMap(loadedAll);
    KyoFishing.LOGGER.info("[KyoFishing] Đã nạp {} gói ngôn ngữ: {}", dictionaries.size(), dictionaries.keySet());
  }

  public static String tr(ServerPlayer player, String key, String... replacements) {
    return trLocale(resolveLocale(player), key, replacements);
  }

  public static String tr(CommandSourceStack source, String key, String... replacements) {
    ServerPlayer player = (source != null && source.getEntity() instanceof ServerPlayer p) ? p : null;
    return tr(player, key, replacements);
  }

  public static String trLocale(String resolvedLocale, String key, String... replacements) {
    Map<String, String> primary = dictionaries.getOrDefault(resolvedLocale, dictionaries.getOrDefault("en_us", Map.of()));
    Map<String, String> fallback = dictionaries.getOrDefault("en_us", Map.of());

    String text = primary.getOrDefault(key, fallback.getOrDefault(key, key));
    for (int i = 0; i + 1 < replacements.length; i += 2) {
      text = text.replace(replacements[i], replacements[i + 1]);
    }
    return text;
  }

  /**
   * Dịch chuỗi có nhúng Component vật phẩm gốc ({item}) để Client tự dịch tên item
   */
  public static Component trWithItem(ServerPlayer player, String key, Component itemComponent, String... replacements) {
    String template = tr(player, key, replacements);
    int tokenIndex = template.indexOf("{item}");
    if (tokenIndex < 0) {
      return Component.literal(template);
    }

    String before = template.substring(0, tokenIndex);
    String after = template.substring(tokenIndex + 6);

    MutableComponent result = Component.empty();
    if (!before.isEmpty()) {
      result.append(Component.literal(before));
    }
    result.append(itemComponent);
    if (!after.isEmpty()) {
      result.append(Component.literal(after));
    }
    return result;
  }

  public static String resolveLocale(ServerPlayer player) {
    if (player == null) {
      return dictionaries.containsKey("en_us") ? "en_us" : "default";
    }
    String raw = player.clientInformation().language();
    String lang = (raw != null && !raw.isBlank()) ? raw.toLowerCase(Locale.ROOT) : "en_us";

    if (dictionaries.containsKey(lang)) {
      return lang;
    }

    int underscore = lang.indexOf('_');
    if (underscore > 0) {
      String prefix = lang.substring(0, underscore + 1);
      for (String available : dictionaries.keySet()) {
        if (available.startsWith(prefix)) {
          return available;
        }
      }
    }

    return "en_us";
  }

  private static void mergeDefaultFile(Path file, Map<String, String> defaults) {
    Map<String, String> merged = new LinkedHashMap<>(defaults);
    boolean needsSave = !Files.exists(file);

    if (Files.exists(file)) {
      Map<String, String> existing = readJsonMap(file);
      if (!existing.isEmpty()) {
        for (String defaultKey : defaults.keySet()) {
          if (!existing.containsKey(defaultKey)) {
            needsSave = true;
          }
        }

        for (Map.Entry<String, String> entry : existing.entrySet()) {
          String key = entry.getKey();
          String oldValue = entry.getValue();

          if (!defaults.containsKey(key)) {
            needsSave = true;
            continue;
          }

          String newDefault = defaults.get(key);
          if (oldValue == null || OUTDATED_DEFAULTS.contains(oldValue)) {
            if (!Objects.equals(oldValue, newDefault)) {
              needsSave = true;
            }
          } else {
            merged.put(key, oldValue);
          }
        }
      } else {
        needsSave = true;
      }
    }

    if (needsSave) {
      try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
        GSON.toJson(merged, writer);
      } catch (Exception e) {
        KyoFishing.LOGGER.error("[KyoFishing] Không thể lưu file ngôn ngữ: " + file.getFileName(), e);
      }
    }
  }

  private static Map<String, String> readJsonMap(Path file) {
    try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      Map<String, String> loaded = GSON.fromJson(reader, MAP_TYPE);
      return loaded != null ? loaded : new LinkedHashMap<>();
    } catch (Exception e) {
      KyoFishing.LOGGER.error("[KyoFishing] Lỗi đọc file ngôn ngữ: " + file.getFileName(), e);
      return new LinkedHashMap<>();
    }
  }

  private static Map<String, String> createDefaultEn() {
    Map<String, String> map = new LinkedHashMap<>();

    // Tiền tệ
    map.put("currency.xu_hao", "{xu} Xu {hao} Hao");
    map.put("currency.xu", "{xu} Xu");
    map.put("currency.hao", "{hao} Hao");
    map.put("common.anonymous", "Anonymous");

    // Auto-Sell & Actionbar
    map.put("fishing.autosell.sold", "§a+ {money} §7(Sold {item}§7)");
    map.put("fishing.autosell.trash", "§cTrashed item: §8{item}");
    map.put("fishing.autosell.join_reminder", "§a[KyoFishing] Auto-Sell & Trash Filter is §lENABLED §a(restored from previous session). Type §e/autosell §ato disable.");

    // Lệnh & Bảng xếp hạng tổng
    map.put("cmd.player_only", "§cThis command can only be used by players!");
    map.put("cmd.autosell.enabled", "§a[KyoFishing] Auto-Sell & Trash Filter §lENABLED§a! §7(Type §e/autosell gui §7to filter items)");
    map.put("cmd.autosell.disabled", "§c[KyoFishing] Auto-Sell & Trash Filter §lDISABLED§c!");
    map.put("cmd.reload.success", "§a[KyoFishing] Reloaded all configs and language files successfully!");
    map.put("cmd.event.already_running", "§cA fishing tournament is already in progress!");
    map.put("cmd.top.header", "§6§l=== TOP 10 ANGLERS - TEA SERVER ===");
    map.put("cmd.top.empty", "§7No fishing records found yet.");
    map.put("cmd.top.entry", "§e#{rank} §f{player} §7- §aLv.{level} §7(§b{count} fish§7)");

    // Danh hiệu & Jackpot
    map.put("jackpot.title.3000", "§4§l[Overlord] ");
    map.put("jackpot.title.2000", "§c[Grandmaster] ");
    map.put("jackpot.title.1000", "§6[Expert] ");
    map.put("jackpot.title.500", "§e[Elite] ");
    map.put("jackpot.title.200", "§b[Hunter] ");
    map.put("jackpot.title.100", "§a[Apprentice] ");
    map.put("jackpot.title.50", "§2[Beginner] ");
    map.put("jackpot.title.0", "§7[Novice] ");

    map.put("jackpot.personal.luck", "§6§l[JACKPOT] {title}§aThanks to Luck of the Sea, you won §e{money}§a!");
    map.put("jackpot.personal.normal", "§6§l[JACKPOT] {title}§aBoom! You fished up a Money Bag worth §e{money}§a!");
    map.put("jackpot.personal.actionbar", "§6§l★ JACKPOT HIT: §e§l+{money} §6§l★");

    map.put("jackpot.broadcast.3000.border", "§4§l☠ ▬▬▬▬========= SUPREME HONOR =========▬▬▬▬ ☠");
    map.put("jackpot.broadcast.3000.msg", "§4§l[MYTHIC] Fishing God {title}§f§l{player} §4§lshattered the Jackpot for a mega prize of §e§l{money}§4§l!!!");
    map.put("jackpot.broadcast.2000.border", "§c§l⚡ ▬▬▬▬========= MASTER EMERGES =========▬▬▬▬ ⚡");
    map.put("jackpot.broadcast.2000.msg", "§c§l[SHOCKING] Grandmaster {title}§f§l{player} §chit the Jackpot for a massive reward of §e§l{money}§c§l!");
    map.put("jackpot.broadcast.1000.border", "§6§l★ 🌟 ★ 🌟 ★ 🌟 ★ UNBELIEVABLE ★ 🌟 ★ 🌟 ★ 🌟 ★");
    map.put("jackpot.broadcast.1000.msg", "§6§l[LEGENDARY] Expert angler {title}§f§l{player} §6hooked a golden Jackpot chest worth §e§l{money}§6!");
    map.put("jackpot.broadcast.500.border", "§e⚡ ⚡ ⚡ ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬ ⚡ ⚡ ⚡");
    map.put("jackpot.broadcast.500.msg", "§e§l[ELITE] Skilled angler {title}§f§l{player} §ehit a lucky Jackpot and earned §6§l{money}§e!");
    map.put("jackpot.broadcast.200.border", "§b✨ ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬ ✨");
    map.put("jackpot.broadcast.200.msg", "§b§l[HUNTER] Deep-sea hunter {title}§f{player} §breeled in a Jackpot bag worth §e{money}§b!");
    map.put("jackpot.broadcast.100.border", "§a========================================");
    map.put("jackpot.broadcast.100.msg", "§a[APPRENTICE] Apprentice {title}§f{player} §ahit a lucky Jackpot worth §e{money}§a!");
    map.put("jackpot.broadcast.0.border", "§2----------------------------------------");
    map.put("jackpot.broadcast.0.msg", "§2[STARTER] Member {title}§f{player} §2triggered a Jackpot bonus of §e{money}§2!");

    // Giải Đấu Câu Cá
    map.put("tournament.mode.most_fish", "Fish Hunter");
    map.put("tournament.unit.most_fish", "fish");
    map.put("tournament.mode.most_jackpots", "Jackpot King");
    map.put("tournament.unit.most_jackpots", "hits");

    map.put("tournament.tier.gold", "§c§lGolden (x2.0)");
    map.put("tournament.tier.bountiful", "§e§lBountiful (x1.5)");
    map.put("tournament.tier.standard", "§aStandard");

    map.put("tournament.bossbar.waiting", "§7Waiting for first catch...");
    map.put("tournament.bossbar.leader", "§e👑 §f{player} §7({color}{score}§7)");
    map.put("tournament.bossbar.title", "{color}§l🎣 {mode} §8| {leader} §8| §f⏳ {timeColor}{time}");

    map.put("tournament.start.header", " §6§l🏆 FISHING TOURNAMENT STARTED! §7({minutes} min)");
    map.put("tournament.start.mode", " §7• Mode: {color}§l{mode}");
    map.put("tournament.start.tier", " §7• Tier: {tier} §8| §7Top 1: §a§l{prize}");
    map.put("tournament.start.hint", " §8Type §f/kyofish event §8for live standings.");

    map.put("tournament.end.forced", " §c§l🏆 TOURNAMENT ENDED EARLY!");
    map.put("tournament.end.finished", " §6§l🏆 RESULTS [{mode}]");
    map.put("tournament.end.no_participants", " §7No anglers scored during this tournament.");
    map.put("tournament.end.rank_line", " {badge} §f{player} §7- {color}{score} §a(+{prize})");

    map.put("tournament.lead.overtake", "§6[Tournament] §e👑 §f{player} §7took 1st place with {color}{score}§7!");

    map.put("tournament.status.inactive", "§e[Tournament] §7No active tournament. Next random event in about §f~{minutes} min§7.");
    map.put("tournament.status.header", " §6§lSTANDINGS [{mode}] §8| §b{time}");
    map.put("tournament.status.empty", " §7No anglers have scored yet.");
    map.put("tournament.status.entry", " §e#{rank} §f{player} §7- {color}{score}");
    map.put("tournament.status.self", " §7Your score: {color}{score}");

    // GUI Lọc Đồ Auto-Sell (Người chơi)
    map.put("gui.title", "Auto-Sell & Trash Filter");
    map.put("gui.item.category_trash", "Category: Fishing Trash");
    map.put("gui.item.sell_price", "Sell Price: {price}");
    map.put("gui.item.status_trash", "✔ Status: AUTO-TRASH");
    map.put("gui.item.status_sell", "✔ Status: AUTO-SELL");
    map.put("gui.item.click_keep", "Click to KEEP this item (drops on ground)");
    map.put("gui.item.status_keep", "✖ Status: KEEP (Do not sell/trash)");
    map.put("gui.item.click_enable", "Click to ENABLE Auto-Sell for this item");
    map.put("gui.item.master_off_warn", "⚠ Master Auto-Sell switch is currently OFF");
    map.put("gui.btn.prev_page", "« Previous Page ({page}/{total})");
    map.put("gui.btn.next_page", "Next Page ({page}/{total}) »");
    map.put("gui.btn.master_on", "Auto-Sell Mode: ENABLED");
    map.put("gui.btn.master_off", "Auto-Sell Mode: DISABLED");
    map.put("gui.btn.master_lore", "Click to quickly toggle the entire system");
    map.put("gui.btn.select_all", "Select All");
    map.put("gui.btn.select_all_lore", "Auto-sell & trash all listed items");
    map.put("gui.btn.deselect_all", "Deselect All");
    map.put("gui.btn.deselect_all_lore", "Keep all fish & trash (drops on ground)");

    // GUI Quản Trị Toàn Diện (Admin - 3 Tabs)
    map.put("admin.gui.title.items", "§8KyoFishing §7| §bItems §7({mode}§7) §8[{page}/{total}]");
    map.put("admin.gui.title.settings", "§8KyoFishing §7| §eGeneral Settings §8[settings.json]");
    map.put("admin.gui.title.tournament", "§8KyoFishing §7| §6Tournament §8[tournament.json]");

    map.put("admin.gui.tab.btn", "Tab: {tab}");
    map.put("admin.gui.tab.items", "Items & Prices (items.json)");
    map.put("admin.gui.tab.settings", "Jackpot & Levels (settings.json)");
    map.put("admin.gui.tab.tournament", "Tournament (tournament.json)");
    map.put("admin.gui.tab.lore", "Click to switch configuration section");

    map.put("admin.gui.mode.edit", "§aEdit Price");
    map.put("admin.gui.mode.delete", "§cQuick Delete");
    map.put("admin.gui.item.id", "ID: {id}");
    map.put("admin.gui.item.type_fish", "Type: Auto-Sell Fish");
    map.put("admin.gui.item.type_trash", "Type: Auto-Trash Item");
    map.put("admin.gui.item.price", "Buyback Price: {price}");
    map.put("admin.gui.item.price_hint_fine", "L-Click: +10 Hao (0.01 Xu) | R-Click: -10 Hao");
    map.put("admin.gui.item.price_hint_fast", "Shift + Click: ±100 Hao (±0.1 Xu)");
    map.put("admin.gui.item.trash_hint", "Automatically destroyed when caught");
    map.put("admin.gui.item.click_delete", "Click to REMOVE from items.json");
    map.put("admin.gui.item.click_locked", "Switch to Delete Mode below to remove");
    map.put("admin.gui.btn.filter", "Filter: {filter}");
    map.put("admin.gui.filter.all", "All Items");
    map.put("admin.gui.filter.fish", "Fish Only");
    map.put("admin.gui.filter.trash", "Trash Only");
    map.put("admin.gui.btn.filter_lore", "Click to cycle category view");
    map.put("admin.gui.btn.prev_page", "« Previous Page ({page}/{total})");
    map.put("admin.gui.btn.next_page", "Next Page ({page}/{total}) »");
    map.put("admin.gui.btn.delete_on", "Mode: QUICK DELETE");
    map.put("admin.gui.btn.delete_off", "Mode: EDIT PRICE");
    map.put("admin.gui.btn.delete_lore_on", "Click any item above to remove it immediately");
    map.put("admin.gui.btn.delete_lore_off", "Click items to adjust price, or click here to unlock Delete");
    map.put("admin.gui.btn.reload", "Reload Config & Lang");
    map.put("admin.gui.btn.reload_lore", "Click to reload settings, items, and language files");
    map.put("admin.gui.btn.guide", "Quick GUI Controls");
    map.put("admin.gui.btn.guide_line1", "Drag & L-Click into GUI: Add Fish (0.05 Xu)");
    map.put("admin.gui.btn.guide_line2", "Drag & R-Click into GUI: Add Auto-Trash");
    map.put("admin.gui.btn.guide_line3", "Click fish icon: ±0.01 Xu (Shift: ±0.1 Xu)");
    map.put("admin.gui.btn.guide_config_line1", "L-Click: Increase value | R-Click: Decrease value");
    map.put("admin.gui.btn.guide_config_line2", "Shift + Click: Large step adjustment");
    map.put("admin.gui.btn.guide_config_line3", "All changes save instantly to JSON");
    map.put("admin.gui.msg.added_fish", "§a[KyoFishing] §fAdded {item} §fto fish list (§e{price}§f).");
    map.put("admin.gui.msg.added_trash", "§e[KyoFishing] §fAdded {item} §fto auto-trash list.");
    map.put("admin.gui.msg.removed_item", "§c[KyoFishing] §fRemoved {item} §ffrom items.json.");

    // Tab Settings (settings.json)
    map.put("admin.cfg.value", "Current: §e{val}");
    map.put("admin.cfg.state_on", "Status: §a§lENABLED");
    map.put("admin.cfg.state_off", "Status: §c§lDISABLED");
    map.put("admin.cfg.toggle_hint", "Click to toggle ON / OFF");

    map.put("admin.cfg.jackpot_chance.name", "Jackpot Base Chance");
    map.put("admin.cfg.jackpot_chance.desc", "Base % chance per catch (+2%/lvl Luck of the Sea)");
    map.put("admin.cfg.jackpot_chance.hint", "L/R-Click: ±0.5% | Shift: ±5.0%");

    map.put("admin.cfg.jackpot_min.name", "Jackpot Min Reward");
    map.put("admin.cfg.jackpot_min.desc", "Minimum base money bag before level multiplier");
    map.put("admin.cfg.jackpot_min.hint", "L/R-Click: ±50 Hao | Shift: ±500 Hao");

    map.put("admin.cfg.jackpot_max.name", "Jackpot Max Reward");
    map.put("admin.cfg.jackpot_max.desc", "Maximum base money bag before level multiplier");
    map.put("admin.cfg.jackpot_max.hint", "L/R-Click: ±100 Hao | Shift: ±1,000 Hao");

    map.put("admin.cfg.max_mult.name", "Max Level Multiplier Cap");
    map.put("admin.cfg.max_mult.desc", "Caps Jackpot multiplier at high fishing levels");
    map.put("admin.cfg.max_mult.hint", "L/R-Click: ±1x | Shift: ±5x");

    map.put("admin.cfg.level_div.name", "Level Difficulty Divisor");
    map.put("admin.cfg.level_div.desc", "Higher value requires more fish to level up");
    map.put("admin.cfg.level_div.hint", "L/R-Click: ±0.5 | Shift: ±2.5");

    map.put("admin.cfg.broadcast_lvl.name", "Global Broadcast Min Level");
    map.put("admin.cfg.broadcast_lvl.desc", "Minimum fishing level to announce Jackpots globally");
    map.put("admin.cfg.broadcast_lvl.hint", "L/R-Click: ±50 Lv | Shift: ±200 Lv");

    map.put("admin.cfg.broadcast_cd.name", "Global Broadcast Cooldown");
    map.put("admin.cfg.broadcast_cd.desc", "Cooldown in seconds per player between global shouts");
    map.put("admin.cfg.broadcast_cd.hint", "L/R-Click: ±30s | Shift: ±60s");

    // Tab Tournament (tournament.json)
    map.put("admin.cfg.tourney_auto.name", "Auto-Start Tournaments");
    map.put("admin.cfg.tourney_auto.desc", "Automatically schedule random fishing tournaments");

    map.put("admin.cfg.tourney_min_int.name", "Min Interval Between Events");
    map.put("admin.cfg.tourney_min_int.desc", "Minimum cooldown minutes before next random event");
    map.put("admin.cfg.tourney_min_int.hint", "L/R-Click: ±5 min | Shift: ±15 min");

    map.put("admin.cfg.tourney_max_int.name", "Max Interval Between Events");
    map.put("admin.cfg.tourney_max_int.desc", "Maximum cooldown minutes before next random event");
    map.put("admin.cfg.tourney_max_int.hint", "L/R-Click: ±10 min | Shift: ±30 min");

    map.put("admin.cfg.tourney_min_dur.name", "Min Event Duration");
    map.put("admin.cfg.tourney_min_dur.desc", "Shortest random tournament length in minutes");
    map.put("admin.cfg.tourney_min_dur.hint", "L/R-Click: ±1 min | Shift: ±5 min");

    map.put("admin.cfg.tourney_max_dur.name", "Max Event Duration");
    map.put("admin.cfg.tourney_max_dur.desc", "Longest random tournament length in minutes");
    map.put("admin.cfg.tourney_max_dur.hint", "L/R-Click: ±1 min | Shift: ±5 min");

    map.put("admin.cfg.tourney_players.name", "Minimum Online Players");
    map.put("admin.cfg.tourney_players.desc", "Required online players for auto-tournament to start");
    map.put("admin.cfg.tourney_players.hint", "L/R-Click: ±1 | Shift: ±5");

    map.put("admin.cfg.tourney_top1.name", "Top 1 Base Prize");
    map.put("admin.cfg.tourney_top1.desc", "1st place reward (scaled by Bountiful/Golden tier)");
    map.put("admin.cfg.tourney_top1.hint", "L/R-Click: ±1 Xu | Shift: ±10 Xu");

    map.put("admin.cfg.tourney_top2.name", "Top 2 Base Prize");
    map.put("admin.cfg.tourney_top2.desc", "2nd place reward (scaled by Bountiful/Golden tier)");
    map.put("admin.cfg.tourney_top2.hint", "L/R-Click: ±1 Xu | Shift: ±5 Xu");

    map.put("admin.cfg.tourney_top3.name", "Top 3 Base Prize");
    map.put("admin.cfg.tourney_top3.desc", "3rd place reward (scaled by Bountiful/Golden tier)");
    map.put("admin.cfg.tourney_top3.hint", "L/R-Click: ±500 Hao | Shift: ±5 Xu");

    return map;
  }

  private static Map<String, String> createDefaultVi() {
    Map<String, String> map = new LinkedHashMap<>();

    // Tiền tệ
    map.put("currency.xu_hao", "{xu} Xu {hao} Hào");
    map.put("currency.xu", "{xu} Xu");
    map.put("currency.hao", "{hao} Hào");
    map.put("common.anonymous", "Ẩn danh");

    // Auto-Sell & Actionbar
    map.put("fishing.autosell.sold", "§a+ {money} §7(Bán {item}§7)");
    map.put("fishing.autosell.trash", "§cĐã tiêu hủy rác: §8{item}");
    map.put("fishing.autosell.join_reminder", "§a[KyoFishing] Chế độ Tự Động Bán Cá & Lọc Rác đang §lBẬT §a(khôi phục từ phiên trước). Gõ §e/autosell §ađể tắt.");

    // Lệnh & Bảng xếp hạng tổng
    map.put("cmd.player_only", "§cLệnh này chỉ dành cho người chơi!");
    map.put("cmd.autosell.enabled", "§a[KyoFishing] Đã §lBẬT §achế độ Tự Động Bán Cá & Lọc Rác! §7(Gõ §e/autosell gui §7để chọn món giữ lại)");
    map.put("cmd.autosell.disabled", "§c[KyoFishing] Đã §lTẮT §cchế độ Tự Động Bán Cá & Lọc Rác!");
    map.put("cmd.reload.success", "§a[KyoFishing] Đã tải lại toàn bộ cấu hình và gói ngôn ngữ thành công!");
    map.put("cmd.event.already_running", "§cHiện đã có một giải đấu đang diễn ra!");
    map.put("cmd.top.header", "§6§l=== TOP 10 CẦN THỦ TEA SERVER ===");
    map.put("cmd.top.empty", "§7Chưa có dữ liệu câu cá nào.");
    map.put("cmd.top.entry", "§e#{rank} §f{player} §7- §aLv.{level} §7(§b{count} cá§7)");

    // Danh hiệu & Jackpot
    map.put("jackpot.title.3000", "§4§l[Chúa Tể] ");
    map.put("jackpot.title.2000", "§c[Bậc Thầy] ");
    map.put("jackpot.title.1000", "§6[Chuyên Gia] ");
    map.put("jackpot.title.500", "§e[Tinh Anh] ");
    map.put("jackpot.title.200", "§b[Thợ Săn] ");
    map.put("jackpot.title.100", "§a[Tập Sự] ");
    map.put("jackpot.title.50", "§2[Khởi Đầu] ");
    map.put("jackpot.title.0", "§7[Tân Thủ] ");

    map.put("jackpot.personal.luck", "§6§l[JACKPOT] {title}§aNhờ bùa May Mắn, bạn trúng §e{money}§a!");
    map.put("jackpot.personal.normal", "§6§l[JACKPOT] {title}§aBùm! Bạn câu trúng Túi Tiền trị giá §e{money}§a!");
    map.put("jackpot.personal.actionbar", "§6§l★ JACKPOT NỔ HŨ: §e§l+{money} §6§l★");

    map.put("jackpot.broadcast.3000.border", "§4§l☠ ▬▬▬▬======== TỐI CAO VINH DANH ========▬▬▬▬ ☠");
    map.put("jackpot.broadcast.3000.msg", "§4§l[THẦN THOẠI] Thần câu {title}§f§l{player} §4§lđã giật sập hũ Jackpot câu trúng siêu giải thưởng §e§l{money}§4§l!!!");
    map.put("jackpot.broadcast.2000.border", "§c§l⚡ ▬▬▬▬======= BẬC THẦY XUẤT THẾ =======▬▬▬▬ ⚡");
    map.put("jackpot.broadcast.2000.msg", "§c§l[CHẤN ĐỘNG] Đại cao thủ {title}§f§l{player} §cnổ hũ Jackpot nhận ngay giải thưởng khổng lồ §e§l{money}§c§l!");
    map.put("jackpot.broadcast.1000.border", "§6§l★ 🌟 ★ 🌟 ★ 🌟 ★ KHÔNG TƯỞNG ★ 🌟 ★ 🌟 ★ 🌟 ★");
    map.put("jackpot.broadcast.1000.msg", "§6§l[ĐẲNG CẤP] Chuyên gia sát cá {title}§f§l{player} §6vừa câu trúng rương vàng Jackpot trị giá §e§l{money}§6!");
    map.put("jackpot.broadcast.500.border", "§e⚡ ⚡ ⚡ ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬ ⚡ ⚡ ⚡");
    map.put("jackpot.broadcast.500.msg", "§e§l[TINH ANH] Cần thủ tài ba {title}§f§l{player} §emay mắn nổ hũ thu về §6§l{money}§e!");
    map.put("jackpot.broadcast.200.border", "§b✨ ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬ ✨");
    map.put("jackpot.broadcast.200.msg", "§b§l[THỢ SĂN] Thợ săn biển sâu {title}§f{player} §bgiật được túi tiền Jackpot §e{money}§b!");
    map.put("jackpot.broadcast.100.border", "§a========================================");
    map.put("jackpot.broadcast.100.msg", "§a[TẬP SỰ] Cần thủ tập sự {title}§f{player} §anhận lộc Jackpot câu được §e{money}§a!");
    map.put("jackpot.broadcast.0.border", "§2----------------------------------------");
    map.put("jackpot.broadcast.0.msg", "§2[KHỞI ĐẦU] Thành viên {title}§f{player} §2vừa kích hoạt lộc Jackpot được §e{money}§2!");

    // Giải Đấu Câu Cá
    map.put("tournament.mode.most_fish", "Sát Thủ Săn Cá");
    map.put("tournament.unit.most_fish", "con");
    map.put("tournament.mode.most_jackpots", "Vua Nhân Phẩm");
    map.put("tournament.unit.most_jackpots", "lần");

    map.put("tournament.tier.gold", "§c§lHoàng Kim (x2.0)");
    map.put("tournament.tier.bountiful", "§e§lBội Thu (x1.5)");
    map.put("tournament.tier.standard", "§aTiêu Chuẩn");

    map.put("tournament.bossbar.waiting", "§7Chờ người mở hàng...");
    map.put("tournament.bossbar.leader", "§e👑 §f{player} §7({color}{score}§7)");
    map.put("tournament.bossbar.title", "{color}§l🎣 {mode} §8| {leader} §8| §f⏳ {timeColor}{time}");

    map.put("tournament.start.header", " §6§l🏆 GIẢI CÂU CÁ BẮT ĐẦU! §7({minutes} phút)");
    map.put("tournament.start.mode", " §7• Thể thức: {color}§l{mode}");
    map.put("tournament.start.tier", " §7• Quy mô: {tier} §8| §7Top 1: §a§l{prize}");
    map.put("tournament.start.hint", " §8Gõ §f/kyofish event §8để xem BXH trực tiếp.");

    map.put("tournament.end.forced", " §c§l🏆 GIẢI CÂU CÁ ĐÃ KẾT THÚC SỚM!");
    map.put("tournament.end.finished", " §6§l🏆 KẾT QUẢ GIẢI [{mode}]");
    map.put("tournament.end.no_participants", " §7Chưa có cần thủ nào ghi điểm ở giải này.");
    map.put("tournament.end.rank_line", " {badge} §f{player} §7- {color}{score} §a(+{prize})");

    map.put("tournament.lead.overtake", "§6[Giải Đấu] §e👑 §f{player} §7vừa soán ngôi Top 1 với {color}{score}§7!");

    map.put("tournament.status.inactive", "§e[Giải Đấu] §7Chưa có giải nào diễn ra. Đợt ngẫu nhiên tiếp theo dự kiến trong khoảng §f~{minutes} phút §7tới.");
    map.put("tournament.status.header", " §6§lBẢNG XẾP HẠNG [{mode}] §8| §b{time}");
    map.put("tournament.status.empty", " §7Chưa có cần thủ nào ghi điểm.");
    map.put("tournament.status.entry", " §e#{rank} §f{player} §7- {color}{score}");
    map.put("tournament.status.self", " §7Điểm của bạn: {color}{score}");

    // GUI Lọc Đồ Auto-Sell (Người chơi)
    map.put("gui.title", "Lọc Đồ Auto-Sell & Rác");
    map.put("gui.item.category_trash", "Phân loại: Rác câu cá");
    map.put("gui.item.sell_price", "Giá bán: {price}");
    map.put("gui.item.status_trash", "✔ Trạng thái: TỰ ĐỘNG HỦY");
    map.put("gui.item.status_sell", "✔ Trạng thái: TỰ ĐỘNG BÁN");
    map.put("gui.item.click_keep", "Click để GIỮ LẠI món này (rớt ra đất)");
    map.put("gui.item.status_keep", "✖ Trạng thái: GIỮ LẠI (Không bán/hủy)");
    map.put("gui.item.click_enable", "Click để BẬT lại Auto-Sell cho món này");
    map.put("gui.item.master_off_warn", "⚠ Công tắc tổng Auto-Sell đang TẮT");
    map.put("gui.btn.prev_page", "« Trang trước ({page}/{total})");
    map.put("gui.btn.next_page", "Trang sau ({page}/{total}) »");
    map.put("gui.btn.master_on", "Chế độ Auto-Sell: ĐANG BẬT");
    map.put("gui.btn.master_off", "Chế độ Auto-Sell: ĐANG TẮT");
    map.put("gui.btn.master_lore", "Click để Bật/Tắt nhanh toàn bộ hệ thống");
    map.put("gui.btn.select_all", "Chọn Tất Cả");
    map.put("gui.btn.select_all_lore", "Tự động bán & hủy toàn bộ danh sách");
    map.put("gui.btn.deselect_all", "Bỏ Chọn Tất Cả");
    map.put("gui.btn.deselect_all_lore", "Giữ lại toàn bộ cá & rác (rớt ra đất)");

    // GUI Quản Trị Toàn Diện (Admin - 3 Tabs)
    map.put("admin.gui.title.items", "§8KyoFishing §7| §bVật Phẩm §7({mode}§7) §8[{page}/{total}]");
    map.put("admin.gui.title.settings", "§8KyoFishing §7| §eCài Đặt Chung §8[settings.json]");
    map.put("admin.gui.title.tournament", "§8KyoFishing §7| §6Giải Đấu §8[tournament.json]");

    map.put("admin.gui.tab.btn", "Tab: {tab}");
    map.put("admin.gui.tab.items", "Cá & Rác (items.json)");
    map.put("admin.gui.tab.settings", "Jackpot & Cấp Độ (settings.json)");
    map.put("admin.gui.tab.tournament", "Giải Đấu (tournament.json)");
    map.put("admin.gui.tab.lore", "Click để chuyển nhóm cấu hình");

    map.put("admin.gui.mode.edit", "§aSửa Giá Bán");
    map.put("admin.gui.mode.delete", "§cXóa Nhanh");
    map.put("admin.gui.item.id", "Mã ID: {id}");
    map.put("admin.gui.item.type_fish", "Phân loại: Cá Thu Mua");
    map.put("admin.gui.item.type_trash", "Phân loại: Rác Tự Hủy");
    map.put("admin.gui.item.price", "Giá thu mua: {price}");
    map.put("admin.gui.item.price_hint_fine", "Chuột trái: +10 Hào (0.01 Xu) | Chuột phải: -10 Hào");
    map.put("admin.gui.item.price_hint_fast", "Shift + Click: ±100 Hào (±0.1 Xu)");
    map.put("admin.gui.item.trash_hint", "Tự động tiêu hủy ngay khi câu trúng");
    map.put("admin.gui.item.click_delete", "Click để GỠ KHỎI items.json");
    map.put("admin.gui.item.click_locked", "Đổi sang Chế Độ Xóa ở hàng dưới để gỡ");
    map.put("admin.gui.btn.filter", "Bộ Lọc: {filter}");
    map.put("admin.gui.filter.all", "Tất Cả");
    map.put("admin.gui.filter.fish", "Chỉ Cá Thu Mua");
    map.put("admin.gui.filter.trash", "Chỉ Rác Tự Hủy");
    map.put("admin.gui.btn.filter_lore", "Click để đổi nhóm vật phẩm hiển thị");
    map.put("admin.gui.btn.prev_page", "« Trang trước ({page}/{total})");
    map.put("admin.gui.btn.next_page", "Trang sau ({page}/{total}) »");
    map.put("admin.gui.btn.delete_on", "Chế Độ: XÓA NHANH");
    map.put("admin.gui.btn.delete_off", "Chế Độ: SỬA GIÁ BÁN");
    map.put("admin.gui.btn.delete_lore_on", "Click vào vật phẩm phía trên để gỡ ngay lập tức");
    map.put("admin.gui.btn.delete_lore_off", "Click ô cá để tăng/giảm giá, hoặc bấm đây để bật Xóa");
    map.put("admin.gui.btn.reload", "Tải Lại Cấu Hình & Ngôn Ngữ");
    map.put("admin.gui.btn.reload_lore", "Click để nạp lại settings, items và gói ngôn ngữ");
    map.put("admin.gui.btn.guide", "Thao Tác Nhanh Trong GUI");
    map.put("admin.gui.btn.guide_line1", "Kéo & Thả Chuột Trái vào rương: Thêm Cá (50 Hào)");
    map.put("admin.gui.btn.guide_line2", "Kéo & Thả Chuột Phải vào rương: Thêm Rác Tự Hủy");
    map.put("admin.gui.btn.guide_line3", "Click ô cá ở trên: ±10 Hào (Shift: ±100 Hào)");
    map.put("admin.gui.btn.guide_config_line1", "Chuột trái: Tăng chỉ số | Chuột phải: Giảm chỉ số");
    map.put("admin.gui.btn.guide_config_line2", "Shift + Click: Tăng/giảm nhanh mức lớn");
    map.put("admin.gui.btn.guide_config_line3", "Mọi thay đổi tự động lưu thẳng vào file JSON");
    map.put("admin.gui.msg.added_fish", "§a[KyoFishing] §fĐã thêm {item} §fvào bảng giá cá (§e{price}§f).");
    map.put("admin.gui.msg.added_trash", "§e[KyoFishing] §fĐã thêm {item} §fvào danh sách rác tự hủy.");
    map.put("admin.gui.msg.removed_item", "§c[KyoFishing] §fĐã gỡ {item} §fkhỏi items.json.");

    // Tab Settings (settings.json)
    map.put("admin.cfg.value", "Hiện tại: §e{val}");
    map.put("admin.cfg.state_on", "Trạng thái: §a§lĐANG BẬT");
    map.put("admin.cfg.state_off", "Trạng thái: §c§lĐANG TẮT");
    map.put("admin.cfg.toggle_hint", "Click để BẬT / TẮT");

    map.put("admin.cfg.jackpot_chance.name", "Tỷ Lệ Nổ Hũ Jackpot");
    map.put("admin.cfg.jackpot_chance.desc", "Tỷ lệ % gốc mỗi lần giật cần (+2%/cấp May Mắn)");
    map.put("admin.cfg.jackpot_chance.hint", "Chuột trái/phải: ±0.5% | Shift: ±5.0%");

    map.put("admin.cfg.jackpot_min.name", "Tiền Nổ Hũ Tối Thiểu");
    map.put("admin.cfg.jackpot_min.desc", "Giá trị túi tiền gốc tối thiểu trước khi nhân cấp độ");
    map.put("admin.cfg.jackpot_min.hint", "Chuột trái/phải: ±50 Hào | Shift: ±500 Hào");

    map.put("admin.cfg.jackpot_max.name", "Tiền Nổ Hũ Tối Đa");
    map.put("admin.cfg.jackpot_max.desc", "Giá trị túi tiền gốc tối đa trước khi nhân cấp độ");
    map.put("admin.cfg.jackpot_max.hint", "Chuột trái/phải: ±100 Hào | Shift: ±1.000 Hào");

    map.put("admin.cfg.max_mult.name", "Trần Hệ Số Nhân Cấp Độ");
    map.put("admin.cfg.max_mult.desc", "Giới hạn bội số thưởng Jackpot ở cấp câu cá cao");
    map.put("admin.cfg.max_mult.hint", "Chuột trái/phải: ±1x | Shift: ±5x");

    map.put("admin.cfg.level_div.name", "Hệ Số Độ Khó Lên Cấp");
    map.put("admin.cfg.level_div.desc", "Số càng lớn thì cần câu càng nhiều cá để lên cấp");
    map.put("admin.cfg.level_div.hint", "Chuột trái/phải: ±0.5 | Shift: ±2.5");

    map.put("admin.cfg.broadcast_lvl.name", "Cấp Tối Thiểu Phát Loa");
    map.put("admin.cfg.broadcast_lvl.desc", "Cấp câu cá tối thiểu để báo nổ hũ toàn server");
    map.put("admin.cfg.broadcast_lvl.hint", "Chuột trái/phải: ±50 Lv | Shift: ±200 Lv");

    map.put("admin.cfg.broadcast_cd.name", "Hồi Chiêu Phát Loa Toàn Server");
    map.put("admin.cfg.broadcast_cd.desc", "Thời gian chờ (giây) giữa 2 lần lên loa của 1 người");
    map.put("admin.cfg.broadcast_cd.hint", "Chuột trái/phải: ±30 giây | Shift: ±60 giây");

    // Tab Tournament (tournament.json)
    map.put("admin.cfg.tourney_auto.name", "Tự Động Mở Giải Đấu");
    map.put("admin.cfg.tourney_auto.desc", "Tự động mở giải câu cá ngẫu nhiên theo định kỳ");

    map.put("admin.cfg.tourney_min_int.name", "Thời Gian Chờ Tối Thiểu");
    map.put("admin.cfg.tourney_min_int.desc", "Số phút nghỉ tối thiểu trước khi mở giải tiếp theo");
    map.put("admin.cfg.tourney_min_int.hint", "Chuột trái/phải: ±5 phút | Shift: ±15 phút");

    map.put("admin.cfg.tourney_max_int.name", "Thời Gian Chờ Tối Đa");
    map.put("admin.cfg.tourney_max_int.desc", "Số phút nghỉ tối đa trước khi mở giải tiếp theo");
    map.put("admin.cfg.tourney_max_int.hint", "Chuột trái/phải: ±10 phút | Shift: ±30 phút");

    map.put("admin.cfg.tourney_min_dur.name", "Thời Lượng Giải Tối Thiểu");
    map.put("admin.cfg.tourney_min_dur.desc", "Thời gian diễn ra giải ngắn nhất (phút)");
    map.put("admin.cfg.tourney_min_dur.hint", "Chuột trái/phải: ±1 phút | Shift: ±5 phút");

    map.put("admin.cfg.tourney_max_dur.name", "Thời Lượng Giải Tối Đa");
    map.put("admin.cfg.tourney_max_dur.desc", "Thời gian diễn ra giải dài nhất (phút)");
    map.put("admin.cfg.tourney_max_dur.hint", "Chuột trái/phải: ±1 phút | Shift: ±5 phút");

    map.put("admin.cfg.tourney_players.name", "Số Người Chơi Tối Thiểu");
    map.put("admin.cfg.tourney_players.desc", "Số người online tối thiểu để giải tự động bắt đầu");
    map.put("admin.cfg.tourney_players.hint", "Chuột trái/phải: ±1 người | Shift: ±5 người");

    map.put("admin.cfg.tourney_top1.name", "Phần Thưởng Gốc Top 1");
    map.put("admin.cfg.tourney_top1.desc", "Thưởng hạng Nhất (nhân thêm x1.5 / x2.0 theo quy mô giải)");
    map.put("admin.cfg.tourney_top1.hint", "Chuột trái/phải: ±1 Xu | Shift: ±10 Xu");

    map.put("admin.cfg.tourney_top2.name", "Phần Thưởng Gốc Top 2");
    map.put("admin.cfg.tourney_top2.desc", "Thưởng hạng Nhì (nhân thêm x1.5 / x2.0 theo quy mô giải)");
    map.put("admin.cfg.tourney_top2.hint", "Chuột trái/phải: ±1 Xu | Shift: ±5 Xu");

    map.put("admin.cfg.tourney_top3.name", "Phần Thưởng Gốc Top 3");
    map.put("admin.cfg.tourney_top3.desc", "Thưởng hạng Ba (nhân thêm x1.5 / x2.0 theo quy mô giải)");
    map.put("admin.cfg.tourney_top3.hint", "Chuột trái/phải: ±500 Hào | Shift: ±5 Xu");

    return map;
  }
}