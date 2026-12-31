package dev.svvagga.webhub.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.Serializable;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.block.ScreenBlock;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.registry.BlockRegistry;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.Multiblock;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;

public class WDTestCommand {
   public static void register() {
      CommandRegistrationCallback.EVENT
         .register(
            (CommandRegistrationCallback)(dispatcher, registryAccess, environment) -> dispatcher.register(
               (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("wdtest")
                        .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_MODERATOR)))
                     .executes(ctx -> {
                        try {
                           return run((CommandSourceStack)ctx.getSource());
                        } catch (Throwable var2x) {
                           say((CommandSourceStack)ctx.getSource(), "RUN THREW: " + var2x);
                           var2x.printStackTrace();
                           return 0;
                        }
                     }))
                  .then(Commands.literal("check").executes(ctx -> {
                     try {
                        return check((CommandSourceStack)ctx.getSource());
                     } catch (Throwable var2x) {
                        say((CommandSourceStack)ctx.getSource(), "CHECK THREW: " + var2x);
                        var2x.printStackTrace();
                        return 0;
                     }
                  }))
            )
         );
   }

   private static int check(CommandSourceStack source) {
      MinecraftServer server = source.getServer();
      ServerLevel level = server.overworld();
      BlockPos spawn = level.getRespawnData().pos();
      BlockPos anchor = spawn.above().relative(Direction.SOUTH, 3);
      Vector3i origin = new Vector3i(anchor);
      Multiblock.findOrigin(level, origin, BlockSide.values()[Direction.NORTH.ordinal()], null);
      BlockPos op = origin.toBlock();
      BlockState state = level.getBlockState(op);
      BlockEntity be = level.getBlockEntity(op);
      say(
         source,
         "CHECK origin="
            + op.toShortString()
            + " haste="
            + (state.hasProperty(ScreenBlock.hasTE) ? (Serializable)state.getValue(ScreenBlock.hasTE) : "?")
            + " be="
            + (be == null ? "null" : be.getClass().getSimpleName())
      );
      if (be instanceof ScreenBlockEntity tes) {
         ScreenData scr = tes.getScreen(BlockSide.NORTH);
         say(source, scr == null ? "CHECK FAIL: no NORTH screen on the origin" : "CHECK OK: screen size " + scr.size.x + "x" + scr.size.y + " url=" + scr.url);
         return scr == null ? 0 : 1;
      } else {
         say(source, "CHECK FAIL: no block entity at the origin");
         return 0;
      }
   }

   private static void say(CommandSourceStack source, String msg) {
      source.sendSuccess(() -> Component.literal("[WDTest] " + msg), false);
      Log.info("WDTest: " + msg, new Object[0]);
   }

   private static int run(CommandSourceStack source) throws CommandSyntaxException {
      MinecraftServer server = source.getServer();
      ServerPlayer realPlayer = source.getPlayer();
      ServerPlayer player;
      ServerLevel level;
      BlockPos anchor;
      Direction facing;
      if (realPlayer != null) {
         player = realPlayer;
         level = realPlayer.level();
         anchor = realPlayer.blockPosition().relative(realPlayer.getDirection(), 3);
         facing = realPlayer.getDirection();
      } else {
         GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes("WebHubWDTest".getBytes()), "WDTest");
         player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
         BlockPos spawn = server.overworld().getRespawnData().pos();
         player.absSnapTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0.0F, 0.0F);
         level = server.overworld();
         anchor = spawn.above().relative(Direction.SOUTH, 3);
         facing = Direction.SOUTH;
      }

      if (!ScreenData.canControl(player)) return 0;
      Direction wallFace = facing.getOpposite();
      Direction right = facing.getCounterClockWise();
      say(source, "Building a 2x2 wall of screen blocks at " + anchor.toShortString() + " (world " + level.dimension().identifier() + ")");
      if (BlockRegistry.SCREEN_BLOCk.get() == null) {
         say(source, "FAIL: screen block is not registered!");
         return 0;
      } else {
         say(source, "OK: screen block registered (" + ((ScreenBlock)BlockRegistry.SCREEN_BLOCk.get()).getName().getString() + ")");
         int placed = 0;

         for (int dy = 0; dy < 2; dy++) {
            for (int dx = 0; dx < 2; dx++) {
               BlockPos p = anchor.above(dy).relative(right, dx);
               BlockState cur = level.getBlockState(p);
               if (!(cur.getBlock() instanceof ScreenBlock)) {
                  level.setBlockAndUpdate(p, ((ScreenBlock)BlockRegistry.SCREEN_BLOCk.get()).defaultBlockState());
                  placed++;
               }
            }
         }

         say(source, "OK: wall placed (" + placed + " new block(s), existing screen blocks preserved)");
         BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(anchor), wallFace, anchor, false);

         Object result;
         try {
            result = ScreenBlock.handleScreenClickStatic(level, anchor, player, hit, null, false);
         } catch (NullPointerException var25) {
            result = "simulated click threw " + var25.getMessage() + " (expected for the fake console player)";
         }

         say(source, "Right-click simulation returned " + result);
         Vector3i origin = new Vector3i(anchor);
         Multiblock.findOrigin(level, origin, BlockSide.values()[wallFace.ordinal()], null);
         ScreenBlockEntity te = (ScreenBlockEntity)level.getBlockEntity(origin.toBlock());
         BlockSide side = BlockSide.values()[wallFace.ordinal()];
         if (te != null && te.getScreen(side) != null) {
            ScreenData scr = te.getScreen(side);
            say(source, "OK: screen created at " + origin + ", size " + scr.size.x + "x" + scr.size.y + ", url=" + scr.url);

            try {
               if (!dev.svvagga.webhub.entity.ScreenData.canControl(player)) return 0;
               te.setScreenURL(side, "https://example.com");
               say(source, "OK: URL set to " + te.getScreen(side).url);
            } catch (Throwable var24) {
               say(source, "FAIL: setScreenURL threw " + var24);
               return 0;
            }

            say(source, "ALL STEPS PASSED. If the picture doesn't show in-game, the problem is on the CLIENT (CEF), not here.");
            MinecraftServer srv = server;
            ServerLevel lvl = level;
            BlockPos oPos = origin.toBlock();

            for (int delay : new int[]{20, 60, 200}) {
               srv.schedule(
                  srv.wrapRunnable(
                     () -> {
                        BlockState st = lvl.getBlockState(oPos);
                        BlockEntity be = lvl.getBlockEntity(oPos);
                        String extra = "?";
                        if (be instanceof ScreenBlockEntity pbe) {
                           ScreenData s = pbe.getScreen(BlockSide.NORTH);
                           extra = "screens=" + pbe.screenCount() + " north=" + (s != null ? s.size.x + "x" + s.size.y + "@" + s.url : "null");
                        }

                        say(
                           source,
                           "PROBE("
                              + delay
                              + "t): haste="
                              + (st.hasProperty(ScreenBlock.hasTE) ? (Serializable)st.getValue(ScreenBlock.hasTE) : "?")
                              + " be="
                              + (be == null ? "null" : be.getClass().getSimpleName())
                              + " "
                              + extra
                        );
                     }
                  )
               );
            }

            return 1;
         } else {
            say(source, "FAIL: no screen was created at " + origin + " side " + side);
            return 0;
         }
      }
   }
}
