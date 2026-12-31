package dev.svvagga.webhub.net;

import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Fabric replacement for Forge's PacketContext.
 */
public interface PacketContext {
	@Nullable
	ServerPlayer getSender();

	void enqueueWork(Runnable r);

	void setPacketHandled(boolean b);

	boolean isClientSide();
}
