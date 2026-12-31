package dev.svvagga.webhub.net.client_bound;

import java.io.IOException;
import java.util.ArrayList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.block.ScreenBlock;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.net.BufferUtils;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketContext;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;

public class S2CMessageAddScreen extends Packet {
   private boolean clear;
   private Vector3i pos;
   private ScreenData[] screens;

   public S2CMessageAddScreen(ScreenBlockEntity tes) {
      this.clear = true;
      this.pos = new Vector3i(tes.getBlockPos());
      this.screens = new ScreenData[tes.screenCount()];

      for (int i = 0; i < tes.screenCount(); i++) {
         this.screens[i] = tes.getScreen(i);
      }
   }

   public S2CMessageAddScreen(ScreenBlockEntity tes, ScreenData... toSend) {
      this.clear = false;
      this.pos = new Vector3i(tes.getBlockPos());
      this.screens = toSend;
   }

   public S2CMessageAddScreen(boolean clear, Vector3i pos, ScreenData[] screens) {
      this.clear = clear;
      this.pos = pos;
      this.screens = screens;
   }

   public S2CMessageAddScreen(FriendlyByteBuf buf) {
      super(buf);
      this.clear = buf.readBoolean();
      this.pos = new Vector3i(buf);
      int cnt = buf.readByte() & 7;
      this.screens = new ScreenData[cnt];

      for (int i = 0; i < cnt; i++) {
         this.screens[i] = new ScreenData();
         this.screens[i].side = BlockSide.values()[buf.readByte()];
         this.screens[i].size = new Vector2i(buf);
         this.screens[i].url = buf.readUtf();
         this.screens[i].resolution = new Vector2i(buf);
         this.screens[i].autoVolume = buf.readBoolean();
         this.screens[i].pictureFade = Math.clamp(buf.readVarInt(),0,128);
         this.screens[i].rotation = Rotation.values()[buf.readByte() & 3];
         if (buf.readBoolean()) {
            this.screens[i].owner = new NameUUIDPair(buf);
         }

         this.screens[i].upgrades = new ArrayList<>();
         int numUpgrades = buf.readByte();

         for (int j = 0; j < numUpgrades; j++) {
            this.screens[i].upgrades.add(BufferUtils.readItem(buf));
         }
      }
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.clear);
      this.pos.writeTo(buf);
      buf.writeByte(this.screens.length);

      for (ScreenData scr : this.screens) {
         buf.writeByte(scr.side.ordinal());
         scr.size.writeTo(buf);
         buf.writeUtf(dev.svvagga.webhub.utilities.serialization.Util.publicAddress(scr.url));
         scr.resolution.writeTo(buf);
         buf.writeBoolean(scr.autoVolume);
         buf.writeVarInt(scr.pictureFade);
         buf.writeByte(scr.rotation.ordinal());
         buf.writeBoolean(scr.owner != null);
         if (scr.owner != null) {
            scr.owner.writeTo(buf);
         }

         buf.writeByte(scr.upgrades.size());

         for (ItemStack is : scr.upgrades) {
            BufferUtils.writeItem(buf, is);
         }
      }
   }

   @Override
   public void handle(PacketContext ctx) {
      if (this.checkClient(ctx)) {
         ctx.enqueueWork(() -> {
            Level lvl = (Level)WebHub.PROXY.getWorld(ctx);
            BlockEntity te = lvl.getBlockEntity(this.pos.toBlock());
            if (!(te instanceof ScreenBlockEntity)) {
               if (!(lvl.getBlockState(this.pos.toBlock()).getBlock() instanceof ScreenBlock)) {
                  if (this.clear) {
                     Log.error("S2CMessageAddScreen: no screen block at %s (chunk not loaded or block replaced)", new Object[]{this.pos.toString()});
                  }

                  return;
               }

               lvl.setBlockAndUpdate(this.pos.toBlock(), (BlockState)lvl.getBlockState(this.pos.toBlock()).setValue(ScreenBlock.hasTE, true));
               te = lvl.getBlockEntity(this.pos.toBlock());
               if (!(te instanceof ScreenBlockEntity)) {
                  if (this.clear) {
                     Log.error("CMessageAddScreen: Can't add screen to invalid tile entity at %s", new Object[]{this.pos.toString()});
                  }

                  return;
               }
            }

            ScreenBlockEntity tes = (ScreenBlockEntity)te;
            if (this.clear) {
               tes.clear();
            }

            for (ScreenData entry : this.screens) {
               ScreenData scr = tes.addScreen(entry.side, entry.size, entry.resolution, null, false);
               scr.rotation = entry.rotation;
               scr.autoVolume = entry.autoVolume;
               scr.pictureFade = entry.pictureFade;

               String webUrl;
               try {
                  webUrl = ScreenBlockEntity.url(entry.url);
               } catch (IOException var12) {
                  throw new RuntimeException(var12);
               }

               scr.url = webUrl;
               scr.owner = entry.owner;
               scr.upgrades = entry.upgrades;
               if (scr.browser != null) {
                  scr.browser.loadURL(webUrl);
               }
            }
         });
         ctx.setPacketHandled(true);
      }
   }
}
