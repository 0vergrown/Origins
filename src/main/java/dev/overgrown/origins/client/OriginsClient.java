package dev.overgrown.origins.client;

import dev.overgrown.apoli.client.ApoliKeyMappings;
import dev.overgrown.origins.Origins;
import dev.overgrown.origins.badge.CraftingRecipeTooltipData;
import dev.overgrown.origins.client.screen.OriginScreens;
import dev.overgrown.origins.client.screen.RefreshableScreen;
import dev.overgrown.origins.client.tooltip.CraftingRecipeClientTooltip;
import dev.overgrown.origins.item.OriginsItems;
import dev.overgrown.origins.network.OriginsClientNetwork;
import dev.overgrown.origins.network.payload.SwapCycleC2S;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.entity.player.Player;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

public final class OriginsClient implements ClientModInitializer {

    public static KeyMapping viewCurrentOriginKeybind;
    public static KeyMapping swapOriginKeybind;

    @Override
    public void onInitializeClient() {
        OriginsClientNetwork.register();

        dev.overgrown.origins.origin.OriginManager.setClientHolding((player, layerId, originId) -> {
            java.util.UUID uuid = player.getUUID();
            if (originId.equals(OriginsClientState.get(uuid).get(layerId))) return true;
            java.util.List<net.minecraft.resources.ResourceLocation> pool =
                OriginsClientState.getPool(uuid).get(layerId);
            return pool != null && pool.contains(originId);
        });
        dev.overgrown.origins.origin.OriginStrings.setScreenOrigin(() -> {
            Minecraft mc = Minecraft.getInstance();
            return mc.isSameThread() && mc.screen instanceof dev.overgrown.origins.client.screen.OriginDisplayScreen screen ? screen.getCurrentOrigin() : null;
        });
        dev.overgrown.origins.origin.OriginStrings.setClientOrigin((player, layerId) -> OriginsClientState.get(player.getUUID()).get(layerId));

        TooltipComponentCallback.EVENT.register(data ->
            data instanceof CraftingRecipeTooltipData recipeData ? new CraftingRecipeClientTooltip(recipeData) : null);

        ItemProperties.register(OriginsItems.ORB_OF_ORIGIN, Origins.id("season"),
            (stack, level, entity, seed) -> Season.current().modelValue());

        viewCurrentOriginKeybind = new KeyMapping(
            "key.origins.view_origin",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_O,
            "category." + Origins.MOD_ID);
        KeyBindingHelper.registerKeyBinding(viewCurrentOriginKeybind);

        swapOriginKeybind = new KeyMapping(
            "key.origins.swap",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            "category." + Origins.MOD_ID);
        KeyBindingHelper.registerKeyBinding(swapOriginKeybind);

        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (!(entity instanceof Player)) OriginsClientState.forget(entity.getUUID());
        });

        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            while (viewCurrentOriginKeybind.consumeClick()) {
                if (!(Minecraft.getInstance().screen instanceof RefreshableScreen)) {
                    OriginScreens.openView();
                }
            }
            if (client.player != null && ApoliKeyMappings.consumePress(swapOriginKeybind, false)
                && ClientPlayNetworking.canSend(SwapCycleC2S.TYPE)) {
                ClientPlayNetworking.send(new SwapCycleC2S(Screen.hasShiftDown()));
            }
        });
    }
}
