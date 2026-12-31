package dev.svvagga.webhub.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.net.client_bound.*;
import dev.svvagga.webhub.net.server_bound.*;
import dev.svvagga.webhub.utilities.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;

public class WDNetworkRegistry {
        public static final String networkingVersion = "2";

        private static final ArrayList<NetworkEntry<?>> entries = new ArrayList<>();
        private static final HashMap<Class<?>, Integer> ids = new HashMap<>();

        /**
         * Generic payload used to wrap every WebHub packet. The payload only
         * carries the packet index (matching the old Forge SimpleChannel ids) and
         * the raw FriendlyByteBuf bytes, so the message classes themselves stay
         * unchanged.
         */
        public record C2SPayload(int id, byte[] data) implements CustomPacketPayload {
                public static final CustomPacketPayload.Type<C2SPayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("webhub", "c2s"));
                public static final StreamCodec<RegistryFriendlyByteBuf, C2SPayload> STREAM_CODEC = CustomPacketPayload.codec(C2SPayload::encode, C2SPayload::decode);

                private static void encode(C2SPayload payload, RegistryFriendlyByteBuf buf) {
                        buf.writeVarInt(payload.id);
                        buf.writeByteArray(payload.data);
                }

                private static C2SPayload decode(RegistryFriendlyByteBuf buf) {
                        return new C2SPayload(buf.readVarInt(), buf.readByteArray());
                }

