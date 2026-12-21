package bons.spaceprogram.worldedit;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.resources.ResourceKey;

/** Codec helpers ported from Lithostitched 1.4.11's LithostitchedCodecs (Copyright (c) 2023 Apollo, MIT: NOTICE.txt). */
final class Codecs {
    private Codecs() {
    }

    /** A holder set under "name" or "names" (Lithostitched's registrySet: either spelling, id, list or #tag). */
    static <T> MapCodec<HolderSet<T>> registrySet(ResourceKey<? extends Registry<T>> registry, String name) {
        Codec<HolderSet<T>> codec = RegistryCodecs.m_206277_(registry);
        return Codec.mapEither(codec.fieldOf(name), codec.fieldOf(name + "s"))
                .xmap(either -> either.map(Function.identity(), Function.identity()), Either::left);
    }

    static <T> Codec<List<T>> singleOrList(Codec<T> codec) {
        return withAlternative(codec.listOf(), codec, List::of);
    }

    static <T, U> Codec<T> withAlternative(Codec<T> primary, Codec<U> alternative, Function<U, T> converter) {
        return Codec.either(primary, alternative).xmap(either -> either.map(v -> v, converter), Either::left);
    }

    /**
     * A type-keyed dispatch over a fixed table (Lithostitched used registries of its own; ours are closed sets). An
     * unknown type is a decode error naming the known ones, never a null codec.
     */
    static <T> Codec<T> dispatch(String key, String what, Map<String, Supplier<Codec<? extends T>>> types, Function<? super T, String> typeOf) {
        Codec<String> ids = Codec.STRING.comapFlatMap(id -> types.containsKey(id) ? DataResult.<String>success(id)
                : DataResult.<String>error(() -> "Unknown " + what + " type " + id + " (known: " + types.keySet() + ")"), id -> id);
        return ids.dispatch(key, typeOf, id -> types.get(id).get());
    }
}
