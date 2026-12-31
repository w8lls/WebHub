package dev.svvagga.webhub.config.annoconfg;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import dev.svvagga.webhub.config.annoconfg.annotation.format.*;
import dev.svvagga.webhub.config.annoconfg.annotation.value.Default;
import dev.svvagga.webhub.config.annoconfg.annotation.value.DoubleRange;
import dev.svvagga.webhub.config.annoconfg.annotation.value.IntRange;
import dev.svvagga.webhub.config.annoconfg.annotation.value.LongRange;

import dev.svvagga.webhub.config.annoconfg.util.EnumType;
import dev.svvagga.webhub.utilities.Log;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fabric port of the AnnoConfg config library. It keeps the original annotation API
 * but persists values as JSON (ForgeConfigSpec / TOML is not available on Fabric).
 */
public class AnnoCFG {
        private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

        private final Map<String, ConfigEntry> handles = new LinkedHashMap<>();
        private final Map<String, Object> defaults = new LinkedHashMap<>();
        private final Map<String, String> comments = new LinkedHashMap<>();
        private final Class<?> clazz;
        private final Method postInit;
        private final Path configFile;

        public AnnoCFG(Class<?> clazz) {
                this.clazz = clazz;
                setup("", clazz);

                Method m = null;
                try {
                        m = clazz.getDeclaredMethod("postLoad");
                } catch (Throwable ignored) {
                }
                postInit = m;

                String fileName = "webhub_common.json";
                Config configDescriptor = clazz.getAnnotation(Config.class);
                if (configDescriptor != null) {
                        String pth = configDescriptor.path();
                        if (!pth.isEmpty()) pth = pth + "/";
                        fileName = pth + "webhub_" + configDescriptor.type().name().toLowerCase() + ".json";
                }

                configFile = FabricLoader.getInstance().getConfigDir().resolve(fileName);
                dev.svvagga.webhub.LegacyData.config(configFile);
                load();
        }

        private void setup(String dir, Class<?> cls) {
                if (dir.startsWith(".")) dir = dir.substring(1);

                for (Field field : cls.getFields()) {
                        Skip skip = field.getAnnotation(Skip.class);
                        if (skip != null) continue;

                        Name name = field.getAnnotation(Name.class);
                        String nameStr = field.getName();
                        if (name != null) nameStr = name.value();

                        String key = dir.isEmpty() ? nameStr : dir + "." + nameStr;

                        Comment comment = field.getAnnotation(Comment.class);
                        if (comment != null && comment.value().length > 0)
                                comments.put(key, String.join("\n", comment.value()));

                        Default defaultValue = field.getAnnotation(Default.class);
                        Setting handle = new Setting(field);
                        handles.put(key, new ConfigEntry(handle, field.getType(), field));

                        switch (EnumType.forClass(field.getType())) {
                                case INT -> defaults.put(key, defaultValue.valueI());
                                case LONG -> defaults.put(key, defaultValue.valueL());
                                case DOUBLE -> defaults.put(key, defaultValue.valueD());
                                case BOOLEAN -> defaults.put(key, defaultValue.valueBoolean());
                                case OTHER -> {
                                        if (field.getType().equals(String[].class))
                                                defaults.put(key, defaultValue.valueStr().isBlank() ? new String[0] : defaultValue.valueStr().split(","));
                                        else if (field.getType().equals(String.class))
                                                defaults.put(key, defaultValue.valueStr());
                                        else
                                                throw new RuntimeException("AnnoCFG: unsupported field type " + field.getType() + " (" + field.getName() + ")");
                                }
                                default -> throw new RuntimeException("AnnoCFG: NYI " + field.getType());
                        }
                }

                for (Class<?> nestMember : cls.getClasses()) {
                        if (nestMember == cls) continue;
                        if (!nestMember.getName().startsWith(cls.getName())) continue;
                        CFGSegment segment = nestMember.getAnnotation(CFGSegment.class);
                        if (segment == null) {
                                System.out.println(nestMember);
                                throw new RuntimeException("AnnoCFG: NYI: default name");
                        }

                        setup(dir.isEmpty() ? segment.value() : dir + "." + segment.value(), nestMember);
                }
        }