                @Override
                public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
                        return TYPE;
                }
        }

        public record S2CPayload(int id, byte[] data) implements CustomPacketPayload {
                public static final CustomPacketPayload.Type<S2CPayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("webhub", "s2c"));
                public static final StreamCodec<RegistryFriendlyByteBuf, S2CPayload> STREAM_CODEC = CustomPacketPayload.codec(S2CPayload::encode, S2CPayload::decode);

                private static void encode(S2CPayload payload, RegistryFriendlyByteBuf buf) {
                        buf.writeVarInt(payload.id);
                        buf.writeByteArray(payload.data);
                }

                private static S2CPayload decode(RegistryFriendlyByteBuf buf) {
                        return new S2CPayload(buf.readVarInt(), buf.readByteArray());
                }

                @Override
                public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
                        return TYPE;
                }
        }

        // if an old packet needs to be ported, refer to the following link
        static {
                ArrayList<NetworkEntry<?>> list = new ArrayList<>();

                // login handshake
                list.add(new NetworkEntry<>(S2CMessageServerInfo.class, S2CMessageServerInfo::new));
                list.add(new NetworkEntry<>(C2SMessageMiniservConnect.class, C2SMessageMiniservConnect::new));
                list.add(new NetworkEntry<>(S2CMessageMiniservKey.class, S2CMessageMiniservKey::new));

                // guis
                list.add(new NetworkEntry<>(S2CMessageCloseGui.class, S2CMessageCloseGui::new));
                list.add(new NetworkEntry<>(S2CMessageOpenGui.class, S2CMessageOpenGui::new));

                // screen creation
                list.add(new NetworkEntry<>(S2CMessageAddScreen.class, S2CMessageAddScreen::new));

                // screen modifications
                list.add(new NetworkEntry<>(C2SMessageScreenCtrl.class, C2SMessageScreenCtrl::new));
                list.add(new NetworkEntry<>(S2CMessageScreenUpdate.class, S2CMessageScreenUpdate::new));

                // redstone control
                list.add(new NetworkEntry<>(C2SMessageRedstoneCtrl.class, C2SMessageRedstoneCtrl::new));

                // autocomplete
                list.add(new NetworkEntry<>(C2SMessageACQuery.class, C2SMessageACQuery::new));
                list.add(new NetworkEntry<>(S2CMessageACResult.class, S2CMessageACResult::new));

                // jsquery
                list.add(new NetworkEntry<>(S2CMessageJSResponse.class, S2CMessageJSResponse::new));


                // keyboard comfort: teleport the player in front of the screen
                list.add(new NetworkEntry<>(C2SMessageKbTeleport.class, C2SMessageKbTeleport::new));

                // screen content sync: every client sees the same page
                list.add(new NetworkEntry<>(C2SMessageScreenNavigate.class, C2SMessageScreenNavigate::new));

                // Keep the retired frame/audio packet ids vacant, never decode them as controls.
                for (int i = 0; i < 8; i++) list.add(null);

                // beta-18: keyboard slot release (1-player keyboard limit)
                list.add(new NetworkEntry<>(dev.svvagga.webhub.net.server_bound.C2SMessageKbRelease.class, dev.svvagga.webhub.net.server_bound.C2SMessageKbRelease::new));

                list.add(new NetworkEntry<>(dev.svvagga.webhub.sync.MediaPacket.class, dev.svvagga.webhub.sync.MediaPacket::new));
                list.add(new NetworkEntry<>(dev.svvagga.webhub.sync.TabletPacket.class, dev.svvagga.webhub.sync.TabletPacket::new));
                list.add(new NetworkEntry<>(S2CScreenAccess.class, S2CScreenAccess::new));
                for (int i = 0; i < list.size(); i++) {
                        if (list.get(i) == null) entries.add(null);
                        else list.get(i).register(i);
                }

                PayloadTypeRegistry.serverboundPlay().register(C2SPayload.TYPE, C2SPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(S2CPayload.TYPE, S2CPayload.STREAM_CODEC);

                ServerPlayNetworking.registerGlobalReceiver(C2SPayload.TYPE, (payload, fctx) ->
                                dispatch(payload.id(), payload.data(), new PacketContext() {
                                        @Override
                                        public ServerPlayer getSender() {
                                                return fctx.player();
                                        }

                                        @Override
                                        public void enqueueWork(Runnable r) {
                                                fctx.server().execute(r);
                                        }

                                        @Override
                                        public void setPacketHandled(boolean b) {
                                        }

                                        @Override
                                        public boolean isClientSide() {
                                                return false;
                                        }
                                })
                );
        }

        public static void init() {
                // nothing to do
        }

        private static Consumer<Packet> clientSender = (packet) ->
                        Log.error("WDNetworkRegistry: tried to send a packet to the server from the server side!");

        /**
         * 26.x fix: packets may carry ItemStacks whose stream codec needs a
         * RegistryFriendlyByteBuf. Encoding/decoding with a plain
         * FriendlyByteBuf used to throw ClassCastException the moment an
         * upgrade item was put on a screen (the reported "use item on
         * something crash").
         */
        private static RegistryFriendlyByteBuf newBuf(ByteBuf src) {
                return new RegistryFriendlyByteBuf(src,
                                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        }

        public static void setClientSender(Consumer<Packet> sender) {
                clientSender = sender;
        }

        public static byte[] encodePacket(Packet packet) {
                return encode(packet);
        }

        public static Integer packetId(Packet packet) {
                return ids.get(packet.getClass());
        }

        static void put(int indx, NetworkEntry<?> entry) {
                if (indx != entries.size())
                        Log.warning("WDNetworkRegistry: packet %s is registered at %d but %d was expected".formatted(entry.clazz.getName(), indx, entries.size()));

                entries.add(entry);
                ids.put(entry.clazz, indx);
        }

        public static void dispatch(int id, byte[] data, PacketContext ctx) {
                if (id < 0 || id >= entries.size()) {
                        Log.error("WDNetworkRegistry: received an unknown packet id %d".formatted(id));
                        return;
                }

                NetworkEntry<?> entry = entries.get(id);
                if (entry == null) return;
                RegistryFriendlyByteBuf buf = newBuf(Unpooled.wrappedBuffer(data));
                Packet pkt;

                try {
                        pkt = entry.fabricator.apply(buf);
                } catch (Throwable t) {
                        Log.error("WDNetworkRegistry: could not read packet %s".formatted(entry.clazz.getName()), t);
                        return;
                }

                pkt.handle(ctx);
        }

        private static byte[] encode(Packet packet) {
                RegistryFriendlyByteBuf buf = newBuf(Unpooled.buffer());
                packet.write(buf);
                return ByteBufUtil.getBytes(buf);
        }

        public static void sendToPlayer(Packet packet, ServerPlayer ply) {
                Integer id = ids.get(packet.getClass());
                if (id == null) {
                        Log.error("WDNetworkRegistry: unregistered packet " + packet.getClass().getName());
                        return;
                }

                ServerPlayNetworking.send(ply, new S2CPayload(id, encode(packet)));
        }

        /**
         * Encodes the packet ONCE and sends the same payload to every player.
         * The mirror-sync relay used to re-encode the same JPEG frame for
         * every watcher on the server thread (up to several MB/s of buffer
         * churn); the encoded bytes are identical for all recipients.
         */
        public static void sendToPlayers(Packet packet, List<ServerPlayer> players) {
                Integer id = ids.get(packet.getClass());
                if (id == null) {
                        Log.error("WDNetworkRegistry: unregistered packet " + packet.getClass().getName());
                        return;
                }

                S2CPayload payload = new S2CPayload(id, encode(packet));
                for (ServerPlayer ply : players)
                        ServerPlayNetworking.send(ply, payload);
        }

        public final static WDNetworkRegistry INSTANCE = new WDNetworkRegistry();

        public void send(PacketTarget target, Packet packet) {
                target.send(packet);
        }

        public void sendToServer(Packet packet) {
                clientSender.accept(packet);
        }

        public void reply(PacketContext ctx, Packet packet) {
                if (ctx.isClientSide())
                        sendToServer(packet);
                else if (ctx.getSender() != null)
                        send(PacketTarget.PLAYER.with(ctx::getSender), packet);
        }
}
