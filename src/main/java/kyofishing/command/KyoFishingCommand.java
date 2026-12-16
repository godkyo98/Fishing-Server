package kyofishing.command;

import com.mojang.brigadier.CommandDispatcher;
import kyofishing.config.KyoFishingConfig;
import kyofishing.data.KyoFishingState;
import kyofishing.gui.AdminItemsConfigGui;
import kyofishing.gui.AutoSellFilterGui;
import kyofishing.lang.KyoLang;
import kyofishing.manager.AutoSellManager;
import kyofishing.manager.KyoFishingTournamentManager;
import kyofishing.manager.KyoFishingTournamentManager.TournamentMode;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;

public class KyoFishingCommand {

  public static void register() {
    CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
      registerCommands(dispatcher);
    });
  }

  private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
    // Lệnh chính: /kyofish
    dispatcher.register(Commands.literal("kyofish")
            // Mở GUI lọc đồ cá nhân: /kyofish gui
            .then(Commands.literal("gui")
                    .executes(context -> openFilterGui(context.getSource()))
            )
            // Xem Top 10 cần thủ: /kyofish top
            .then(Commands.literal("top")
                    .executes(context -> showGlobalTop(context.getSource()))
            )
            // Giải đấu câu cá: /kyofish event [start|stop]
            .then(Commands.literal("event")
                    .executes(context -> {
                      if (context.getSource().getEntity() instanceof ServerPlayer player) {
                        KyoFishingTournamentManager.sendStatusToPlayer(player);
                      }
                      return 1;
                    })
                    .then(Commands.literal("start")
                            .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                            .executes(context -> startEventCommand(
                                    context.getSource(),
                                    0,
                                    null
                            ))
                            .then(Commands.argument("minutes", IntegerArgument.integer(1, 180))
                                    .executes(context -> startEventCommand(
                                            context.getSource(),
                                            IntegerArgument.getInteger(context, "minutes"),
                                            null
                                    ))
                                    .then(Commands.literal("fish")
                                            .executes(context -> startEventCommand(
                                                    context.getSource(),
                                                    IntegerArgument.getInteger(context, "minutes"),
                                                    TournamentMode.MOST_FISH
                                            ))
                                    )
                                    .then(Commands.literal("jackpot")
                                            .executes(context -> startEventCommand(
                                                    context.getSource(),
                                                    IntegerArgument.getInteger(context, "minutes"),
                                                    TournamentMode.MOST_JACKPOTS
                                            ))
                                    )
                            )
                    )
                    .then(Commands.literal("stop")
                            .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                            .executes(context -> {
                              KyoFishingTournamentManager.endTournament(context.getSource().getServer(), true);
                              return 1;
                            })
                    )
            )
            // GUI quản lý vật phẩm & giá cá dành cho Admin: /kyofish config
            .then(Commands.literal("config")
                    .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                    .executes(context -> openAdminConfigGui(context.getSource()))
            )
            // Tải lại cấu hình & gói ngôn ngữ: /kyofish reload
            .then(Commands.literal("reload")
                    .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                    .executes(context -> {
                      CommandSourceStack source = context.getSource();
                      KyoFishingConfig.load();
                      source.sendSuccess(
                              () -> Component.literal(KyoLang.tr(source, "cmd.reload.success")),
                              true
                      );
                      return 1;
                    })
            )
    );

    // Lệnh tắt độc lập cho người chơi: /autosell [gui]
    dispatcher.register(Commands.literal("autosell")
            .executes(context -> toggleAutoSell(context.getSource()))
            .then(Commands.literal("gui")
                    .executes(context -> openFilterGui(context.getSource()))
            )
    );
  }

  private static int openFilterGui(CommandSourceStack source) {
    if (!(source.getEntity() instanceof ServerPlayer player)) {
      source.sendFailure(Component.literal(KyoLang.tr(source, "cmd.player_only")));
      return 0;
    }
    new AutoSellFilterGui(player).open();
    return 1;
  }

  private static int openAdminConfigGui(CommandSourceStack source) {
    if (!(source.getEntity() instanceof ServerPlayer player)) {
      source.sendFailure(Component.literal(KyoLang.tr(source, "cmd.player_only")));
      return 0;
    }
    new AdminItemsConfigGui(player).open();
    return 1;
  }

  private static int startEventCommand(CommandSourceStack source, int minutes, TournamentMode mode) {
    boolean started = KyoFishingTournamentManager.startTournament(source.getServer(), minutes, mode);
    if (!started) {
      source.sendFailure(Component.literal(KyoLang.tr(source, "cmd.event.already_running")));
      return 0;
    }
    return 1;
  }

  private static int toggleAutoSell(CommandSourceStack source) {
    if (!(source.getEntity() instanceof ServerPlayer player)) {
      source.sendFailure(Component.literal(KyoLang.tr(source, "cmd.player_only")));
      return 0;
    }

    boolean enabled = AutoSellManager.toggle(source.getServer(), player.getUUID());
    if (enabled) {
      player.sendSystemMessage(Component.literal(KyoLang.tr(player, "cmd.autosell.enabled")));
    } else {
      player.sendSystemMessage(Component.literal(KyoLang.tr(player, "cmd.autosell.disabled")));
    }
    return 1;
  }

  private static int showGlobalTop(CommandSourceStack source) {
    ServerPlayer viewer = (source.getEntity() instanceof ServerPlayer p) ? p : null;
    KyoFishingState state = KyoFishingState.getServerState(source.getServer());
    var list = new ArrayList<>(state.fishCaught.entrySet());
    list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

    source.sendSuccess(() -> Component.literal(KyoLang.tr(viewer, "cmd.top.header")), false);
    if (list.isEmpty()) {
      source.sendSuccess(() -> Component.literal(KyoLang.tr(viewer, "cmd.top.empty")), false);
      return 1;
    }

    int limit = Math.min(10, list.size());
    for (int i = 0; i < limit; i++) {
      var entry = list.get(i);
      String name = state.getPlayerName(entry.getKey());
      int level = state.getFishingLevel(entry.getKey());
      int count = entry.getValue();
      int rank = i + 1;
      source.sendSuccess(() -> Component.literal(KyoLang.tr(viewer, "cmd.top.entry",
              "{rank}", String.valueOf(rank),
              "{player}", name,
              "{level}", String.valueOf(level),
              "{count}", String.format("%,d", count))), false);
    }
    return 1;
  }
}