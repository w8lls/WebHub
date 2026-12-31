package dev.svvagga.webhub;

import net.minecraft.nbt.*;
import java.util.Set;
import java.nio.file.*;

public final class LegacyData {
    private static final String OLD = "webdisplays:";
    private static final Set<String> RETIRED = Set.of("server","rctrl","redctrl");
    private static final Set<String> ITEMS = Set.of("kb_left","kb_right","keyboard","screen","linker",
            "ownerthief","screencfg","laserpointer","upgrade_lasermouse","minepad");
    private LegacyData() {}

    public static void config(Path target) {
        if (Files.exists(target)) return;
        Path legacy = target.resolveSibling(target.getFileName().toString().replace("webhub_", "webdisplays_"));
        if (!Files.isRegularFile(legacy)) return;
        try {
            Files.writeString(target,Files.readString(legacy).replace("mod://webdisplays/","mod://webhub/"),StandardOpenOption.CREATE_NEW);
        } catch (java.io.IOException e) {
            dev.svvagga.webhub.utilities.Log.warning("Could not import legacy preferences: %s",e.getMessage());
        }
    }

    private static String key(CompoundTag t,String field) {
        String id=t.getStringOr(field,"");
        return id.startsWith(OLD) ? id.substring(OLD.length()) : "";
    }

    // Only migrate exact registry fields and built-in links. Ignore text, books and arbitrary URLs.
    public static void convert(CompoundTag t) {
        if (t==null) return;
        String id=key(t,"id"), name=key(t,"Name");
        if (ITEMS.contains(id)) t.putString("id","webhub:"+id);
        else if (RETIRED.contains(id)) t.putString("id","minecraft:air");
        if (ITEMS.contains(name)) t.putString("Name","webhub:"+name);
        else if (RETIRED.contains(name)) { t.putString("Name","minecraft:air"); t.remove("Properties"); }
        if (t.contains("Side") && t.getStringOr("URL","").startsWith("mod://webdisplays/"))
            t.putString("URL",t.getStringOr("URL","").replace("mod://webdisplays/","mod://webhub/"));
        for (var entry : t.entrySet()) {
            Tag v=entry.getValue();
            if (v instanceof CompoundTag child) convert(child);
            else if (v instanceof ListTag list) {
                for (int i=list.size()-1;i>=0;i--) {
                    if (!(list.get(i) instanceof CompoundTag child)) continue;
                    if (RETIRED.contains(key(child,"id")) && (child.contains("Slot") || child.contains("x")
                            || child.contains("count") || child.contains("Count"))) list.remove(i);
                    else convert(child);
                }
            }
        }
    }
}
