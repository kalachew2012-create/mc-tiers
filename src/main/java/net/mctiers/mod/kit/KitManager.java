package net.mctiers.mod.kit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.mctiers.mod.model.GameMode;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class KitManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path KIT_DIR = FabricLoader.getInstance().getConfigDir().resolve("mctiers").resolve("kits");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    };

    public record KitSlot(int slot, String itemId, int count, String enchants) {}
    public record KitFile(String mode, List<KitSlot> items) {}

    private KitManager() {}

    public static void ensureDir() {
        try {
            Files.createDirectories(KIT_DIR);
        } catch (IOException ignored) {}
    }

    public static void saveFromPlayer(ServerPlayerEntity player, GameMode mode) {
        ensureDir();
        List<KitSlot> slots = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack st = player.getInventory().getStack(i);
            if (!st.isEmpty()) {
                slots.add(new KitSlot(i, Registries.ITEM.getId(st.getItem()).toString(), st.getCount(), ""));
            }
        }
        ItemStack off = player.getEquippedStack(EquipmentSlot.OFFHAND);
        if (!off.isEmpty()) {
            slots.add(new KitSlot(9, Registries.ITEM.getId(off.getItem()).toString(), off.getCount(), ""));
        }
        for (int a = 0; a < ARMOR_SLOTS.length; a++) {
            ItemStack arm = player.getEquippedStack(ARMOR_SLOTS[a]);
            if (!arm.isEmpty()) {
                slots.add(new KitSlot(10 + a, Registries.ITEM.getId(arm.getItem()).toString(), arm.getCount(), ""));
            }
        }
        Path file = KIT_DIR.resolve(mode.id() + ".json");
        try {
            Files.writeString(file, GSON.toJson(new KitFile(mode.id(), slots)));
        } catch (IOException ignored) {}
    }

    public static void applyKit(ServerPlayerEntity player, GameMode mode) {
        ensureDir();
        player.getInventory().clear();
        player.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        for (EquipmentSlot eq : ARMOR_SLOTS) {
            player.equipStack(eq, ItemStack.EMPTY);
        }
        Path file = KIT_DIR.resolve(mode.id() + ".json");
        if (!Files.exists(file)) return;
        try {
            KitFile data = GSON.fromJson(Files.readString(file), KitFile.class);
            if (data == null || data.items() == null) return;
            for (KitSlot entry : data.items()) {
                Item item = Registries.ITEM.get(Identifier.of(entry.itemId()));
                if (item == Items.AIR) continue;
                ItemStack stack = new ItemStack(item, Math.max(1, entry.count()));
                if (entry.slot() >= 0 && entry.slot() <= 8) {
                    player.getInventory().setStack(entry.slot(), stack);
                } else if (entry.slot() == 9) {
                    player.equipStack(EquipmentSlot.OFFHAND, stack);
                } else if (entry.slot() >= 10 && entry.slot() <= 13) {
                    player.equipStack(ARMOR_SLOTS[entry.slot() - 10], stack);
                }
            }
            player.playerScreenHandler.sendContentUpdates();
        } catch (Exception ignored) {}
    }
}
