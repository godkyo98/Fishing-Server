package kyofishing.mixin;

import kyoeconomy.api.KyoEconomyAPI;
import kyofishing.config.KyoFishingConfig;
import kyofishing.data.KyoFishingState;
import kyofishing.lang.KyoLang;
import kyofishing.manager.AutoSellManager;
import kyofishing.manager.JackpotManager;
import kyofishing.manager.KyoFishingTournamentManager;
import kyofishing.util.MoneyFormatter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FishingHook.class)
public abstract class FishingHookMixin {

    @Shadow
    public abstract Player getPlayerOwner();

    @Redirect(
            method = "retrieve",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z")
    )
    private boolean kyo$interceptFishLoot(Level level, Entity entity) {
        // 1. Nếu không phải là item rớt ra (VD: cục kinh nghiệm), cho rớt bình thường
        if (!(entity instanceof ItemEntity itemEntity)) {
            return level.addFreshEntity(entity);
        }

        Player player = this.getPlayerOwner();
        if (player == null) return level.addFreshEntity(entity);

        // 2. KÍCH HOẠT VÒNG QUAY NHÂN PHẨM, GIẢI ĐẤU VÀ CỘNG ĐIỂM LEVEL CÂU CÁ
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            ServerLevel serverLevel = (ServerLevel) level;
            JackpotManager.roll(serverPlayer, serverLevel);
            KyoFishingTournamentManager.recordCatch(serverPlayer);

            KyoFishingState state = KyoFishingState.getServerState(serverLevel.getServer());
            state.updatePlayerName(serverPlayer.getUUID(), serverPlayer.getScoreboardName());
            state.addFish(serverPlayer.getUUID(), 1);
        }

        // 3. KIỂM TRA CHẾ ĐỘ AUTO-SELL CỦA NGƯỜI CHƠI
        if (level.isClientSide() || !AutoSellManager.isEnabled(level.getServer(), player.getUUID())) {
            return level.addFreshEntity(entity);
        }

        ItemStack stack = itemEntity.getItem();
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();

        // Nếu người chơi đã tích bỏ món này trong GUI -> cho rớt ra đất bình thường
        if (AutoSellManager.isItemIgnored(level.getServer(), player.getUUID(), itemId)) {
            return level.addFreshEntity(entity);
        }

        long price = KyoFishingConfig.data.fishPrices.getOrDefault(itemId, 0L);

        // 4. TỰ ĐỘNG BÁN CÁ
        if (price > 0) {
            KyoEconomyAPI.addMoneyInHao(level.getServer(), player.getUUID(), price);
            if (player instanceof ServerPlayer serverPlayer) {
                String formattedPrice = MoneyFormatter.format(serverPlayer, price);
                serverPlayer.sendOverlayMessage(KyoLang.trWithItem(
                        serverPlayer,
                        "fishing.autosell.sold",
                        stack.getHoverName(),
                        "{money}", formattedPrice
                ));
            }
            return true;
        }

        // 5. TỰ ĐỘNG LỌC RÁC
        else if (KyoFishingConfig.data.trashItems.contains(itemId)) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.sendOverlayMessage(KyoLang.trWithItem(
                        serverPlayer,
                        "fishing.autosell.trash",
                        stack.getHoverName()
                ));
            }
            return true;
        }

        // 6. VẬT PHẨM QUÝ (Sách, Yên ngựa, Cung...) -> CHO RỚT RA ĐẤT BÌNH THƯỜNG
        return level.addFreshEntity(entity);
    }
}