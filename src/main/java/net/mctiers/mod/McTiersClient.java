package net.mctiers.mod;

import net.mctiers.mod.client.gui.TierTestScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class McTiersClient implements ClientModInitializer {
    private static final KeyBinding.Category MCTIERS_CATEGORY =
        KeyBinding.Category.create(Identifier.of("mctiers", "general"));
    private static KeyBinding openMenuKey;

    @Override
    public void onInitializeClient() {
        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.mctiers.open_menu",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_U,
            MCTIERS_CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.wasPressed()) {
                if (client.player != null) {
                    client.setScreen(new TierTestScreen());
                }
            }
        });
    }
}
