package dev.svvagga.webhub.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Tiny replacement for Forge's RegistryObject, so all `.get()` call sites
 * keep working after the move to direct Fabric registration.
 */
public class RegistryObject<T> {
	private final T value;
	private final Identifier id;

	private RegistryObject(T value, Identifier id) {
		this.value = value;
		this.id = id;
	}

	public T get() {
		return value;
	}

	public boolean isPresent() {
		return value != null;
	}

	public Identifier getId() {
		return id;
	}

	public static <V, T extends V> RegistryObject<T> of(net.minecraft.core.Registry<V> registry, String name, T value) {
		Identifier id = Identifier.fromNamespaceAndPath("webhub", name);
		net.minecraft.core.Registry.register(registry, id, value);
		return new RegistryObject<>(value, id);
	}

	public static <V, T extends V> RegistryObject<T> of(net.minecraft.core.Registry<V> registry, Identifier id, T value) {
		net.minecraft.core.Registry.register(registry, id, value);
		return new RegistryObject<>(value, id);
	}

	// MC 26.x requires every Block/Item Properties to carry its registry id
	// before construction ("Block id not set" otherwise)
	public static BlockBehaviour.Properties blockProps(String name, BlockBehaviour.Properties props) {
		return props.setId(ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("webhub", name)));
	}

	public static Item.Properties itemProps(String name, Item.Properties props) {
		return props.setId(ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("webhub", name)));
	}

	// convenience for the most common registries
	public static <T extends net.minecraft.world.level.block.Block> RegistryObject<T> ofBlock(String name, T value) {
		return of(BuiltInRegistries.BLOCK, name, value);
	}

	public static <T extends net.minecraft.world.item.Item> RegistryObject<T> ofItem(String name, T value) {
		return of(BuiltInRegistries.ITEM, name, value);
	}
}
