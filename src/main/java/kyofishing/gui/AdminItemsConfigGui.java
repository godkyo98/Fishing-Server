package kyofishing.gui;

import eu.pb4.sgui.api.ClickType;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import kyofishing.config.KyoFishingConfig;
import kyofishing.lang.KyoLang;
import kyofishing.util.MoneyFormatter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class AdminItemsConfigGui extends SimpleGui {

  private record ConfigEntry(String itemId, Item item, long sellPriceHao, boolean isTrash) {}

  private enum AdminTab {
    ITEMS("admin.gui.tab.items", Items.CHEST),
    SETTINGS("admin.gui.tab.settings", Items.GOLD_INGOT),
    TOURNAMENT("admin.gui.tab.tournament", Items.FISHING_ROD);

    final String langKey;
    final Item icon;

    AdminTab(String langKey, Item icon) {
      this.langKey = langKey;
      this.icon = icon;
    }

    AdminTab next() {
      return switch (this) {
        case ITEMS -> SETTINGS;
        case SETTINGS -> TOURNAMENT;
        case TOURNAMENT -> ITEMS;
      };
    }
  }

  private enum FilterMode {
    ALL("admin.gui.filter.all", Items.COMPASS),
    FISH_ONLY("admin.gui.filter.fish", Items.COD),
    TRASH_ONLY("admin.gui.filter.trash", Items.LILY_PAD);

    final String langKey;
    final Item icon;

    FilterMode(String langKey, Item icon) {
      this.langKey = langKey;
      this.icon = icon;
    }

    FilterMode next() {
      return switch (this) {
        case ALL -> FISH_ONLY;
        case FISH_ONLY -> TRASH_ONLY;
        case TRASH_ONLY -> ALL;
      };
    }
  }

  // Đối chiếu tỷ giá shop.json (1 Xu = 1000 Hào; cá sống 0.01 - 0.1 Xu)
  private static final long DEFAULT_FISH_PRICE_HAO = 50L;   // 0.05 Xu
  private static final long FINE_STEP_HAO = 10L;            // 0.01 Xu
  private static final long FAST_STEP_HAO = 100L;           // 0.10 Xu
  private static final long MIN_FISH_PRICE_HAO = 1L;        // 0.001 Xu

  private static final int ITEMS_PER_PAGE = 45;
  private static final Set<AdminItemsConfigGui> OPEN_GUIS = ConcurrentHashMap.newKeySet();

  private final List<ConfigEntry> entries = new ArrayList<>();
  private AdminTab activeTab = AdminTab.ITEMS;
  private FilterMode filterMode = FilterMode.ALL;
  private boolean deleteMode = false;
  private int currentPage = 0;

  public AdminItemsConfigGui(ServerPlayer player) {
    super(MenuType.GENERIC_9x6, player, false);
    OPEN_GUIS.removeIf(gui -> !gui.isOpen());
    OPEN_GUIS.add(this);
    refresh();
  }

  public static void broadcastRefresh() {
    for (AdminItemsConfigGui gui : new ArrayList<>(OPEN_GUIS)) {
      if (gui.isOpen()) {
        gui.refresh();
      } else {
        OPEN_GUIS.remove(gui);
      }
    }
  }

  public void refresh() {
    if (activeTab == AdminTab.ITEMS) {
      loadEntries();
    }
    renderPage();
  }

  private void loadEntries() {
    entries.clear();

    if (filterMode == FilterMode.ALL || filterMode == FilterMode.FISH_ONLY) {
      for (Map.Entry<String, Long> entry : KyoFishingConfig.data.fishPrices.entrySet()) {
        Identifier id = Identifier.tryParse(entry.getKey());
        if (id == null) continue;
        Item item = BuiltInRegistries.ITEM.getValue(id);
        if (item != Items.AIR && entry.getValue() > 0) {
          entries.add(new ConfigEntry(entry.getKey(), item, entry.getValue(), false));
        }
      }
    }

    if (filterMode == FilterMode.ALL || filterMode == FilterMode.TRASH_ONLY) {
      for (String trashId : KyoFishingConfig.data.trashItems) {
        if (KyoFishingConfig.data.fishPrices.containsKey(trashId)) continue;
        Identifier id = Identifier.tryParse(trashId);
        if (id == null) continue;
        Item item = BuiltInRegistries.ITEM.getValue(id);
        if (item != Items.AIR) {
          entries.add(new ConfigEntry(trashId, item, 0L, true));
        }
      }
    }
  }

  private void renderPage() {
    // Xóa sạch 45 ô nội dung phía trên trước khi vẽ tab hiện tại
    for (int slot = 0; slot < ITEMS_PER_PAGE; slot++) {
      this.clearSlot(slot);
    }

    switch (activeTab) {
      case ITEMS -> renderItemsTab();
      case SETTINGS -> renderSettingsTab();
      case TOURNAMENT -> renderTournamentTab();
    }

    renderBottomToolbar();
  }

  // =========================================================================
  // TAB 1: QUẢN LÝ CÁ THU MUA & RÁC TỰ HỦY (items.json)
  // =========================================================================
  private void renderItemsTab() {
    int totalPages = Math.max(1, (int) Math.ceil((double) entries.size() / ITEMS_PER_PAGE));
    if (currentPage >= totalPages) currentPage = totalPages - 1;
    if (currentPage < 0) currentPage = 0;

    String modeLabel = KyoLang.tr(this.player, deleteMode ? "admin.gui.mode.delete" : "admin.gui.mode.edit");
    this.setTitle(Component.literal(KyoLang.tr(
            this.player,
            "admin.gui.title.items",
            "{mode}", modeLabel,
            "{page}", String.valueOf(currentPage + 1),
            "{total}", String.valueOf(totalPages)
    )));

    int startIndex = currentPage * ITEMS_PER_PAGE;
    int endIndex = Math.min(startIndex + ITEMS_PER_PAGE, entries.size());

    for (int slot = 0; slot < ITEMS_PER_PAGE; slot++) {
      int dataIndex = startIndex + slot;
      if (dataIndex >= endIndex) {
        continue;
      }

      ConfigEntry entry = entries.get(dataIndex);
      ItemStack displayStack = new ItemStack(entry.item());
      GuiElementBuilder builder = GuiElementBuilder.from(displayStack)
              .glow(!entry.isTrash());

      builder.addLoreLine(Component.literal(KyoLang.tr(
              this.player,
              "admin.gui.item.id",
              "{id}", entry.itemId()
      )).withStyle(ChatFormatting.DARK_GRAY));

      if (entry.isTrash()) {
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.item.type_trash"))
                .withStyle(ChatFormatting.RED));
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.item.trash_hint"))
                .withStyle(ChatFormatting.GRAY));
      } else {
        String formattedPrice = MoneyFormatter.format(this.player, entry.sellPriceHao());
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.item.type_fish"))
                .withStyle(ChatFormatting.AQUA));
        builder.addLoreLine(Component.literal(KyoLang.tr(
                this.player,
                "admin.gui.item.price",
                "{price}", formattedPrice
        )).withStyle(ChatFormatting.GOLD));
      }

      builder.addLoreLine(Component.empty());

      if (deleteMode) {
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.item.click_delete"))
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
      } else if (!entry.isTrash()) {
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.item.price_hint_fine"))
                .withStyle(ChatFormatting.YELLOW));
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.item.price_hint_fast"))
                .withStyle(ChatFormatting.GREEN));
      } else {
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.item.click_locked"))
                .withStyle(ChatFormatting.DARK_GRAY));
      }

      builder.setCallback(type -> {
        if (deleteMode) {
          if (KyoFishingConfig.removeItemConfig(entry.itemId())) {
            this.player.sendSystemMessage(KyoLang.trWithItem(
                    this.player,
                    "admin.gui.msg.removed_item",
                    displayStack.getHoverName()
            ));
            playSound(SoundEvents.ITEM_BREAK.value(), 0.8f);
            broadcastRefresh();
          }
          return;
        }

        if (!entry.isTrash() && (type.isLeft || type.isRight)) {
          long step = type.shift ? FAST_STEP_HAO : FINE_STEP_HAO;
          long delta = type.isLeft ? step : -step;
          long newPrice = Math.max(MIN_FISH_PRICE_HAO, entry.sellPriceHao() + delta);

          if (newPrice != entry.sellPriceHao()) {
            KyoFishingConfig.setFishPrice(entry.itemId(), newPrice);
            playClickSound();
            broadcastRefresh();
          }
        }
      });

      this.setSlot(slot, builder);
    }
  }

  // =========================================================================
  // TAB 2: CÀI ĐẶT CHUNG - JACKPOT & CẤP ĐỘ (settings.json)
  // =========================================================================
  private void renderSettingsTab() {
    this.setTitle(Component.literal(KyoLang.tr(this.player, "admin.gui.title.settings")));
    var cfg = KyoFishingConfig.data;

    // Slot 11: jackpotMoneyChance (%)
    setNumericSettingSlot(
            11,
            Items.GOLD_INGOT,
            "admin.cfg.jackpot_chance",
            String.format(Locale.US, "%.1f%%", cfg.jackpotMoneyChance),
            type -> {
              double step = type.shift ? 5.0 : 0.5;
              double delta = type.isLeft ? step : -step;
              double next = Math.round((cfg.jackpotMoneyChance + delta) * 10.0) / 10.0;
              cfg.jackpotMoneyChance = Math.max(0.0, Math.min(100.0, next));
            }
    );

    // Slot 13: jackpotMoneyMin (Hào)
    setNumericSettingSlot(
            13,
            Items.COPPER_INGOT,
            "admin.cfg.jackpot_min",
            MoneyFormatter.format(this.player, cfg.jackpotMoneyMin),
            type -> {
              long step = type.shift ? 500L : 50L;
              long delta = type.isLeft ? step : -step;
              cfg.jackpotMoneyMin = Math.max(1L, cfg.jackpotMoneyMin + delta);
              if (cfg.jackpotMoneyMax < cfg.jackpotMoneyMin) {
                cfg.jackpotMoneyMax = cfg.jackpotMoneyMin;
              }
            }
    );

    // Slot 15: jackpotMoneyMax (Hào)
    setNumericSettingSlot(
            15,
            Items.DIAMOND,
            "admin.cfg.jackpot_max",
            MoneyFormatter.format(this.player, cfg.jackpotMoneyMax),
            type -> {
              long step = type.shift ? 1000L : 100L;
              long delta = type.isLeft ? step : -step;
              cfg.jackpotMoneyMax = Math.max(cfg.jackpotMoneyMin, cfg.jackpotMoneyMax + delta);
            }
    );

    // Slot 20: maxJackpotMultiplier (x)
    setNumericSettingSlot(
            20,
            Items.ENCHANTED_BOOK,
            "admin.cfg.max_mult",
            cfg.maxJackpotMultiplier + "x",
            type -> {
              int step = type.shift ? 5 : 1;
              int delta = type.isLeft ? step : -step;
              cfg.maxJackpotMultiplier = Math.max(1, Math.min(100, cfg.maxJackpotMultiplier + delta));
            }
    );

    // Slot 22: levelDifficultyDivisor
    setNumericSettingSlot(
            22,
            Items.EXPERIENCE_BOTTLE,
            "admin.cfg.level_div",
            String.format(Locale.US, "%.1f", cfg.levelDifficultyDivisor),
            type -> {
              double step = type.shift ? 2.5 : 0.5;
              double delta = type.isLeft ? step : -step;
              double next = Math.round((cfg.levelDifficultyDivisor + delta) * 10.0) / 10.0;
              cfg.levelDifficultyDivisor = Math.max(0.5, Math.min(100.0, next));
            }
    );

    // Slot 24: broadcastMinLevel
    setNumericSettingSlot(
            24,
            Items.BELL,
            "admin.cfg.broadcast_lvl",
            "Lv." + cfg.broadcastMinLevel,
            type -> {
              int step = type.shift ? 200 : 50;
              int delta = type.isLeft ? step : -step;
              cfg.broadcastMinLevel = Math.max(0, Math.min(10000, cfg.broadcastMinLevel + delta));
            }
    );

    // Slot 31: broadcastCooldownSeconds
    setNumericSettingSlot(
            31,
            Items.CLOCK,
            "admin.cfg.broadcast_cd",
            cfg.broadcastCooldownSeconds + "s",
            type -> {
              int step = type.shift ? 60 : 30;
              int delta = type.isLeft ? step : -step;
              cfg.broadcastCooldownSeconds = Math.max(0, Math.min(3600, cfg.broadcastCooldownSeconds + delta));
            }
    );
  }

  // =========================================================================
  // TAB 3: GIẢI ĐẤU CÂU CÁ TỰ ĐỘNG (tournament.json)
  // =========================================================================
  private void renderTournamentTab() {
    this.setTitle(Component.literal(KyoLang.tr(this.player, "admin.gui.title.tournament")));
    var cfg = KyoFishingConfig.data;

    // Slot 11: tournamentAutoEnabled (Boolean)
    setBooleanSettingSlot(
            11,
            Items.LEVER,
            "admin.cfg.tourney_auto",
            cfg.tournamentAutoEnabled,
            () -> cfg.tournamentAutoEnabled = !cfg.tournamentAutoEnabled
    );

    // Slot 13: tournamentMinIntervalMinutes
    setNumericSettingSlot(
            13,
            Items.CLOCK,
            "admin.cfg.tourney_min_int",
            cfg.tournamentMinIntervalMinutes + " min",
            type -> {
              int step = type.shift ? 15 : 5;
              int delta = type.isLeft ? step : -step;
              cfg.tournamentMinIntervalMinutes = Math.max(5, Math.min(1440, cfg.tournamentMinIntervalMinutes + delta));
              if (cfg.tournamentMaxIntervalMinutes < cfg.tournamentMinIntervalMinutes) {
                cfg.tournamentMaxIntervalMinutes = cfg.tournamentMinIntervalMinutes;
              }
            }
    );

    // Slot 15: tournamentMaxIntervalMinutes
    setNumericSettingSlot(
            15,
            Items.COMPASS,
            "admin.cfg.tourney_max_int",
            cfg.tournamentMaxIntervalMinutes + " min",
            type -> {
              int step = type.shift ? 30 : 10;
              int delta = type.isLeft ? step : -step;
              cfg.tournamentMaxIntervalMinutes = Math.max(cfg.tournamentMinIntervalMinutes, Math.min(2880, cfg.tournamentMaxIntervalMinutes + delta));
            }
    );

    // Slot 20: tournamentMinDurationMinutes
    setNumericSettingSlot(
            20,
            Items.FISHING_ROD,
            "admin.cfg.tourney_min_dur",
            cfg.tournamentMinDurationMinutes + " min",
            type -> {
              int step = type.shift ? 5 : 1;
              int delta = type.isLeft ? step : -step;
              cfg.tournamentMinDurationMinutes = Math.max(1, Math.min(180, cfg.tournamentMinDurationMinutes + delta));
              if (cfg.tournamentMaxDurationMinutes < cfg.tournamentMinDurationMinutes) {
                cfg.tournamentMaxDurationMinutes = cfg.tournamentMinDurationMinutes;
              }
            }
    );

    // Slot 22: tournamentMaxDurationMinutes
    setNumericSettingSlot(
            22,
            Items.REDSTONE,
            "admin.cfg.tourney_max_dur",
            cfg.tournamentMaxDurationMinutes + " min",
            type -> {
              int step = type.shift ? 5 : 1;
              int delta = type.isLeft ? step : -step;
              cfg.tournamentMaxDurationMinutes = Math.max(cfg.tournamentMinDurationMinutes, Math.min(240, cfg.tournamentMaxDurationMinutes + delta));
            }
    );

    // Slot 24: tournamentMinPlayers
    setNumericSettingSlot(
            24,
            Items.NAME_TAG,
            "admin.cfg.tourney_players",
            String.valueOf(cfg.tournamentMinPlayers),
            type -> {
              int step = type.shift ? 5 : 1;
              int delta = type.isLeft ? step : -step;
              cfg.tournamentMinPlayers = Math.max(1, Math.min(100, cfg.tournamentMinPlayers + delta));
            }
    );

    // Slot 29: tournamentRewardTop1
    setNumericSettingSlot(
            29,
            Items.GOLD_INGOT,
            "admin.cfg.tourney_top1",
            MoneyFormatter.format(this.player, cfg.tournamentRewardTop1),
            type -> {
              long step = type.shift ? 10000L : 1000L;
              long delta = type.isLeft ? step : -step;
              cfg.tournamentRewardTop1 = Math.max(0L, cfg.tournamentRewardTop1 + delta);
            }
    );

    // Slot 31: tournamentRewardTop2
    setNumericSettingSlot(
            31,
            Items.IRON_INGOT,
            "admin.cfg.tourney_top2",
            MoneyFormatter.format(this.player, cfg.tournamentRewardTop2),
            type -> {
              long step = type.shift ? 5000L : 1000L;
              long delta = type.isLeft ? step : -step;
              cfg.tournamentRewardTop2 = Math.max(0L, cfg.tournamentRewardTop2 + delta);
            }
    );

    // Slot 33: tournamentRewardTop3
    setNumericSettingSlot(
            33,
            Items.COPPER_INGOT,
            "admin.cfg.tourney_top3",
            MoneyFormatter.format(this.player, cfg.tournamentRewardTop3),
            type -> {
              long step = type.shift ? 5000L : 500L;
              long delta = type.isLeft ? step : -step;
              cfg.tournamentRewardTop3 = Math.max(0L, cfg.tournamentRewardTop3 + delta);
            }
    );
  }

  // =========================================================================
  // THANH CÔNG CỤ HÀNG ĐÁY (Slot 45 -> 53)
  // =========================================================================
  private void renderBottomToolbar() {
    for (int slot = 45; slot < 54; slot++) {
      this.setSlot(slot, GuiElementBuilder.from(new ItemStack(Items.GLASS_PANE))
              .setName(Component.empty()));
    }

    // Slot 45: Nút Chuyển Tab (Items <-> Settings <-> Tournament)
    String tabName = KyoLang.tr(this.player, activeTab.langKey);
    this.setSlot(45, GuiElementBuilder.from(new ItemStack(activeTab.icon))
            .glow(true)
            .setName(Component.literal(KyoLang.tr(
                    this.player,
                    "admin.gui.tab.btn",
                    "{tab}", tabName
            )).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
            .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.tab.lore"))
                    .withStyle(ChatFormatting.GRAY))
            .setCallback(() -> {
              activeTab = activeTab.next();
              currentPage = 0;
              playClickSound();
              refresh();
            }));

    // Các nút riêng cho Tab 1 (Vật Phẩm)
    if (activeTab == AdminTab.ITEMS) {
      int totalPages = Math.max(1, (int) Math.ceil((double) entries.size() / ITEMS_PER_PAGE));

      // Slot 46: Bộ lọc Tất cả / Chỉ Cá / Chỉ Rác
      String filterName = KyoLang.tr(this.player, filterMode.langKey);
      this.setSlot(46, GuiElementBuilder.from(new ItemStack(filterMode.icon))
              .setName(Component.literal(KyoLang.tr(
                      this.player,
                      "admin.gui.btn.filter",
                      "{filter}", filterName
              )).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
              .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.filter_lore"))
                      .withStyle(ChatFormatting.GRAY))
              .setCallback(() -> {
                filterMode = filterMode.next();
                currentPage = 0;
                playClickSound();
                refresh();
              }));

      // Slot 47: Trang trước
      if (currentPage > 0) {
        this.setSlot(47, GuiElementBuilder.from(new ItemStack(Items.ARROW))
                .setName(Component.literal(KyoLang.tr(
                        this.player,
                        "admin.gui.btn.prev_page",
                        "{page}", String.valueOf(currentPage),
                        "{total}", String.valueOf(totalPages)
                )).withStyle(ChatFormatting.YELLOW))
                .setCallback(() -> {
                  currentPage--;
                  playClickSound();
                  renderPage();
                }));
      }

      // Slot 48: Công tắc Chế Độ Sửa Giá <-> Xóa Nhanh
      Item modeIcon = deleteMode ? Items.TNT : Items.EMERALD;
      Component modeTitle = deleteMode
              ? Component.literal(KyoLang.tr(this.player, "admin.gui.btn.delete_on")).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
              : Component.literal(KyoLang.tr(this.player, "admin.gui.btn.delete_off")).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
      String modeLoreKey = deleteMode ? "admin.gui.btn.delete_lore_on" : "admin.gui.btn.delete_lore_off";

      this.setSlot(48, GuiElementBuilder.from(new ItemStack(modeIcon))
              .glow(deleteMode)
              .setName(modeTitle)
              .addLoreLine(Component.literal(KyoLang.tr(this.player, modeLoreKey)).withStyle(ChatFormatting.GRAY))
              .setCallback(() -> {
                deleteMode = !deleteMode;
                playClickSound();
                renderPage();
              }));

      // Slot 51: Trang sau
      if (currentPage < totalPages - 1) {
        this.setSlot(51, GuiElementBuilder.from(new ItemStack(Items.ARROW))
                .setName(Component.literal(KyoLang.tr(
                        this.player,
                        "admin.gui.btn.next_page",
                        "{page}", String.valueOf(currentPage + 2),
                        "{total}", String.valueOf(totalPages)
                )).withStyle(ChatFormatting.YELLOW))
                .setCallback(() -> {
                  currentPage++;
                  playClickSound();
                  renderPage();
                }));
      }
    }

    // Slot 49: Sách hướng dẫn thao tác (tự đổi nội dung theo Tab)
    GuiElementBuilder guideBuilder = GuiElementBuilder.from(new ItemStack(Items.BOOK))
            .setName(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.guide"))
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

    if (activeTab == AdminTab.ITEMS) {
      guideBuilder
              .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.guide_line1"))
                      .withStyle(ChatFormatting.GREEN))
              .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.guide_line2"))
                      .withStyle(ChatFormatting.RED))
              .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.guide_line3"))
                      .withStyle(ChatFormatting.YELLOW));
    } else {
      guideBuilder
              .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.guide_config_line1"))
                      .withStyle(ChatFormatting.YELLOW))
              .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.guide_config_line2"))
                      .withStyle(ChatFormatting.GREEN))
              .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.guide_config_line3"))
                      .withStyle(ChatFormatting.AQUA));
    }
    this.setSlot(49, guideBuilder);

    // Slot 50: Nút Hot-Reload Config & Lang
    this.setSlot(50, GuiElementBuilder.from(new ItemStack(Items.NETHER_STAR))
            .setName(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.reload"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD))
            .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.gui.btn.reload_lore"))
                    .withStyle(ChatFormatting.GRAY))
            .setCallback(() -> {
              KyoFishingConfig.load();
              this.player.sendSystemMessage(Component.literal(KyoLang.tr(this.player, "cmd.reload.success")));
              playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0f);
              broadcastRefresh();
            }));
  }

  // =========================================================================
  // HELPERS TẠO Ô CẤU HÌNH SỐ & CÔNG TẮC BẬT/TẮT
  // =========================================================================
  private void setNumericSettingSlot(int slot, Item icon, String keyPrefix, String formattedValue, Consumer<ClickType> adjuster) {
    this.setSlot(slot, GuiElementBuilder.from(new ItemStack(icon))
            .setName(Component.literal(KyoLang.tr(this.player, keyPrefix + ".name"))
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
            .addLoreLine(Component.literal(KyoLang.tr(this.player, keyPrefix + ".desc"))
                    .withStyle(ChatFormatting.GRAY))
            .addLoreLine(Component.empty())
            .addLoreLine(Component.literal(KyoLang.tr(
                    this.player,
                    "admin.cfg.value",
                    "{val}", formattedValue
            )).withStyle(ChatFormatting.WHITE))
            .addLoreLine(Component.literal(KyoLang.tr(this.player, keyPrefix + ".hint"))
                    .withStyle(ChatFormatting.YELLOW))
            .setCallback(type -> {
              if (type.isLeft || type.isRight) {
                adjuster.accept(type);
                KyoFishingConfig.save();
                playClickSound();
                broadcastRefresh();
              }
            }));
  }

  private void setBooleanSettingSlot(int slot, Item icon, String keyPrefix, boolean currentValue, Runnable toggler) {
    String stateKey = currentValue ? "admin.cfg.state_on" : "admin.cfg.state_off";
    this.setSlot(slot, GuiElementBuilder.from(new ItemStack(icon))
            .glow(currentValue)
            .setName(Component.literal(KyoLang.tr(this.player, keyPrefix + ".name"))
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
            .addLoreLine(Component.literal(KyoLang.tr(this.player, keyPrefix + ".desc"))
                    .withStyle(ChatFormatting.GRAY))
            .addLoreLine(Component.empty())
            .addLoreLine(Component.literal(KyoLang.tr(this.player, stateKey)))
            .addLoreLine(Component.literal(KyoLang.tr(this.player, "admin.cfg.toggle_hint"))
                    .withStyle(ChatFormatting.YELLOW))
            .setCallback(() -> {
              toggler.run();
              KyoFishingConfig.save();
              playClickSound();
              broadcastRefresh();
            }));
  }

  @Override
  public boolean onAnyClick(int index, ClickType type, ContainerInput action) {
    // Kéo thả vật phẩm vào rương chỉ kích hoạt khi đang ở Tab 1 (Vật Phẩm)
    if (index >= 0 && index < this.getVirtualSize()) {
      ItemStack carried = this.player.containerMenu.getCarried();
      if (!carried.isEmpty()) {
        if (activeTab == AdminTab.ITEMS && !type.isDragging && (type.isLeft || type.isRight)) {
          String itemId = BuiltInRegistries.ITEM.getKey(carried.getItem()).toString();
          if (type.isLeft) {
            Long existingPrice = KyoFishingConfig.data.fishPrices.get(itemId);
            long priceToSet = (existingPrice != null && existingPrice > 0)
                    ? existingPrice
                    : DEFAULT_FISH_PRICE_HAO;

            KyoFishingConfig.setFishPrice(itemId, priceToSet);
            this.player.sendSystemMessage(KyoLang.trWithItem(
                    this.player,
                    "admin.gui.msg.added_fish",
                    carried.getHoverName(),
                    "{price}", MoneyFormatter.format(this.player, priceToSet)
            ));
            playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f);
            broadcastRefresh();
          } else if (type.isRight) {
            KyoFishingConfig.addTrashItem(itemId);
            this.player.sendSystemMessage(KyoLang.trWithItem(
                    this.player,
                    "admin.gui.msg.added_trash",
                    carried.getHoverName()
            ));
            playClickSound();
            broadcastRefresh();
          }
        }
        this.player.containerMenu.sendAllDataToRemote();
        return false;
      }
    }

    return super.onAnyClick(index, type, action);
  }

  private void playClickSound() {
    playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f);
  }

  private void playSound(SoundEvent sound, float pitch) {
    this.player.level().playSound(
            null,
            this.player.blockPosition(),
            sound,
            SoundSource.MASTER,
            0.6f,
            pitch
    );
  }
}