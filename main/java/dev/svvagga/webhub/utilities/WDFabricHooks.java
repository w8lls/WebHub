package dev.svvagga.webhub.utilities;

import net.minecraft.server.MinecraftServer;

/**
 * Holds the current server instance. Forge's ServerLifecycleHooks did the
 * same thing; Fabric's ServerLifecycleEvents keep it filled in.
 */
public class WDFabricHooks {
	private static MinecraftServer server;

	public static MinecraftServer currentServer() {
		return server;
	}

	public static void setCurrentServer(MinecraftServer s) {
		server = s;
	}
}
