package com.trueoneabove.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;

/**
 * A small stand-in for Forge's config spec, so the settings read the same as before: a builder with comments and
 * sections, typed values with {@code get()} / {@code set()}, saved as a simple TOML file in the config folder.
 */
public final class ForgeConfigSpec {
    private final List<ConfigValue<?>> values;
    private Path file;

    private ForgeConfigSpec(List<ConfigValue<?>> values) { this.values = values; }

    /** Binds the spec to config/&lt;name&gt; and loads it (writing defaults for anything missing). */
    public synchronized void load(String name) {
        file = FabricLoader.getInstance().getConfigDir().resolve(name);
        Map<String, String> raw = new LinkedHashMap<>();
        if (Files.exists(file)) {
            try {
                String section = "";
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String l = line.trim();
                    if (l.isEmpty() || l.startsWith("#")) continue;
                    if (l.startsWith("[") && l.endsWith("]")) { section = l.substring(1, l.length() - 1).trim(); continue; }
                    int eq = l.indexOf('=');
                    if (eq < 0) continue;
                    String k = l.substring(0, eq).trim(), v = l.substring(eq + 1).trim();
                    raw.put(section.isEmpty() ? k : section + "." + k, v);
                }
            } catch (IOException ignored) {
                // keep the defaults
            }
        }
        for (ConfigValue<?> v : values) {
            String s = raw.get(v.path);
            if (s != null) v.parseInto(unquote(s));
        }
        save();
    }

    private static String unquote(String s) {
        return s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s;
    }

    public synchronized void save() {
        if (file == null) return;
        StringBuilder out = new StringBuilder();
        String section = null;
        for (ConfigValue<?> v : values) {
            if (!v.section.equals(section)) {
                section = v.section;
                if (!section.isEmpty()) out.append('\n').append('[').append(section).append("]\n");
            }
            for (String c : v.comment) out.append("# ").append(c).append('\n');
            Object val = v.get();
            String key = v.path.substring(v.path.lastIndexOf('.') + 1);
            out.append(key).append(" = ").append(val instanceof String || val instanceof Enum<?> ? "\"" + val + "\"" : String.valueOf(val)).append('\n');
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // read-only folder: the values still hold for this session
        }
    }

    public static class ConfigValue<T> {
        final String path, section;
        final String[] comment;
        final T def;
        final Function<String, T> parse;
        ForgeConfigSpec owner;
        volatile T value;

        ConfigValue(String section, String key, String[] comment, T def, Function<String, T> parse) {
            this.section = section;
            this.path = section.isEmpty() ? key : section + "." + key;
            this.comment = comment;
            this.def = def;
            this.value = def;
            this.parse = parse;
        }

        public T get() { return value; }
        public T getDefault() { return def; }

        public void set(T v) {
            value = v;
            if (owner != null) owner.save();
        }

        public void save() { if (owner != null) owner.save(); }

        void parseInto(String s) {
            try {
                T v = parse.apply(s);
                if (v != null) value = clamp(v);
            } catch (RuntimeException ignored) {
                // keep the default
            }
        }

        T clamp(T v) { return v; }
    }

    public static final class BooleanValue extends ConfigValue<Boolean> {
        BooleanValue(String sec, String key, String[] c, boolean def) { super(sec, key, c, def, Boolean::parseBoolean); }
    }

    public static final class IntValue extends ConfigValue<Integer> {
        final int min, max;
        IntValue(String sec, String key, String[] c, int def, int min, int max) {
            super(sec, key, c, def, Integer::parseInt);
            this.min = min; this.max = max;
        }
        @Override Integer clamp(Integer v) { return Math.max(min, Math.min(max, v)); }
    }

    public static final class DoubleValue extends ConfigValue<Double> {
        final double min, max;
        DoubleValue(String sec, String key, String[] c, double def, double min, double max) {
            super(sec, key, c, def, Double::parseDouble);
            this.min = min; this.max = max;
        }
        @Override Double clamp(Double v) { return Math.max(min, Math.min(max, v)); }
    }

    public static final class EnumValue<E extends Enum<E>> extends ConfigValue<E> {
        EnumValue(String sec, String key, String[] c, E def, Class<E> type) { super(sec, key, c, def, s -> Enum.valueOf(type, s)); }
    }

    public static final class Builder {
        private final List<ConfigValue<?>> values = new ArrayList<>();
        private final List<String> sections = new ArrayList<>();
        private String[] comment = new String[0];

        public Builder comment(String... lines) { comment = lines; return this; }
        public Builder push(String name) { sections.add(name); return this; }
        public Builder pop() { if (!sections.isEmpty()) sections.remove(sections.size() - 1); return this; }

        private String section() { return String.join(".", sections); }

        private <V extends ConfigValue<?>> V add(V v) {
            values.add(v);
            comment = new String[0];
            return v;
        }

        public BooleanValue define(String key, boolean def) { return add(new BooleanValue(section(), key, comment, def)); }

        @SuppressWarnings("unchecked")
        public <T> ConfigValue<T> define(String key, T def) {
            if (def instanceof String s) return (ConfigValue<T>) add(new ConfigValue<>(section(), key, comment, s, x -> x));
            throw new IllegalArgumentException("unsupported config type for " + key);
        }

        public IntValue defineInRange(String key, int def, int min, int max) { return add(new IntValue(section(), key, comment, def, min, max)); }

        public DoubleValue defineInRange(String key, double def, double min, double max) {
            return add(new DoubleValue(section(), key, comment, def, min, max));
        }

        public <E extends Enum<E>> EnumValue<E> defineEnum(String key, E def) {
            return add(new EnumValue<>(section(), key, comment, def, def.getDeclaringClass()));
        }

        public ForgeConfigSpec build() {
            ForgeConfigSpec spec = new ForgeConfigSpec(new ArrayList<>(values));
            for (ConfigValue<?> v : values) v.owner = spec;
            return spec;
        }
    }
}
