package kyofishing.command;

import com.mojang.brigadier.CommandDispatcher;
import kyofishing.config.KyoFishingConfig;
import kyofishing.manager.AutoSellManager;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class KyoFishingCommand {

  public static void register() {
    CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
      registerCommands(dispatcher);
    });
  }

  private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
    // Lệnh chính: /kyofish
    dispatcher.register(Commands.literal("kyofish")
            // Nhánh /kyofish autosell
            .then(Commands.literal("autosell")
                    .executes(context -> toggleAutoSell(context.getSource()))
            )
            // Nhánh viết tắt /kyofish as
            .then(Commands.literal("as")
                    .executes(context -> toggleAutoSell(context.getSource()))
            )
            // Nhánh Admin /kyofish reload (Chuẩn phân quyền 26.4)
            .then(Commands.literal("reload")
                    .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                    .executes(context -> {
                      KyoFishingConfig.load();
                      context.getSource().sendSuccess(
                              () -> Component.literal("§a[KyoFishing] Đã tải lại cấu hình kyofishing.json thành công!"),
                              true
                      );
                      return 1;
                    })
            )
    );

    // Lệnh tắt nhanh: /autosell
    dispatcher.register(Commands.literal("autosell")
            .executes(context -> toggleAutoSell(context.getSource()))
    );
  }

  private static int toggleAutoSell(CommandSourceStack source) {
    if (!(source.getEntity() instanceof ServerPlayer player)) {
      source.sendFailure(Component.literal("§cLệnh này chỉ dành cho người chơi!"));
      return 0;
    }

    boolean enabled = AutoSellManager.toggle(player.getUUID());
    if (enabled) {
      player.sendSystemMessage(Component.literal("§a[KyoFishing] Đã §lBẬT §achế độ Tự Động Bán Cá & Lọc Rác!"));
    } else {
      player.sendSystemMessage(Component.literal("§c[KyoFishing] Đã §lTẮT §cchế độ Tự Động Bán Cá & Lọc Rác!"));
    }
    return 1;
  }
}