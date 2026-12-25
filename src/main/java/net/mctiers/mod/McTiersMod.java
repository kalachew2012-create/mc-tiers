package net.mctiers.mod;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.mctiers.mod.data.LeaderboardStore;
import net.mctiers.mod.kit.KitManager;
import net.mctiers.mod.model.GameMode;
import net.mctiers.mod.model.TierRank;
import net.mctiers.mod.spawn.SpawnManager;
import net.mctiers.mod.tier.TierTestManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class McTiersMod implements ModInitializer {
    public static final String MOD_ID = "mctiers";

    @Override
    public void onInitialize() {
        KitManager.ensureDir();
        LeaderboardStore.load();
        ServerTickEvents.END_SERVER_TICK.register(TierTestManager::tick);

        // При входе — безопасно телепортируем игрока на спавн после полной загрузки чанка
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            server.execute(() -> {
                if (!player.isDisconnected()) {
                    SpawnManager.teleportToSpawn(player);
                    player.sendMessage(Text.literal("[MC Tiers] Нажми U, чтобы открыть меню тир-тестов и лидерборд.").formatted(Formatting.GOLD));
                }
            });
        });

        // При выходе — очищаем арену, вещи и статус тестера
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            TierTestManager.onDisconnect(handler.getPlayer());
        });

        // Защита игроков от урона на спавне
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayerEntity player && SpawnManager.isInSpawn(player)) {
                return false;
            }
            return true;
        });

        // Команды /spawn и /mctiers
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("spawn").executes(ctx -> {
                ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                SpawnManager.teleportToSpawn(player);
                return 1;
            }));

            dispatcher.register(CommandManager.literal("mctiers")
                .then(CommandManager.literal("setspawn").executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                    SpawnManager.setSpawnPos(player.getBlockPos());
                    player.sendMessage(Text.literal("[MC Tiers] Спавн обновлён: " + player.getBlockPos().toShortString()).formatted(Formatting.GREEN));
                    return 1;
                }))
                .then(CommandManager.literal("test")
                    .then(CommandManager.argument("mode", StringArgumentType.word()).executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                        GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                        TierTestManager.sendDuelInvite(player, mode);
                        return 1;
                    })))
                .then(CommandManager.literal("duel")
                    .then(CommandManager.argument("mode", StringArgumentType.word())
                        .executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                            GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                            TierTestManager.startPracticeDuel(player, mode, TierRank.LT3);
                            return 1;
                        })
                        .then(CommandManager.argument("tier", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                            GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                            TierRank rank = TierRank.fromCode(StringArgumentType.getString(ctx, "tier"));
                            TierTestManager.startPracticeDuel(player, mode, rank);
                            return 1;
                        }))))
                .then(CommandManager.literal("accept").executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                    TierTestManager.acceptDuel(player);
                    return 1;
                }))
                .then(CommandManager.literal("decline").executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                    TierTestManager.declineDuel(player);
                    return 1;
                }))
                .then(CommandManager.literal("testplayer")
                    .then(CommandManager.argument("target", EntityArgumentType.player())
                        .then(CommandManager.argument("mode", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayerEntity tester = ctx.getSource().getPlayerOrThrow();
                            ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
                            GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                            TierTestManager.invitePlayerAsTester(tester, target, mode);
                            return 1;
                        }))))
                .then(CommandManager.literal("verdict")
                    .then(CommandManager.argument("target", EntityArgumentType.player())
                        .then(CommandManager.argument("mode", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayerEntity tester = ctx.getSource().getPlayerOrThrow();
                            ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
                            GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                            TierTestManager.sendVerdictChoices(tester, target, mode);
                            return 1;
                        }))))
                .then(CommandManager.literal("setrank")
                    .then(CommandManager.argument("target", EntityArgumentType.player())
                        .then(CommandManager.argument("mode", StringArgumentType.word())
                            .then(CommandManager.argument("rank", StringArgumentType.word()).executes(ctx -> {
                                ServerPlayerEntity tester = ctx.getSource().getPlayerOrThrow();
                                ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "target");
                                GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                                TierRank rank = TierRank.fromCode(StringArgumentType.getString(ctx, "rank"));
                                TierTestManager.setRankByTester(tester, target, mode, rank);
                                return 1;
                            })))))
                .then(CommandManager.literal("testermode")
                    .then(CommandManager.literal("on").executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                        TierTestManager.setTesterMode(player, true);
                        return 1;
                    }))
                    .then(CommandManager.literal("off").executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                        TierTestManager.setTesterMode(player, false);
                        return 1;
                    })))
                .then(CommandManager.literal("testers")
                    .executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                        long sec = TierTestManager.secondsUntilRotation(ctx.getSource().getServer());
                        player.sendMessage(Text.literal("=== Тестеры по режимам (смена через " + sec + " сек) ===").formatted(Formatting.GOLD));
                        for (GameMode m : GameMode.values()) {
                            player.sendMessage(Text.literal(m.displayName() + ": ").formatted(Formatting.AQUA)
                                .append(Text.literal(String.join(", ", TierTestManager.getActiveTesters(m))).formatted(Formatting.GREEN))
                                .append(Text.literal(" | Запас: " + String.join(", ", TierTestManager.getBackupTesters(m))).formatted(Formatting.GRAY)));
                        }
                        return 1;
                    })
                    .then(CommandManager.argument("mode", StringArgumentType.word()).executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                        GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                        long sec = TierTestManager.secondsUntilRotation(ctx.getSource().getServer());
                        player.sendMessage(Text.literal("[" + mode.displayName() + "] На смене: " + String.join(", ", TierTestManager.getActiveTesters(mode)) + " | Запас: " + String.join(", ", TierTestManager.getBackupTesters(mode)) + " (" + sec + " сек)").formatted(Formatting.AQUA));
                        return 1;
                    })))
                .then(CommandManager.literal("rotatetester")
                    .executes(ctx -> {
                        TierTestManager.rotateAllTesters(ctx.getSource().getServer());
                        return 1;
                    })
                    .then(CommandManager.argument("mode", StringArgumentType.word()).executes(ctx -> {
                        GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                        TierTestManager.rotateModeTesters(ctx.getSource().getServer(), mode);
                        return 1;
                    })))
                .then(CommandManager.literal("kit")
                    .then(CommandManager.literal("edit")
                        .then(CommandManager.argument("mode", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                            GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                            KitManager.applyKit(player, mode);
                            player.sendMessage(Text.literal("[Kit Editor] Разложи вещи и напиши /mctiers kit save " + mode.id()).formatted(Formatting.AQUA));
                            return 1;
                        })))
                    .then(CommandManager.literal("save")
                        .then(CommandManager.argument("mode", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                            GameMode mode = GameMode.fromId(StringArgumentType.getString(ctx, "mode"));
                            KitManager.saveFromPlayer(player, mode);
                            player.sendMessage(Text.literal("[Kit Editor] Набор " + mode.displayName() + " сохранён!").formatted(Formatting.GREEN));
                            return 1;
                        }))))
                .then(CommandManager.literal("top").executes(ctx -> {
                    ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                    var top = LeaderboardStore.topPlayers(10);
                    player.sendMessage(Text.literal("=== MC Tiers Leaderboard ===").formatted(Formatting.GOLD));
                    int i = 1;
                    for (var rec : top) {
                        player.sendMessage(Text.literal("#" + i++ + " " + rec.name + " — " + rec.totalPoints + " pts").formatted(Formatting.WHITE));
                    }
                    return 1;
                }))
            );
        });
    }
}
