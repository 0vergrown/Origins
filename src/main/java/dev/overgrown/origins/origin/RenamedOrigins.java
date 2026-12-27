package dev.overgrown.origins.origin;

import com.mojang.serialization.Codec;
import dev.overgrown.apoli.codec.IdCodecs;
import dev.overgrown.origins.Origins;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

public final class RenamedOrigins {
    private static final String OLD_STRIDE = "lavatura";
    private static final String STRIDE = "stride";

    public static final Codec<ResourceLocation> CODEC =
        IdCodecs.ID.xmap(RenamedOrigins::current, Function.identity());

    private RenamedOrigins() {}

    public static ResourceLocation current(ResourceLocation id) {
        String path = id.getPath();
        if (!path.startsWith(OLD_STRIDE) || !id.getNamespace().equals(Origins.MOD_ID)) return id;
        int end = OLD_STRIDE.length();
        if (path.length() != end && path.charAt(end) != '/') return id;
        return Origins.id(STRIDE + path.substring(end));
    }
}