        private Object readValue(JsonElement el, Class<?> type, String key) {
                try {
                        if (type == int.class) {
                                int v = el.getAsInt();
                                IntRange range = entryRange(IntRange.class, key);
                                if (range != null) v = Math.clamp(v, range.minV(), range.maxV());
                                return v;
                        } else if (type == long.class) {
                                long v = el.getAsLong();
                                LongRange range = entryRange(LongRange.class, key);
                                if (range != null) v = Math.clamp(v, range.minV(), range.maxV());
                                return v;
                        } else if (type == double.class) {
                                double v = el.getAsDouble();
                                if (!Double.isFinite(v)) return null;
                                DoubleRange range = entryRange(DoubleRange.class, key);
                                if (range != null) v = Math.clamp(v, range.minV(), range.maxV());
                                return v;
                        } else if (type == boolean.class) {
                                return el.getAsBoolean();
                        } else if (type == String.class) {
                                return el.getAsString();
                        } else if (type == String[].class) {
                                // kept for compatibility with the Forge version: stored as a comma separated string
                                return el.getAsString().isBlank() ? new String[0] : el.getAsString().split(",");
                        }
                } catch (Throwable t) {
                        Log.warningEx("AnnoCFG: could not read config value %s", t, key);
                }
                return null;
        }

        private <T extends java.lang.annotation.Annotation> T entryRange(Class<T> type, String key) {
                ConfigEntry entry = handles.get(key);
                return entry == null ? null : entry.field().getAnnotation(type);
        }

        private void load() {
                JsonObject json = new JsonObject();

                if (Files.isRegularFile(configFile)) {
                        try {
                                json = GSON.fromJson(Files.readString(configFile), JsonObject.class);
                                if (json == null) json = new JsonObject();
                        } catch (Throwable t) {
                                Log.warningEx("AnnoCFG: could not read %s, resetting to defaults", t, configFile);
                                json = new JsonObject();
                        }
                }

                for (Map.Entry<String, ConfigEntry> e : handles.entrySet()) {
                        String key = e.getKey();
                        ConfigEntry entry = e.getValue();
                        Object value;

                        if (json.has(key) && json.get(key).isJsonPrimitive()) {
                                value = readValue(json.get(key), entry.type(), key);
                                if (value == null) value = defaults.get(key);
                        } else {
                                value = defaults.get(key);
                        }

                        entry.handle().set(value);
                        json.addProperty(key, stringOf(value));
                }

                try {
                        Files.createDirectories(configFile.getParent());
                        Files.writeString(configFile, GSON.toJson(json));
                } catch (IOException ex) {
                        Log.warningEx("AnnoCFG: could not save %s", ex, configFile);
                }

                if (postInit != null) {
                        try {
                                postInit.invoke(null);
                        } catch (Throwable err) {
                                err.printStackTrace();
                        }
                }
        }

        private static String stringOf(Object value) {
                if (value instanceof String[] arr) return String.join(",", arr);
                return String.valueOf(value);
        }

        /**
         * Persists the current field values to disk. Used by the client settings
         * hub so slider changes survive a game restart.
         */
        public synchronized void save() {
                JsonObject json = new JsonObject();
                for (Map.Entry<String, ConfigEntry> e : handles.entrySet())
                        json.addProperty(e.getKey(), stringOf(e.getValue().handle().get()));

                try {
                        Files.createDirectories(configFile.getParent());
                        Files.writeString(configFile, GSON.toJson(json));
                } catch (IOException ex) {
                        Log.warningEx("AnnoCFG: could not save %s", ex, configFile);
                }
        }

        // Field access initializes nested config classes before writing them.
        private record Setting(Field field) {
                void set(Object value) {
                        try { field.set(null, value); }
                        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                }
                Object get() {
                        try { return field.get(null); }
                        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                }
        }
        private record ConfigEntry(Setting handle, Class<?> type, Field field) {
        }
}
