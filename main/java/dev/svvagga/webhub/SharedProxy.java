/*
 * Copyright (C) 2019 BARBOTIN Nicolas
 */

package dev.svvagga.webhub;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.core.JSServerRequest;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.data.GuiData;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.WDFabricHooks;
import dev.svvagga.webhub.utilities.*;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;
import org.joml.Vector3d;

import java.util.UUID;

public class SharedProxy {
        public void preInit() {
        }

        public void init() {
        }

        public void postInit() {
        }

        public boolean isClientProxy() {
                return false;
        }

        /**
         * Creates the CEF browser of a screen. Only the client proxy does
         * anything here; browsers never exist on dedicated servers.
         */
        public void createScreenBrowser(ScreenBlockEntity be, ScreenData sd, boolean doAnim) {
        }

        public void onCefInit() {
        }

        @Deprecated(forRemoval = true)
        public Level getWorld(ResourceKey<Level> dim) {
                return getServer().getLevel(dim);
        }

        public BlockGetter getWorld(PacketContext context) {
                if (context.getSender() != null) return context.getSender().level();
                return null;
        }

        public void enqueue(Runnable r) {
                MinecraftServer srv = WDFabricHooks.currentServer();
                if (srv != null)
                        srv.execute(r);
        }

        public void displayGui(GuiData data) {
                Log.error("Called SharedProxy.displayGui() on server side...");
        }

        public void trackScreen(ScreenBlockEntity tes, boolean track) {
        }

        public void openTablet(boolean shift) {}
        public void tabletSound(dev.svvagga.webhub.sync.TabletPacket packet) {}
        public void receiveMedia(dev.svvagga.webhub.sync.MediaPacket state) {}

        /**
         * Moves the browsers of a screen block entity into the client-side
         * keep-alive cache instead of closing them (chunk unload / out of range).
         */
        public void suspendScreenBrowser(ScreenBlockEntity tes) {
        }

        public void onAutocompleteResult(NameUUIDPair pairs[]) {
        }

        public GameProfile[] getOnlineGameProfiles() {
                MinecraftServer srv = getServer();
                return srv.getPlayerList().getPlayers().stream().map(Player::getGameProfile).toArray(GameProfile[]::new);
        }

        public void screenUpdateResolutionInGui(Vector3i pos, BlockSide side, Vector2i res) {
        }

        public void screenUpdateRotationInGui(Vector3i pos, BlockSide side, Rotation rot) {
        }

        public void screenUpdateFadeInGui(Vector3i pos, BlockSide side, int av) {
        }

        public void handleJSResponseSuccess(int reqId, JSServerRequest type, byte[] data) {
                Log.error("Called SharedProxy.handleJSResponseSuccess() on server side...");
        }

        public void handleJSResponseError(int reqId, JSServerRequest type, int errCode, String err) {
                Log.error("Called SharedProxy.handleJSResponseError() on server side...");
        }

        public MinecraftServer getServer() {
                return WDFabricHooks.currentServer();
        }

        /**
         * true when this (client) proxy has an active connection to a server -
         * dedicated server or LAN/integrated. Used by the screen content sync:
         * navigations are only reported while a server can broadcast them.
         */
        public boolean hasServerConnection() {
                return false;
        }

        public void setMiniservClientPort(int port) {
        }

        /**
         * Starts the handshake with the miniserv server. Only the client proxy
         * has a miniserv client.
         */
        public Packet beginMiniservConnection() {
                return null;
        }

        public boolean decryptMiniservKey(byte[] encryptedKey) {
                return false;
        }

        public void startMiniservClient() {
        }

        public boolean isMiniservDisabled() {
                return false;
        }

        public void closeGui(BlockPos bp, BlockSide bs) {
        }

        public boolean isShiftDown() {
                return false;
        }

        public double distanceTo(ScreenBlockEntity tes, Vec3 position) {
                double dist = Double.POSITIVE_INFINITY;
                for (int i = 0; i < tes.screenCount(); i++) {
                        ScreenData scrn = tes.getScreen(i);

                        var p = tes.getBlockPos();
                        var right = scrn.side.right;
                        var up = scrn.side.up;
                        double x = (scrn.size.x-1)*.5, y = (scrn.size.y-1)*.5;
                        double dist2 = position.distanceToSqr(p.getX()+.5+right.x*x+up.x*y,
                                p.getY()+.5+right.y*x+up.y*y, p.getZ()+.5+right.z*x+up.z*y);
                        dist = Math.min(dist, dist2);
                }
                return dist;
        }
}
