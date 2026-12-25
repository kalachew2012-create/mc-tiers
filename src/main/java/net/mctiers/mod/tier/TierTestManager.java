package net.mctiers.mod.tier;

import net.mctiers.mod.arena.ArenaGenerator;
import net.mctiers.mod.bot.BotBridge;
import net.mctiers.mod.data.LeaderboardStore;
import net.mctiers.mod.kit.KitManager;
import net.mctiers.mod.model.GameMode;
import net.mctiers.mod.model.TierRank;
import net.mctiers.mod.spawn.SpawnManager;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TierTestManager {
    public enum Phase {
        LT3_QUALIFIER,
        HIGH_LEAGUE_HT2,
        HIGH_LEAGUE_LT1
    }

    public record PendingInvite(GameMode mode, String testerName, UUID testerUuid, long expiresAtTick) {}

    public static class ActiveSession {
        public final UUID playerId;
        public final GameMode mode;
        public final BlockPos arenaCenter;
        public final int slotIndex;
        public Phase phase = Phase.LT3_QUALIFIER;
        public int playerWins = 0;
        public int botWins = 0;
        public int totalHits = 0;
        public final String testerName;
        public final UUID testerUuid;
        public String botName;
        public final boolean isPractice;
        public long fightStartTick = 0L;
        public int lastCountdownSec = 6;

        ActiveSession(UUID playerId, GameMode mode, BlockPos arenaCenter, String testerName) {
            this(playerId, mode, arenaCenter, 0, testerName, null, false, testerName + "_LT3");
        }

        ActiveSession(UUID playerId, GameMode mode, BlockPos arenaCenter, int slotIndex, String testerName, UUID testerUuid, boolean isPractice, String botName) {
            this.playerId = playerId;
            this.mode = mode;
            this.arenaCenter = arenaCenter;
            this.slotIndex = slotIndex;
            this.testerName = testerName;
            this.testerUuid = testerUuid;
            this.isPractice = isPractice;
            this.botName = botName;
        }
    }

    private static final String TESTER_TEAM_NAME = "mctiers_tester";
    private static final Set<UUID> TESTER_MODE_ACTIVE = ConcurrentHashMap.newKeySet();

    // У каждого режима свои основные тестеры (0-1) и своя смена/запас (2-3)
    private static final Map<GameMode, String[]> MODE_TESTER_POOLS = new EnumMap<>(GameMode.class);
    private static final Map<GameMode, Integer> MODE_SHIFT_OFFSETS = new EnumMap<>(GameMode.class);

    static {
        MODE_TESTER_POOLS.put(GameMode.VANILLA, new String[]{"Crystal_Nikita", "Anchor_Vlad", "Totem_Gleb", "Obsidian_Timur"});
        MODE_TESTER_POOLS.put(GameMode.SWORD, new String[]{"Wtap_Denis", "Crit_Roman", "Strafe_Ilya", "Reach_Egor"});
        MODE_TESTER_POOLS.put(GameMode.NETHERITE, new String[]{"Neth_Artyom", "Pot_Maksim", "Buff_Oleg", "Splash_Danil"});
        MODE_TESTER_POOLS.put(GameMode.DIAPOT, new String[]{"Dia_Dima", "Combo_Pasha", "Regen_Stepan", "Speed_Kostya"});
        MODE_TESTER_POOLS.put(GameMode.UHC, new String[]{"UHC_Kirill", "Cobweb_Andrey", "Lava_Fedor", "Gap_Anton"});
        MODE_TESTER_POOLS.put(GameMode.SMP, new String[]{"SMP_Sanya", "Fire_Ruslan", "Pearl_Vanya", "Shield_Misha"});
        MODE_TESTER_POOLS.put(GameMode.OP, new String[]{"OP_Borya", "Ender_Matvey", "Fast_Mark", "Aura_Zhenya"});
        MODE_TESTER_POOLS.put(GameMode.MACE, new String[]{"Mace_Artur", "Wind_Semyon", "Elytra_Lev", "Breach_Yarik"});
        MODE_TESTER_POOLS.put(GameMode.AXE, new String[]{"Axe_Kolya", "Cross_Grisha", "Stun_Slava", "Arrow_Vova"});
        MODE_TESTER_POOLS.put(GameMode.SPEARMACE, new String[]{"Spear_Toma", "Lunge_Nazar", "Burst_Luka", "Smash_Bogdan"});
        for (GameMode m : GameMode.values()) {
            MODE_SHIFT_OFFSETS.put(m, 0);
        }
    }

    private static final long ROTATION_TICKS = 6000L; // 5 минут (300 сек * 20 тиков)
    private static final long BOT_ACTIVITY_TICKS = 2400L; // каждые 2 мин бот проходит тест с тестером
    private static final long INVITE_TIMEOUT_TICKS = 600L; // 30 сек на принятие дуэли
    private static final long DECLINE_COOLDOWN_TICKS = 1200L; // 1 минута кулдаун после отказа
    private static final long COUNTDOWN_TICKS = 100L; // 5 секунд обратного отсчёта перед боем

    private static final String[] SIMULATED_BOTS = {
        "ItzRealMe", "Marlowww", "Swight", "Coldified", "Lurrn",
        "Xarvel", "KairoPvP", "NetherKing", "SpearAce", "MaceRunner",
        "BladeFox", "ShadowCrisp", "FrostByte", "Zentrix", "VortexMC"
    };

    private static long nextRotationTick = -1L;
    private static long nextBotActivityTick = -1L;

    private static final Map<UUID, ActiveSession> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, PendingInvite> PENDING_INVITES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> DECLINE_COOLDOWNS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PENDING_RETURNS = new ConcurrentHashMap<>();
    private static final int RETURN_DELAY_SECONDS = 3;

    private TierTestManager() {}

    public static String[] getActiveTesters(GameMode mode) {
        String[] pool = MODE_TESTER_POOLS.getOrDefault(mode, new String[]{"Tester_1", "Tester_2", "Backup_1", "Backup_2"});
        int off = MODE_SHIFT_OFFSETS.getOrDefault(mode, 0) % pool.length;
        return new String[]{pool[off], pool[(off + 1) % pool.length]};
    }

    public static String[] getBackupTesters(GameMode mode) {
        String[] pool = MODE_TESTER_POOLS.getOrDefault(mode, new String[]{"Tester_1", "Tester_2", "Backup_1", "Backup_2"});
        int off = MODE_SHIFT_OFFSETS.getOrDefault(mode, 0) % pool.length;
        return new String[]{pool[(off + 2) % pool.length], pool[(off + 3) % pool.length]};
    }

    public static String pickTesterForMode(GameMode mode) {
        String[] active = getActiveTesters(mode);
        return active[(int) (Math.abs(System.nanoTime()) % active.length)];
    }

    public static long secondsUntilRotation(MinecraftServer server) {
        if (nextRotationTick < 0) return ROTATION_TICKS / 20L;
        return Math.max(0L, (nextRotationTick - server.getTicks()) / 20L);
    }

    public static void rotateModeTesters(MinecraftServer server, GameMode mode) {
        String[] pool = MODE_TESTER_POOLS.get(mode);
        if (pool == null) return;
        int prevOff = MODE_SHIFT_OFFSETS.getOrDefault(mode, 0);
        String leaving = pool[prevOff % pool.length];
        int nextOff = (prevOff + 1) % pool.length;
        MODE_SHIFT_OFFSETS.put(mode, nextOff);
        String entering = pool[(nextOff + 1) % pool.length];

        server.getPlayerManager().broadcast(
            Text.literal("[" + mode.displayName() + "] ").formatted(Formatting.GOLD)
                .append(Text.literal("Тестер поменялся: " + leaving + " ушёл → заступил " + entering + ".").formatted(Formatting.YELLOW))
                .append(Text.literal(" На смене: " + String.join(", ", getActiveTesters(mode))).formatted(Formatting.GRAY)),
            false
        );
    }

    public static void rotateAllTesters(MinecraftServer server) {
        for (GameMode mode : GameMode.values()) {
            int nextOff = (MODE_SHIFT_OFFSETS.getOrDefault(mode, 0) + 1) % 4;
            MODE_SHIFT_OFFSETS.put(mode, nextOff);
        }
        nextRotationTick = server.getTicks() + ROTATION_TICKS;
        server.getPlayerManager().broadcast(
            Text.literal("[MC Tiers] ").formatted(Formatting.GOLD)
                .append(Text.literal("Плановая смена тестеров во всех 10 режимах!").formatted(Formatting.YELLOW)),
            false
        );
    }

    public static void tick(MinecraftServer server) {
        long now = server.getTicks();

        if (nextRotationTick < 0) {
            nextRotationTick = now + ROTATION_TICKS;
        } else if (now >= nextRotationTick) {
            rotateAllTesters(server);
        }

        if (nextBotActivityTick < 0) {
            nextBotActivityTick = now + BOT_ACTIVITY_TICKS;
        } else if (now >= nextBotActivityTick) {
            nextBotActivityTick = now + BOT_ACTIVITY_TICKS;
            runBackgroundBotTest(server);
        }

        if (!DECLINE_COOLDOWNS.isEmpty()) {
            DECLINE_COOLDOWNS.entrySet().removeIf(entry -> now >= entry.getValue());
        }

        if (!PENDING_INVITES.isEmpty()) {
            var inviteIt = PENDING_INVITES.entrySet().iterator();
            while (inviteIt.hasNext()) {
                var entry = inviteIt.next();
                if (now >= entry.getValue().expiresAtTick()) {
                    ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
                    if (player != null) {
                        player.sendMessage(Text.literal("[" + entry.getValue().testerName() + "] Время ожидания дуэли истекло.").formatted(Formatting.RED));
                    }
                    inviteIt.remove();
                }
            }
        }

        if (!SESSIONS.isEmpty()) {
            for (ActiveSession s : SESSIONS.values()) {
                if (s.lastCountdownSec <= 0) continue;
                ServerPlayerEntity p = server.getPlayerManager().getPlayer(s.playerId);
                ServerPlayerEntity testerP = s.testerUuid != null ? server.getPlayerManager().getPlayer(s.testerUuid) : null;
                if (now < s.fightStartTick) {
                    int secLeft = (int) Math.ceil((s.fightStartTick - now) / 20.0);
                    if (secLeft < s.lastCountdownSec && secLeft > 0) {
                        s.lastCountdownSec = secLeft;
                        Text msg = Text.literal("[MC Tiers] ").formatted(Formatting.GOLD)
                            .append(Text.literal("Старт через " + secLeft + "...").formatted(Formatting.YELLOW));
                        if (p != null) p.sendMessage(msg, true);
                        if (testerP != null) testerP.sendMessage(msg, true);
                    }
                } else {
                    s.lastCountdownSec = 0;
                    Text startMsg = Text.literal("[MC Tiers] ").formatted(Formatting.GOLD)
                        .append(Text.literal("НАЧАЛИ! Бой открыт.").formatted(Formatting.GREEN));
                    if (p != null) p.sendMessage(startMsg, false);
                    if (testerP != null) testerP.sendMessage(startMsg, false);
                }
            }
        }

        if (PENDING_RETURNS.isEmpty()) return;
        var it = PENDING_RETURNS.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (now >= entry.getValue()) {
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
                if (player != null) {
                    clearPlayerGear(player);
                    SpawnManager.teleportToSpawn(player);
                }
                it.remove();
            }
        }
    }

    public static void clearPlayerGear(ServerPlayerEntity player) {
        if (player == null) return;
        player.getInventory().clear();
        player.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        player.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.equipStack(EquipmentSlot.LEGS, ItemStack.EMPTY);
        player.equipStack(EquipmentSlot.FEET, ItemStack.EMPTY);
        player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
        player.clearStatusEffects();
        player.extinguish();
        player.setHealth(player.getMaxHealth());
        player.getHungerManager().setFoodLevel(20);
        player.playerScreenHandler.sendContentUpdates();
    }

    private static void cleanupAfterFight(ServerWorld world, ActiveSession session, ServerPlayerEntity player, ServerPlayerEntity tester) {
        if (player != null) clearPlayerGear(player);
        if (tester != null) clearPlayerGear(tester);
        if (world != null && session != null) {
            ArenaGenerator.clearArenaEntities(world, session.arenaCenter, session.mode);
            ArenaGenerator.resetArena(world, session.mode, session.slotIndex);
        }
    }

    public static boolean isInTesterMode(ServerPlayerEntity player) {
        return player != null && TESTER_MODE_ACTIVE.contains(player.getUuid());
    }

    public static void setTesterMode(ServerPlayerEntity player, boolean active) {
        if (player == null) return;
        MinecraftServer server = player.getServer();
        if (server == null) return;
        if (active) {
            boolean eligible = false;
            String nick = player.getName().getString();
            for (GameMode m : GameMode.values()) {
                if (isPlayerTesterFor(nick, m)) {
                    eligible = true;
                    break;
                }
            }
            if (!eligible) {
                player.sendMessage(Text.literal("[Режим тестера] Нужен минимум LT3 в любом режиме!").formatted(Formatting.RED));
                return;
            }
            TESTER_MODE_ACTIVE.add(player.getUuid());
            updateTesterTeam(server, player, true);
            player.sendMessage(Text.literal("[Tester] Режим тестера включён — зелёный значок Tester появился возле ника.").formatted(Formatting.GREEN));
        } else {
            boolean had = TESTER_MODE_ACTIVE.remove(player.getUuid());
            updateTesterTeam(server, player, false);
            if (had) {
                player.sendMessage(Text.literal("[MC Tiers] Режим тестера выключен — значок Tester скрыт.").formatted(Formatting.GRAY));
            }
        }
    }

    public static void onDisconnect(ServerPlayerEntity player) {
        if (player == null) return;
        MinecraftServer server = player.getServer();
        TESTER_MODE_ACTIVE.remove(player.getUuid());
        if (server != null) updateTesterTeam(server, player, false);
        ActiveSession s = SESSIONS.remove(player.getUuid());
        if (s != null) {
            clearPlayerGear(player);
            ArenaGenerator.resetArena(player.getServerWorld(), s.mode, s.slotIndex);
        }
    }

    private static void updateTesterTeam(MinecraftServer server, ServerPlayerEntity player, boolean add) {
        Scoreboard sb = server.getScoreboard();
        Team team = sb.getTeam(TESTER_TEAM_NAME);
        if (team == null) {
            team = sb.addTeam(TESTER_TEAM_NAME);
            team.setPrefix(Text.literal("[Tester] ").formatted(Formatting.GREEN, Formatting.BOLD));
        }
        String name = player.getName().getString();
        if (add) {
            sb.addScoreHolderToTeam(name, team);
        } else if (sb.getScoreHolderTeam(name) == team) {
            sb.removeScoreHolderFromTeam(name, team);
        }
    }

    public static void sendDuelInvite(ServerPlayerEntity player, GameMode mode) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        // Если игрок начинает проходить тир-тест — автоматически убираем зелёный значок Tester
        setTesterMode(player, false);

        long now = server.getTicks();
        Long cooldownUntil = DECLINE_COOLDOWNS.get(player.getUuid());
        if (cooldownUntil != null && now < cooldownUntil) {
            long secLeft = Math.max(1L, (cooldownUntil - now) / 20L);
            player.sendMessage(Text.literal("[MC Tiers] Кулдаун после отказа от дуэли: осталось " + secLeft + " сек.").formatted(Formatting.RED));
            return;
        }

        if (SESSIONS.containsKey(player.getUuid())) {
            player.sendMessage(Text.literal("[MC Tiers] Ты уже проходишь тир-тест.").formatted(Formatting.RED));
            return;
        }

        String testerName = pickTesterForMode(mode);
        long expiresAt = now + INVITE_TIMEOUT_TICKS;
        PENDING_INVITES.put(player.getUuid(), new PendingInvite(mode, testerName, null, expiresAt));

        Text acceptBtn = Text.literal("[Принять дуэль]")
            .setStyle(Style.EMPTY.withColor(Formatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/mctiers accept")));
        Text declineBtn = Text.literal("[Отклонить]")
            .setStyle(Style.EMPTY.withColor(Formatting.RED).withBold(true).withClickEvent(new ClickEvent.RunCommand("/mctiers decline")));

        player.sendMessage(
            Text.literal("[" + testerName + "] ").formatted(Formatting.AQUA)
                .append(Text.literal("Вызываю тебя на дуэль: " + mode.displayName() + " (" + mode.rounds() + " раунд.).").formatted(Formatting.WHITE))
        );
        player.sendMessage(
            Text.empty()
                .append(acceptBtn)
                .append(Text.literal("   "))
                .append(declineBtn)
                .append(Text.literal(" (отказ = кулдаун 1 мин)").formatted(Formatting.DARK_GRAY))
        );
    }

    public static boolean isPlayerTesterFor(String playerName, GameMode mode) {
        TierRank rank = LeaderboardStore.getTier(playerName, mode);
        return rank != null && rank.isTesterEligible();
    }

    public static boolean isHighTesterFor(String playerName, GameMode mode) {
        TierRank rank = LeaderboardStore.getTier(playerName, mode);
        return rank != null && rank.isHighTesterEligible();
    }

    private static String formatNickWithBestTier(String playerName) {
        TierRank best = LeaderboardStore.getBestTier(playerName);
        return best != null ? playerName + " [" + best.code() + "]" : playerName;
    }

    private static void runBackgroundBotTest(MinecraftServer server) {
        if (server.getPlayerManager().getPlayerList().isEmpty()) return;
        GameMode[] modes = GameMode.values();
        GameMode mode = modes[(int) (Math.abs(System.nanoTime()) % modes.length)];
        String bot = SIMULATED_BOTS[(int) (Math.abs(System.nanoTime() >> 5) % SIMULATED_BOTS.length)];
        String tester = pickTesterForMode(mode);
        TierRank cur = LeaderboardStore.getTier(bot, mode);
        TierRank[] order = TierRank.values();
        TierRank next;
        if (cur != null && cur.ordinal() > 0) {
            next = order[cur.ordinal() - 1];
        } else if (cur == null) {
            int idx = 5 + (int) (Math.abs(System.nanoTime() >> 9) % 5); // LT5..LT3
            next = order[Math.min(order.length - 1, idx)];
        } else {
            next = cur;
        }
        LeaderboardStore.recordTier(bot, mode, next);
        server.getPlayerManager().broadcast(
            Text.literal("[Активность] ").formatted(Formatting.DARK_AQUA)
                .append(Text.literal(formatNickWithBestTier(bot)).formatted(Formatting.WHITE))
                .append(Text.literal(" → " + mode.displayName() + " ").formatted(Formatting.GRAY))
                .append(Text.literal("[" + next.code() + "]").formatted(Formatting.GREEN))
                .append(Text.literal(" (тестер: " + tester + ")").formatted(Formatting.DARK_GRAY)),
            false
        );
    }

    public static void sendVerdictChoices(ServerPlayerEntity tester, ServerPlayerEntity target, GameMode mode) {
        String testerName = tester.getName().getString();
        if (!isPlayerTesterFor(testerName, mode)) {
            tester.sendMessage(Text.literal("[Режим тестера] Доступен с LT3+ по режиму " + mode.displayName() + ".").formatted(Formatting.RED));
            return;
        }
        boolean isHigh = isHighTesterFor(testerName, mode);
        TierRank[] choices = isHigh
            ? new TierRank[]{TierRank.LT3, TierRank.HT3, TierRank.LT2, TierRank.HT2, TierRank.LT1, TierRank.HT1}
            : new TierRank[]{TierRank.LT5, TierRank.HT5, TierRank.LT4, TierRank.HT4, TierRank.LT3};

        String targetName = target.getName().getString();
        tester.sendMessage(
            Text.literal(isHigh ? "[Тестер LT1+] " : "[Тестер LT3+] ").formatted(isHigh ? Formatting.GOLD : Formatting.AQUA)
                .append(Text.literal("Выбери тир для " + formatNickWithBestTier(targetName) + " (" + mode.displayName() + "):").formatted(Formatting.WHITE))
        );

        net.minecraft.text.MutableText row = Text.empty();
        for (int i = 0; i < choices.length; i++) {
            TierRank r = choices[i];
            if (i > 0) row.append(Text.literal(" "));
            row.append(
                Text.literal("[" + r.code() + "]")
                    .setStyle(Style.EMPTY
                        .withColor(r.colorHex())
                        .withBold(true)
                        .withClickEvent(new ClickEvent.RunCommand("/mctiers setrank " + targetName + " " + mode.id() + " " + r.code())))
            );
        }
        tester.sendMessage(row);
    }

    public static void setRankByTester(ServerPlayerEntity tester, ServerPlayerEntity target, GameMode mode, TierRank rank) {
        String testerName = tester.getName().getString();
        if (!isPlayerTesterFor(testerName, mode)) {
            tester.sendMessage(Text.literal("[Режим тестера] Нет прав выдавать тир в режиме " + mode.displayName() + ".").formatted(Formatting.RED));
            return;
        }
        boolean isHighRank = rank.ordinal() <= TierRank.HT3.ordinal();
        if (isHighRank && !isHighTesterFor(testerName, mode)) {
            tester.sendMessage(Text.literal("[Режим тестера] Тиры HT3–HT1 может выдавать только тестер LT1+.").formatted(Formatting.RED));
            return;
        }
        String targetName = target.getName().getString();
        LeaderboardStore.PlayerRecord rec = LeaderboardStore.recordTier(targetName, mode, rank);
        MinecraftServer server = tester.getServer();
        if (server != null) {
            server.getPlayerManager().broadcast(
                Text.literal("[Активность] ").formatted(Formatting.DARK_AQUA)
                    .append(Text.literal(formatNickWithBestTier(targetName)).formatted(Formatting.WHITE))
                    .append(Text.literal(" получил ").formatted(Formatting.GRAY))
                    .append(Text.literal(mode.displayName() + " [" + rank.code() + "]").formatted(Formatting.GOLD))
                    .append(Text.literal(" от тестера " + testerName + " (" + rec.totalPoints + " pts)").formatted(Formatting.DARK_GRAY)),
                false
            );
        }
    }

    public static void invitePlayerAsTester(ServerPlayerEntity tester, ServerPlayerEntity target, GameMode mode) {
        MinecraftServer server = tester.getServer();
        if (server == null) return;

        String testerName = tester.getName().getString();
        if (!isPlayerTesterFor(testerName, mode)) {
            tester.sendMessage(Text.literal("[Режим тестера] Доступен с тира LT3 или выше по режиму " + mode.displayName() + ".").formatted(Formatting.RED));
            return;
        }
        if (tester.getUuid().equals(target.getUuid())) {
            tester.sendMessage(Text.literal("[Режим тестера] Нельзя вызвать самого себя.").formatted(Formatting.RED));
            return;
        }
        if (SESSIONS.containsKey(target.getUuid())) {
            tester.sendMessage(Text.literal("[Режим тестера] Игрок уже на арене.").formatted(Formatting.RED));
            return;
        }

        long expiresAt = server.getTicks() + INVITE_TIMEOUT_TICKS;
        PENDING_INVITES.put(target.getUuid(), new PendingInvite(mode, testerName, tester.getUuid(), expiresAt));

        Text acceptBtn = Text.literal("[Принять дуэль]")
            .setStyle(Style.EMPTY.withColor(Formatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/mctiers accept")));
        Text declineBtn = Text.literal("[Отклонить]")
            .setStyle(Style.EMPTY.withColor(Formatting.RED).withBold(true).withClickEvent(new ClickEvent.RunCommand("/mctiers decline")));

        target.sendMessage(
            Text.literal("[Тестер " + testerName + "] ").formatted(Formatting.GOLD)
                .append(Text.literal("Вызывает тебя на тир-тест: " + mode.displayName() + " (" + mode.rounds() + " раунд.).").formatted(Formatting.WHITE))
        );
        target.sendMessage(
            Text.empty()
                .append(acceptBtn)
                .append(Text.literal("   "))
                .append(declineBtn)
                .append(Text.literal(" (отказ = кулдаун 1 мин)").formatted(Formatting.DARK_GRAY))
        );
        tester.sendMessage(Text.literal("[Режим тестера] Дуэль отправлена игроку " + target.getName().getString() + " (" + mode.displayName() + ").").formatted(Formatting.GREEN));
    }

    public static void acceptDuel(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        PendingInvite invite = PENDING_INVITES.remove(player.getUuid());
        if (invite == null || server.getTicks() >= invite.expiresAtTick()) {
            player.sendMessage(Text.literal("[MC Tiers] Нет активного приглашения на дуэль.").formatted(Formatting.RED));
            return;
        }

        startTest(player, invite.mode(), invite.testerName(), invite.testerUuid());
    }

    public static void declineDuel(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        PendingInvite invite = PENDING_INVITES.remove(player.getUuid());
        if (invite == null) {
            player.sendMessage(Text.literal("[MC Tiers] Нет активного приглашения для отклонения.").formatted(Formatting.GRAY));
            return;
        }
        if (server != null) {
            DECLINE_COOLDOWNS.put(player.getUuid(), server.getTicks() + DECLINE_COOLDOWN_TICKS);
            if (invite.testerUuid() != null) {
                ServerPlayerEntity tester = server.getPlayerManager().getPlayer(invite.testerUuid());
                if (tester != null) {
                    tester.sendMessage(Text.literal("[Режим тестера] " + player.getName().getString() + " отклонил дуэль.").formatted(Formatting.RED));
                }
            }
        }
        player.sendMessage(Text.literal("[" + invite.testerName() + "] Дуэль по режиму " + invite.mode().displayName() + " отклонена. Кулдаун: 1:00.").formatted(Formatting.RED));
    }

    public static void startTest(ServerPlayerEntity player, GameMode mode) {
        startTest(player, mode, pickTesterForMode(mode), null);
    }

    public static void startTest(ServerPlayerEntity player, GameMode mode, String testerName) {
        startTest(player, mode, testerName, null);
    }

    public static void startTest(ServerPlayerEntity player, GameMode mode, String testerName, UUID testerUuid) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        // Выход из режима тестера при старте своего тир-теста
        setTesterMode(player, false);

        ActiveSession prev = SESSIONS.remove(player.getUuid());
        if (prev != null && prev.testerUuid == null) {
            BotBridge.despawnBot(server, prev.botName);
        }

        ServerWorld world = player.getServerWorld();
        int slot = Math.abs(player.getUuid().hashCode()) % 8;
        BlockPos center = ArenaGenerator.generate(world, mode, slot);

        ActiveSession session = new ActiveSession(player.getUuid(), mode, center, slot, testerName, testerUuid, false, testerName + "_LT3");
        session.fightStartTick = server.getTicks() + COUNTDOWN_TICKS;
        session.lastCountdownSec = 6;
        SESSIONS.put(player.getUuid(), session);

        clearPlayerGear(player);
        player.teleport(world, center.getX() - 10.5, center.getY(), center.getZ() + 0.5, java.util.Set.of(), -90f, 0f, false);
        KitManager.applyKit(player, mode);

        ServerPlayerEntity testerPlayer = testerUuid != null ? server.getPlayerManager().getPlayer(testerUuid) : null;
        if (testerPlayer != null) {
            setTesterMode(testerPlayer, true);
            clearPlayerGear(testerPlayer);
            testerPlayer.teleport(world, center.getX() + 10.5, center.getY(), center.getZ() + 0.5, java.util.Set.of(), 90f, 0f, false);
            KitManager.applyKit(testerPlayer, mode);
            testerPlayer.sendMessage(Text.literal("[Tester] ").formatted(Formatting.GREEN)
                .append(Text.literal(player.getName().getString() + " принял дуэль! Арена " + mode.displayName() + " (" + mode.width() + "×" + mode.length() + "). Приготовьтесь: 5 сек...").formatted(Formatting.WHITE)));
            player.sendMessage(Text.literal("[MC Tiers] ").formatted(Formatting.GOLD)
                .append(Text.literal("Дуэль принята! Арена " + mode.displayName() + " (" + mode.width() + "×" + mode.length() + ") · ").formatted(Formatting.WHITE))
                .append(Text.literal("[Tester] ").formatted(Formatting.GREEN))
                .append(Text.literal(testerName + ". Приготовьтесь: 5 сек...").formatted(Formatting.WHITE)));
        } else {
            BlockPos botPos = center.add(10, 0, 0);
            String engine = BotBridge.spawnBot(server, session.botName, mode, TierRank.LT3, botPos);
            player.sendMessage(Text.literal("[MC Tiers] ").formatted(Formatting.GOLD)
                .append(Text.literal("Дуэль принята! Арена " + mode.displayName() + " (" + mode.width() + "×" + mode.length() + ", " + mode.rounds() + " раундов) · ").formatted(Formatting.WHITE))
                .append(Text.literal("[Tester] ").formatted(Formatting.GREEN))
                .append(Text.literal(testerName + " [LT3] (" + engine + "). Старт через 5 сек!").formatted(Formatting.WHITE)));
        }
    }

    public static void startPracticeDuel(ServerPlayerEntity player, GameMode mode, TierRank botRank) {
        MinecraftServer server = player.getServer();
        if (server == null) return;

        setTesterMode(player, false);
        PENDING_INVITES.remove(player.getUuid());
        ActiveSession prev = SESSIONS.remove(player.getUuid());
        if (prev != null && prev.testerUuid == null) {
            BotBridge.despawnBot(server, prev.botName);
        }

        ServerWorld world = player.getServerWorld();
        int slot = Math.abs((player.getUuid().hashCode() + 3)) % 8;
        BlockPos center = ArenaGenerator.generate(world, mode, slot);

        String botName = "Practice_" + botRank.code();
        ActiveSession session = new ActiveSession(player.getUuid(), mode, center, slot, botName, null, true, botName);
        session.fightStartTick = server.getTicks() + COUNTDOWN_TICKS;
        session.lastCountdownSec = 6;
        SESSIONS.put(player.getUuid(), session);

        clearPlayerGear(player);
        player.teleport(world, center.getX() - 10.5, center.getY(), center.getZ() + 0.5, java.util.Set.of(), -90f, 0f, false);
        KitManager.applyKit(player, mode);

        String engine = BotBridge.spawnBot(server, botName, mode, botRank, center.add(10, 0, 0));
        player.sendMessage(Text.literal("[" + botName + "] ").formatted(Formatting.GREEN)
            .append(Text.literal("Принял дуэль на " + mode.displayName() + " (" + mode.width() + "×" + mode.length() + ", " + engine + ")! Старт через 5 секунд. Тир и очки не меняются.").formatted(Formatting.WHITE)));
    }

    public static void reportRound(ServerPlayerEntity player, boolean playerWon, int hitsLanded, double damageRatio) {
        ActiveSession session = SESSIONS.get(player.getUuid());
        if (session == null) return;
        MinecraftServer server = player.getServer();
        if (server == null) return;
        if (server.getTicks() < session.fightStartTick) return;

        session.totalHits += Math.max(0, hitsLanded);
        if (playerWon) session.playerWins++;
        else session.botWins++;

        ServerWorld world = player.getServerWorld();
        ServerPlayerEntity testerRef = session.testerUuid != null ? server.getPlayerManager().getPlayer(session.testerUuid) : null;

        if (session.isPractice) {
            SESSIONS.remove(player.getUuid());
            BotBridge.despawnBot(server, session.botName);
            cleanupAfterFight(world, session, player, null);
            player.sendMessage(
                Text.literal("[Дуэль] ").formatted(Formatting.AQUA)
                    .append(Text.literal((playerWon ? "Победа!" : "Поражение.") + " Режим: " + session.mode.displayName() + " · Вещи очищены, арена восстановлена.").formatted(playerWon ? Formatting.GREEN : Formatting.RED))
            );
            PENDING_RETURNS.put(player.getUuid(), server.getTicks() + (RETURN_DELAY_SECONDS * 20L));
            return;
        }

        int roundsTotal = session.mode.rounds();
        int roundsPlayed = session.playerWins + session.botWins;

        if (roundsPlayed < roundsTotal) {
            // Очищаем выпавшие вещи и восстанавливаем арену между раундами
            cleanupAfterFight(world, session, player, testerRef);
            KitManager.applyKit(player, session.mode);
            if (testerRef != null) KitManager.applyKit(testerRef, session.mode);
            player.sendMessage(Text.literal("[" + session.botName + "] Раунд " + roundsPlayed + "/" + roundsTotal + " · Счёт " + session.playerWins + ":" + session.botWins + " · Арена восстановлена, вещи очищены.").formatted(Formatting.GRAY));
            return;
        }

        // Если дуэль проводил игрок-тестер — очищаем арену/вещи и отправляем кликабельные кнопки тира в чат
        if (session.testerUuid != null) {
            SESSIONS.remove(player.getUuid());
            cleanupAfterFight(world, session, player, testerRef);
            if (testerRef != null) {
                sendVerdictChoices(testerRef, player, session.mode);
                PENDING_RETURNS.put(testerRef.getUuid(), server.getTicks() + (RETURN_DELAY_SECONDS * 20L));
            }
            player.sendMessage(Text.literal("[MC Tiers] Бой окончен! Вещи очищены, арена восстановлена. Ожидай оценку от тестера " + session.testerName + ".").formatted(Formatting.YELLOW));
            PENDING_RETURNS.put(player.getUuid(), server.getTicks() + (RETURN_DELAY_SECONDS * 20L));
            return;
        }

        int halfRounds = Math.max(1, roundsTotal / 2);
        boolean wonSeries = session.playerWins > session.botWins;
        boolean wonHalf = session.playerWins >= halfRounds;
        boolean almostWon = wonHalf && damageRatio >= 0.52;

        if (session.phase == Phase.LT3_QUALIFIER) {
            if (wonSeries) {
                // Победа над LT3 -> присваиваем LT3 и запускаем Высшую лигу против LT1!
                LeaderboardStore.recordTier(player.getName().getString(), session.mode, TierRank.LT3);
                String oldBot = session.botName;
                session.phase = Phase.HIGH_LEAGUE_LT1;
                session.playerWins = 0;
                session.botWins = 0;
                session.totalHits = 0;
                session.botName = session.testerName + "_LT1";
                session.fightStartTick = server.getTicks() + COUNTDOWN_TICKS;
                session.lastCountdownSec = 6;
                if (session.testerUuid == null) {
                    BotBridge.despawnBot(server, oldBot);
                }
                cleanupAfterFight(world, session, player, null);
                if (session.testerUuid == null) {
                    BotBridge.spawnBot(server, session.botName, session.mode, TierRank.LT1, session.arenaCenter.add(10, 0, 0));
                }
                KitManager.applyKit(player, session.mode);

                player.sendMessage(Text.literal("[Высшая лига] ").formatted(Formatting.AQUA)
                    .append(Text.literal("Победа над LT3! Тир LT3 закреплён (Режим тестера открыт!). Вещи очищены, арена восстановлена. Финал (" + roundsTotal + " раунд.) против LT1 — старт через 5 сек!").formatted(Formatting.WHITE)));
                return;
            }
            TierRank rank;
            if (session.totalHits <= 5) {
                rank = TierRank.LT5;
            } else if (!wonHalf) {
                rank = TierRank.HT5;
            } else if (almostWon) {
                rank = TierRank.HT4;
            } else {
                rank = TierRank.LT4;
            }
            finishTest(player, session, rank);
        } else {
            TierRank rank;
            if (wonSeries) {
                rank = session.botWins == 0 ? TierRank.HT1 : TierRank.LT1;
            } else if (session.totalHits <= 5) {
                rank = TierRank.LT3;
            } else if (!wonHalf) {
                rank = TierRank.HT3;
            } else if (almostWon) {
                rank = TierRank.HT2;
            } else {
                rank = TierRank.LT2;
            }
            finishTest(player, session, rank);
        }
    }

    private static void finishTest(ServerPlayerEntity player, ActiveSession session, TierRank rank) {
        MinecraftServer server = player.getServer();
        SESSIONS.remove(player.getUuid());
        if (server != null) {
            BotBridge.despawnBot(server, session.botName);
        }
        cleanupAfterFight(player.getServerWorld(), session, player, null);

        LeaderboardStore.PlayerRecord rec = LeaderboardStore.recordTier(player.getName().getString(), session.mode, rank);

        String chatLine = String.format(
            "[%s] Тест завершён! Режим: %s · Твой тир: %s (+%d pts) · Всего: %d pts (%s)",
            session.botName,
            session.mode.displayName(),
            rank.code(),
            rank.points(),
            rec.totalPoints,
            TierRank.getTitle(rec.totalPoints)
        );

        player.sendMessage(Text.literal(chatLine).formatted(Formatting.GOLD));
        if (server != null) server.getPlayerManager().broadcast(Text.literal("[Активность] ").formatted(Formatting.DARK_AQUA).append(Text.literal(formatNickWithBestTier(player.getName().getString()) + " → " + session.mode.displayName() + " [" + rank.code() + "]").formatted(Formatting.YELLOW)), false);

        player.sendMessage(Text.literal("Возврат на спавн через " + RETURN_DELAY_SECONDS + " сек...").formatted(Formatting.GRAY));
        if (server != null) {
            PENDING_RETURNS.put(player.getUuid(), server.getTicks() + (RETURN_DELAY_SECONDS * 20L));
        }
    }
}
