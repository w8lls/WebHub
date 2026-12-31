/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.utilities.serialization;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.StringJoiner;
import java.util.UUID;

public abstract class Util {
    @Deprecated(forRemoval = true)
    public static void serialize(FriendlyByteBuf bb, Object f) {
        Class<?> cls = f.getClass();

        if (cls == Integer.class || cls == Integer.TYPE)
            bb.writeInt((Integer) f);
        else if (cls == Float.class || cls == Float.TYPE)
            bb.writeFloat((Float) f);
        else if (cls == Double.class || cls == Double.TYPE)
            bb.writeDouble((Double) f);
        else if (cls == Boolean.class || cls == Boolean.TYPE)
            bb.writeBoolean((Boolean) f);
        else if (cls == String.class)
            bb.writeUtf((String) f);
        else if (cls == NameUUIDPair.class)
            ((NameUUIDPair) f).writeTo(bb);
        else if (cls.isEnum())
            bb.writeByte(((Enum<?>) f).ordinal());
        else if (cls.isArray()) {
            Object[] ray = (Object[]) f;

            bb.writeInt(ray.length);
            for (Object o : ray)
                serialize(bb, o);
        } else if (cls == Identifier.class) {
            bb.writeUtf(f.toString());
        } else if (!cls.isPrimitive()) {
            Field[] fields = cls.getFields();

            for (Field ff : fields) {
                try {
                    if (ff.getAnnotation(DontSerialize.class) == null && !Modifier.isStatic(ff.getModifiers()))
                        serialize(bb, ff.get(f));
                } catch (IllegalAccessException e) {
                    e.printStackTrace();
                    throw new RuntimeException(String.format("Caught IllegalAccessException for %s.%s", cls.getName(), ff.getName()));
                }
            }
        } else
            throw new RuntimeException(String.format("Cannot transmit class %s over network!", cls.getName()));
    }

    @Deprecated(forRemoval = true)
    public static Object unserialize(FriendlyByteBuf bb, Class cls) {
        if (cls == Integer.class || cls == Integer.TYPE)
            return bb.readInt();
        else if (cls == Float.class || cls == Float.TYPE)
            return bb.readFloat();
        else if (cls == Double.class || cls == Double.TYPE)
            return bb.readDouble();
        else if (cls == Boolean.class || cls == Boolean.TYPE)
            return bb.readBoolean();
        else if (cls == String.class)
            return bb.readUtf();
        else if (cls == NameUUIDPair.class)
            return new NameUUIDPair(bb);
        else if (cls.isEnum())
            return cls.getEnumConstants()[bb.readByte()];
        else if (cls.isArray()) {
            Object[] ray = new Object[bb.readInt()];

            for (int i = 0; i < ray.length; i++)
                ray[i] = unserialize(bb, cls.getComponentType());

            return Arrays.copyOf(ray, ray.length, cls);
        } else if (cls == Identifier.class) {
            return Identifier.parse(bb.readUtf());
        } else if (!cls.isPrimitive()) {
            Object ret;
            Field[] fields = cls.getFields();

            try {
                ret = cls.newInstance();
            } catch (InstantiationException e) {
                e.printStackTrace();
                throw new RuntimeException(String.format("Caught InstantiationException for class %s", cls.getName()));
            } catch (IllegalAccessException e) {
                e.printStackTrace();
                throw new RuntimeException(String.format("Caught IllegalAccessException for class %s", cls.getName()));
            }

            for (Field ff : fields) {
                try {
                    if (ff.getAnnotation(DontSerialize.class) == null && !Modifier.isStatic(ff.getModifiers()))
                        ff.set(ret, unserialize(bb, ff.getType()));
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(String.format("Caught IllegalAccessException for %s.%s", cls.getName(), ff.getName()));
                }
            }

            return ret;
        } else
            throw new RuntimeException(String.format("Cannot unserialize class %s!", cls.getName()));
    }

    public static String addSlashes(String str) {
        String out = "";
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);

