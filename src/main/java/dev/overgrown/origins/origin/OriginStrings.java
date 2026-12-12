package dev.overgrown.origins.origin;

import dev.overgrown.apoli.strings.StrFill;
import dev.overgrown.apoli.strings.StrFunctions;
import dev.overgrown.apoli.strings.StrVars;
import dev.overgrown.apoli.strings.StringExpression;
import dev.overgrown.origins.component.PlayerOriginsAttachment;
import dev.overgrown.origins.component.PlayerOriginsImpl;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;
import java.util.function.Supplier;

public final class OriginStrings {
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);
    private static Supplier<@Nullable Origin> screenOrigin = () -> null;
    private static BiFunction<Player, ResourceLocation, @Nullable ResourceLocation> clientOrigin = (player, layer) -> null;

    private OriginStrings() {}

    public static void setScreenOrigin(Supplier<@Nullable Origin> origin) {
        screenOrigin = origin;
    }

    public static void setClientOrigin(BiFunction<Player, ResourceLocation, @Nullable ResourceLocation> lookup) {
        clientOrigin = lookup;
    }

    public static void register() {
        StrVars.register("screen_power_names", (e, l) -> {
            Origin shown = screenOrigin.get();
            return shown != null ? StrVars.powerNames(shown.powers(), false, e) : StrVars.powerNames(e, l);
        });
        StrFunctions.register("origin", 1, 1, (a, e, l) -> {
            ResourceLocation origin = origin(e, StrFunctions.text(a, 0, e, l));
            return origin == null ? "" : origin.toString();
        });
        StrFunctions.register("origin_name", 1, 1, (a, e, l) -> {
            ResourceLocation id = origin(e, StrFunctions.text(a, 0, e, l));
            Origin origin = id == null ? null : OriginRegistry.get(id);
            if (origin == null) return "";
            int[] depth = DEPTH.get();
            if (depth[0] > 0) return origin.rawName();
            depth[0]++;
            try {
                return StrFill.component(origin.rawName(), e);
            } finally {
                depth[0]--;
            }
        });
    }

    public static Component shown(Component text) {
        if (text.getContents() instanceof TranslatableContents key) {
            String raw = Language.getInstance().getOrDefault(key.getKey(), key.getFallback() == null ? key.getKey() : key.getFallback());
            if (StringExpression.hasTemplate(raw)) {
                String filled = StrFill.viewer(Component.literal(raw)).getString();
                return Component.translatableWithFallback(filled, filled, key.getArgs()).setStyle(text.getStyle());
            }
        }
        return StrFill.viewer(text);
    }

    private static @Nullable ResourceLocation origin(@Nullable Entity entity, String layer) {
        if (!(entity instanceof Player player)) return null;
        ResourceLocation layerId = ResourceLocation.tryParse(layer);
        if (layerId == null) return null;
        ResourceLocation origin;
        if (player.level().isClientSide()) {
            origin = clientOrigin.apply(player, layerId);
        } else {
            PlayerOriginsImpl origins = PlayerOriginsAttachment.get(player);
            if (origins == null || !origins.hasOrigin(layerId)) return null;
            origin = origins.getOrigin(layerId);
        }
        return origin == null || origin.equals(OriginRegistry.EMPTY_ID) ? null : origin;
    }
}
