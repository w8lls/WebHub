/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The client side laser logic (tick/press/deselect) moved to
 * dev.svvagga.webhub.client.LaserPointerClient, since items are common code and
 * the input handling needs client classes.
 */
public class ItemLaserPointer extends Item implements WDItem {

	public ItemLaserPointer(Properties properties) {
		super(properties
				.stacksTo(1)
//				.tab(WebHub.CREATIVE_TAB)
		);
	}

	@Nullable
	@Override
	public String getWikiName(@NotNull ItemStack is) {
		return is.getItem().getName(is).getString();
	}
}