            if (c == '\\')
                out += "\\\\";
            else if (c == '\"')
                out += "\\\"";
            else
                out += c;
        }

        return out;
    }

    public static int scrambleKey(int idx) {
        idx = idx * 0x9E3779B9;
        return idx ^ (idx >> 16);
    }

    public static void toast(Player player, String key, Object... data) {
        toast(player, ChatFormatting.RED, key, data);
    }

    public static void toast(Player player, ChatFormatting color, String key, Object... data) {
        Component root = Component.translatable("[WebHub] ").
                setStyle(Style.EMPTY.withColor(color)).
                append(Component.translatable("webhub.message." + key, data));
        player.sendSystemMessage(root);
    }

    public static void silentClose(Object obj) {
        try {
            obj.getClass().getMethod("close").invoke(obj);
        } catch (Throwable t) {
        }
    }

    /**
     * Adds a scheme to a bare URL like "example.com". Modern sites redirect
     * plain http to https and some reject it entirely, so https is the safe
     * default (the user can still type http:// or mod:// explicitly).
     */
    /** Same rules for a pasted address and its server-side control packet. */
    // Shared addresses also reach save files and peers. Never try to repair a
    // credential-bearing URL by deleting just one parameter.
    private static final java.util.regex.Pattern PRIVATE_PART = java.util.regex.Pattern.compile(
        "(?i)(?:^|[?&#;/\\s])[^?&#;/=\\s]*(?:token|pass(?:word|wd)?|pwd|cookie|secret|auth(?:orization)?|session(?:id)?|api[_-]?key|credential|signature|jwt|bearer|samlresponse|csrf|xsrf)[^?&#;/=\\s]*[=:]|[?&#;](?:code|key|sid|sig|ticket|state|pswd|login|email)\\s*=|://[^/?#\\s]*@");
    private static boolean sensitive(String address) {
        for(int i=0;i<4;i++){
            if(PRIVATE_PART.matcher(address).find()) return true;
            if(address.indexOf('%')<0)return false;
            String decoded=java.net.URLDecoder.decode(address,java.nio.charset.StandardCharsets.UTF_8);
            if(decoded.equals(address))return false;
            address=decoded;
        }
        return true;
    }

    public static String publicAddress(String address) {
        String checked=screenAddress(address);
        return checked==null ? "mod://webhub/main.html" : checked;
    }

    public static String screenAddress(String input) {
        if (input == null || input.isBlank()) return null;
        String address = addProtocol(input.strip());
        if (address.length() > 8192) return null;
        if (address.equals("mod://webhub/main.html")) return address;
        try {
            if(sensitive(address)) return null;
            var uri = java.net.URI.create(address);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getRawUserInfo() != null || uri.getRawAuthority() == null) return null;
            var parsed = uri.toURL();
            if (parsed.getHost().isBlank() || parsed.getUserInfo() != null || parsed.getPort() > 65535) return null;
            return address;
        } catch (IllegalArgumentException | java.net.MalformedURLException e) {
            return null;
        }
    }

    public static String addProtocol(String str) {
        return (str.isEmpty() || str.contains("://")) ? str : ("https://" + str);
    }

    /**
     * Full URL normalization used everywhere a user can type an address:
     * - trims whitespace
     * - empty input becomes the configured home page
     * - bare domains get https://
     */
    public static String normalizeWebUrl(String str, String homepage) {
        if (str == null)
            return homepage;

        str = str.trim();
        if (str.isEmpty())
            return homepage;

        return addProtocol(str);
    }

    public static boolean isFileNameInvalid(String fname) {
        if (fname == null || fname.isEmpty() || fname.length() > 64 || fname.charAt(0) == '.')
            return true;

        // block path separators, windows drive/separator chars and wildcards
        for (int i = 0; i < fname.length(); i++) {
            char c = fname.charAt(i);
            if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?' || c == '"' || c == '<' || c == '>' || c == '|' || c < 32)
                return true;
        }

        // "con", "nul" etc. are reserved device names on windows
        String lower = fname.toLowerCase(java.util.Locale.ROOT);
        int dot = lower.indexOf('.');
        String base = dot < 0 ? lower : lower.substring(0, dot);
        switch (base) {
            case "con", "prn", "aux", "nul", "com1", "com2", "com3", "com4",
                 "lpt1", "lpt2", "lpt3", "lpt4":
                return true;
        }

        return false;
    }

    public static final String[] SIZES = {"bytes", "KiB", "MiB", "GiB", "TiB"};

    public static String sizeString(long l) {
        double d = (double) l;
        int size = 0;

        while (l >= 1024L && size + 1 < SIZES.length) {
            d /= 1024.0;
            l /= 1024L;
            size++;
        }

        return String.format("%.2f %s", d, SIZES[size]);
    }

    public static String join(String[] array, String sep) {
        StringJoiner j = new StringJoiner(sep);
        Arrays.stream(array).forEach(j::add);
        return j.toString();
    }

    public static void writeOwnerToNBT(net.minecraft.world.level.storage.ValueOutput out, NameUUIDPair owner) {
        if (owner != null) {
            out.putLong("OwnerMSB", owner.uuid.getMostSignificantBits());
            out.putLong("OwnerLSB", owner.uuid.getLeastSignificantBits());
            out.putString("OwnerName", owner.name);
        }
    }

    public static NameUUIDPair readOwnerFromNBT(net.minecraft.world.level.storage.ValueInput in) {
        long msb = in.getLongOr("OwnerMSB", 0L);
        long lsb = in.getLongOr("OwnerLSB", 0L);
        String str = in.getStringOr("OwnerName", "");

        return new NameUUIDPair(str, new UUID(msb, lsb));
    }
}
