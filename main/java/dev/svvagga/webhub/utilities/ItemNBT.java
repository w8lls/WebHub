package dev.svvagga.webhub.utilities;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Forge ItemStacks carried a raw NBT tag; modern Minecraft stores it as the
 * CUSTOM_DATA component. This helper keeps the old tag-style API.
 *
 * IMPORTANT: components are immutable, so {@link CustomData#copyTag()} returns
 * a COPY. Reads use the copy; writes must go through {@link #editTag}, which
 * reads the copy, lets the caller mutate it and writes it back to the stack.
 */
public class ItemNBT {
	public static boolean hasTag(ItemStack is) {
		return is.get(DataComponents.CUSTOM_DATA) != null;
	}

	/** Returns a mutable COPY of the custom data (or null if absent). Safe for reads only. */
	public static CompoundTag getTag(ItemStack is) {
		CustomData data = is.get(DataComponents.CUSTOM_DATA);
		return data == null ? null : data.copyTag();
	}

	/** Returns a mutable COPY of the custom data (creating an empty one if absent). Safe for reads only. */
	public static CompoundTag getOrCreateTag(ItemStack is) {
		CustomData data = is.get(DataComponents.CUSTOM_DATA);
		if (data != null)
			return data.copyTag();

		return new CompoundTag();
	}

	/** Read-modify-write: mutates the custom data of the stack in place. */
	public static void editTag(ItemStack is, Consumer<CompoundTag> editor) {
		CompoundTag tag = getOrCreateTag(is);
		editor.accept(tag);
		setTag(is, tag);
	}

	public static boolean hasKey(ItemStack is, String key) {
		CompoundTag tag = getTag(is);
		return tag != null && tag.contains(key);
	}

	public static UUID getUUID(CompoundTag tag, String key) {
		return new UUID(tag.getLongOr(key + "Most", 0), tag.getLongOr(key + "Least", 0));
	}

	public static UUID getUUID(ItemStack is, String key) {
		return getUUID(getOrCreateTag(is), key);
	}

	public static void putUUID(CompoundTag tag, String key, UUID uuid) {
		tag.putLong(key + "Most", uuid.getMostSignificantBits());
		tag.putLong(key + "Least", uuid.getLeastSignificantBits());
	}

	public static void putUUID(ItemStack is, String key, UUID uuid) {
		editTag(is, tag -> putUUID(tag, key, uuid));
	}

	public static void setTag(ItemStack is, CompoundTag tag) {
		if (tag == null || tag.isEmpty())
			is.remove(DataComponents.CUSTOM_DATA);
		else
			is.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
	}
}
