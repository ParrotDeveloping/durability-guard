package com.yukasu.duraguard;

import com.mojang.blaze3d.platform.InputConstants;
import com.yukasu.duraguard.gui.GuardScreen;
import com.yukasu.duraguard.gui.Hud;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DuraGuardClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("duraguard");

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("duraguard", "main"));
    public static final KeyMapping MENU = key("menu", InputConstants.KEY_U);
    public static final KeyMapping TOGGLE = key("toggle", InputConstants.KEY_I);
    /** Basılı tutulduğu sürece hiçbir şey engellenmez. */
    public static final KeyMapping BYPASS = key("bypass", InputConstants.KEY_X);

    private static KeyMapping key(String name, int code) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.duraguard." + name, code, CATEGORY));
    }

    @Override
    public void onInitializeClient() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("duraguard", "hud"), Hud::render);
        ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> Guard.stopAttackKey(mc, player));
        ClientTickEvents.END_CLIENT_TICK.register(DuraGuardClient::tick);
    }

    private static void tick(Minecraft mc) {
        while (MENU.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new GuardScreen());
        while (TOGGLE.consumeClick()) {
            Config cfg = Config.get();
            cfg.enabled = !cfg.enabled;
            cfg.save();
            Hud.toggled(cfg.enabled);
        }
        Guard.tick(mc);
    }
}
