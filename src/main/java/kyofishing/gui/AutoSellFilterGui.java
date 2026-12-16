package kyofishing.gui;

import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import kyofishing.config.KyoFishingConfig;
import kyofishing.lang.KyoLang;
import kyofishing.manager.AutoSellManager;
import kyofishing.util.MoneyFormatter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AutoSellFilterGui extends SimpleGui {

  private record FilterEntry(String itemId, Item item, long sellPrice, boolean isTrash) {}

  private static final int ITEMS_PER_PAGE = 36;
  private final List<FilterEntry> entries = new ArrayList<>();
  private int currentPage = 0;

  public AutoSellFilterGui(ServerPlayer player) {
    super(MenuType.GENERIC_9x5, player, false);
    this.setTitle(Component.literal(KyoLang.tr(player, "gui.title"))
            .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD));
    loadEntries();
    renderPage();
  }

  private void loadEntries() {
    entries.clear();

    // 1. Nạp danh sách cá có giá bán
    for (Map.Entry<String, Long> entry : KyoFishingConfig.data.fishPrices.entrySet()) {
      Identifier id = Identifier.tryParse(entry.getKey());
      if (id == null) continue;
      Item item = BuiltInRegistries.ITEM.getValue(id);
      if (item != Items.AIR && entry.getValue() > 0) {
        entries.add(new FilterEntry(entry.getKey(), item, entry.getValue(), false));
      }
    }

    // 2. Nạp danh sách vật phẩm rác
    for (String trashId : KyoFishingConfig.data.trashItems) {
      if (KyoFishingConfig.data.fishPrices.containsKey(trashId)) continue;
      Identifier id = Identifier.tryParse(trashId);
      if (id == null) continue;
      Item item = BuiltInRegistries.ITEM.getValue(id);
      if (item != Items.AIR) {
        entries.add(new FilterEntry(trashId, item, 0L, true));
      }
    }
  }

  private void renderPage() {
    MinecraftServer server = this.player.level().getServer();
    boolean masterEnabled = AutoSellManager.isEnabled(server, this.player.getUUID());

    int totalPages = Math.max(1, (int) Math.ceil((double) entries.size() / ITEMS_PER_PAGE));
    if (currentPage >= totalPages) currentPage = totalPages - 1;
    if (currentPage < 0) currentPage = 0;

    int startIndex = currentPage * ITEMS_PER_PAGE;
    int endIndex = Math.min(startIndex + ITEMS_PER_PAGE, entries.size());

    // Vẽ 36 ô vật phẩm
    for (int slot = 0; slot < ITEMS_PER_PAGE; slot++) {
      int dataIndex = startIndex + slot;
      if (dataIndex >= endIndex) {
        this.clearSlot(slot);
        continue;
      }

      FilterEntry entry = entries.get(dataIndex);
      boolean ignored = AutoSellManager.isItemIgnored(server, this.player.getUUID(), entry.itemId());
      boolean activeForItem = !ignored;

      GuiElementBuilder builder = GuiElementBuilder.from(new ItemStack(entry.item()))
              .glow(activeForItem);

      if (entry.isTrash()) {
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.item.category_trash"))
                .withStyle(ChatFormatting.GRAY));
      } else {
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.item.sell_price", "{price}", MoneyFormatter.format(entry.sellPrice())))
                .withStyle(ChatFormatting.GOLD));
      }

      builder.addLoreLine(Component.empty());

      if (activeForItem) {
        String statusKey = entry.isTrash() ? "gui.item.status_trash" : "gui.item.status_sell";
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, statusKey))
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.item.click_keep"))
                .withStyle(ChatFormatting.YELLOW));
      } else {
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.item.status_keep"))
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.item.click_enable"))
                .withStyle(ChatFormatting.GREEN));
      }

      if (!masterEnabled) {
        builder.addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.item.master_off_warn"))
                .withStyle(ChatFormatting.DARK_RED));
      }

      builder.setCallback(() -> {
        AutoSellManager.toggleIgnoredItem(server, this.player.getUUID(), entry.itemId());
        playClickSound();
        renderPage();
      });

      this.setSlot(slot, builder);
    }

    // Vẽ nền thanh công cụ hàng dưới (Slot 36 -> 44)
    for (int slot = 36; slot < 45; slot++) {
      this.setSlot(slot, GuiElementBuilder.from(new ItemStack(Items.GLASS_PANE))
              .setName(Component.empty()));
    }

    // Slot 36: Trang trước
    if (currentPage > 0) {
      this.setSlot(36, GuiElementBuilder.from(new ItemStack(Items.ARROW))
              .setName(Component.literal(KyoLang.tr(this.player, "gui.btn.prev_page",
                              "{page}", String.valueOf(currentPage),
                              "{total}", String.valueOf(totalPages)))
                      .withStyle(ChatFormatting.YELLOW))
              .setCallback(() -> {
                currentPage--;
                playClickSound();
                renderPage();
              }));
    }

    // Slot 39: Công tắc tổng Bật/Tắt Auto-Sell
    Item toggleIcon = masterEnabled ? Items.SLIME_BALL : Items.GUNPOWDER;
    Component toggleTitle = masterEnabled
            ? Component.literal(KyoLang.tr(this.player, "gui.btn.master_on")).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
            : Component.literal(KyoLang.tr(this.player, "gui.btn.master_off")).withStyle(ChatFormatting.RED, ChatFormatting.BOLD);

    this.setSlot(39, GuiElementBuilder.from(new ItemStack(toggleIcon))
            .setName(toggleTitle)
            .addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.btn.master_lore")).withStyle(ChatFormatting.GRAY))
            .setCallback(() -> {
              AutoSellManager.toggle(server, this.player.getUUID());
              playClickSound();
              renderPage();
            }));

    // Slot 40: Chọn tất cả
    this.setSlot(40, GuiElementBuilder.from(new ItemStack(Items.EMERALD_BLOCK))
            .setName(Component.literal(KyoLang.tr(this.player, "gui.btn.select_all")).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
            .addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.btn.select_all_lore")).withStyle(ChatFormatting.GRAY))
            .setCallback(() -> {
              AutoSellManager.setAllItemsIgnored(server, this.player.getUUID(), false, List.of());
              playClickSound();
              renderPage();
            }));

    // Slot 41: Bỏ chọn tất cả
    this.setSlot(41, GuiElementBuilder.from(new ItemStack(Items.REDSTONE_BLOCK))
            .setName(Component.literal(KyoLang.tr(this.player, "gui.btn.deselect_all")).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
            .addLoreLine(Component.literal(KyoLang.tr(this.player, "gui.btn.deselect_all_lore")).withStyle(ChatFormatting.GRAY))
            .setCallback(() -> {
              List<String> allIds = new ArrayList<>();
              for (FilterEntry e : entries) {
                allIds.add(e.itemId());
              }
              AutoSellManager.setAllItemsIgnored(server, this.player.getUUID(), true, allIds);
              playClickSound();
              renderPage();
            }));

    // Slot 44: Trang sau
    if (currentPage < totalPages - 1) {
      this.setSlot(44, GuiElementBuilder.from(new ItemStack(Items.ARROW))
              .setName(Component.literal(KyoLang.tr(this.player, "gui.btn.next_page",
                              "{page}", String.valueOf(currentPage + 2),
                              "{total}", String.valueOf(totalPages)))
                      .withStyle(ChatFormatting.YELLOW))
              .setCallback(() -> {
                currentPage++;
                playClickSound();
                renderPage();
              }));
    }
  }

  private void playClickSound() {
    this.player.level().playSound(
            null,
            this.player.blockPosition(),
            SoundEvents.UI_BUTTON_CLICK.value(),
            SoundSource.MASTER,
            0.5f,
            1.0f
    );
  }
}