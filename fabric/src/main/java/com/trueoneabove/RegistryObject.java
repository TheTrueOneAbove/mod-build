package com.trueoneabove;

import java.util.function.Supplier;
import net.minecraft.resources.Identifier;

/** A registered entry (registered as soon as it is created; kept so the old {@code .get()} calls still read the same). */
public final class RegistryObject<T> implements Supplier<T> {
    private final Identifier id;
    private final T value;

    RegistryObject(Identifier id, T value) { this.id = id; this.value = value; }

    @Override public T get() { return value; }
    public Identifier getId() { return id; }
    public boolean isPresent() { return value != null; }
}
