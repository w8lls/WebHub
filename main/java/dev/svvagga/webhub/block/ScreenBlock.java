/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.core.IUpgrade;
import dev.svvagga.webhub.core.ScreenRights;
import dev.svvagga.webhub.data.SetURLData;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.item.ItemLaserPointer;
import dev.svvagga.webhub.utilities.*;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3f;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.serialization.Util;
import org.jetbrains.annotations.NotNull;

public class ScreenBlock extends BaseEntityBlock {
    public static final BooleanProperty hasTE = BooleanProperty.create("haste");
    public static final BooleanProperty emitting = BooleanProperty.create("emitting");
    private static final Property<?>[] properties = new Property<?>[]{hasTE, emitting};

    public ScreenBlock(Properties properties) {
        super(properties.strength(-1.0F, 3600000.0F).pushReaction(PushReaction.BLOCK));
        this.registerDefaultState(this.defaultBlockState().setValue(hasTE, false).setValue(emitting, false));
    }

    public static final com.mojang.serialization.MapCodec<ScreenBlock> CODEC = simpleCodec(ScreenBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, boolean moved) {
        for (BlockSide value : BlockSide.values()) {
            Vector3i vec = new Vector3i(pos.getX(), pos.getY(), pos.getZ());
            Multiblock.findOrigin(level, vec, value, null);
            BlockPos bp = new BlockPos(vec.x, vec.y, vec.z);
            if (!bp.equals(pos) && level.getBlockEntity(bp) instanceof ScreenBlockEntity originTe
                    && originTe.getScreen(value) != null) {
                // only clear the origin if the removed block was part of a screen on this side
                Log.warning("affectNeighborsAfterRemoval: clearing origin %s side %s (removed block at %s)", bp.toShortString(), value, pos.toShortString());
                level.removeBlockEntity(bp);
                level.setBlock(
                        bp, level.getBlockState(bp).setValue(hasTE, false),
                        11
                );
            }
        }

        super.affectNeighborsAfterRemoval(state, level, pos, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos position, Player player, BlockHitResult hit) {
        return handleScreenClick(world, position, player, hit, null, false);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos position, Player player, InteractionHand hand, BlockHitResult hit) {
        // 26.x contract: useWithoutItem only runs when useItemOn answers TRY_WITH_EMPTY_HAND
        if (stack.isEmpty())
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        // Preserve placement and tools. Ordinary held items use the address prompt too.
        if (stack.getItem() instanceof ItemLaserPointer
                || stack.getItem() instanceof dev.svvagga.webhub.item.ItemOwnershipThief
                || stack.getItem() instanceof dev.svvagga.webhub.item.ItemLinker
                || stack.getItem() instanceof dev.svvagga.webhub.item.ItemScreenConfigurator
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem block && block.getBlock() instanceof ScreenBlock)
            return InteractionResult.PASS;
        if (!(stack.getItem() instanceof IUpgrade))
            return InteractionResult.TRY_WITH_EMPTY_HAND;

        return handleScreenClick(world, position, player, hit, stack, true);
    }

    private InteractionResult handleScreenClick(Level world, BlockPos position, Player player, BlockHitResult hit, ItemStack heldItem, boolean isUpgrade) {
        return handleScreenClickStatic(world, position, player, hit, heldItem, isUpgrade);
    }

    /**
     * Static so tools (like the /wdtest diagnostic command) can run the exact
     * same code path a right-click on a screen block would run.
     */
    public static InteractionResult handleScreenClickStatic(Level world, BlockPos position, Player player, BlockHitResult hit, ItemStack heldItem, boolean isUpgrade) {
        if (world.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sender) || player.isSpectator()) return InteractionResult.PASS;

        if (!ScreenData.canControl(sender)) {
            player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("webhub.ui.op"));
            return InteractionResult.CONSUME;
        }
        boolean sneaking = player.isShiftKeyDown();
        Vector3i pos = new Vector3i(position);

        BlockSide side = BlockSide.values()[hit.getDirection().ordinal()];

        Multiblock.findOrigin(world, pos, side, null);
        ScreenBlockEntity te = (ScreenBlockEntity) world.getBlockEntity(pos.toBlock());

        if (te != null && te.getScreen(side) != null) {
            ScreenData scr = te.getScreen(side);

            // self-heal: a screen exists but the block state lost haste=true
            // (26.x keeps the block entity across same-block state changes).
            // Without haste=true the client cannot create its copy of the
            // block entity and the screen is invisible to players.
            BlockState teState = world.getBlockState(te.getBlockPos());
            if (teState.getBlock() instanceof ScreenBlock && !teState.getValue(hasTE)) {
                Log.warning("Click self-heal: restoring haste=true at %s (screen exists, BE kept)", te.getBlockPos());
                world.setBlock(te.getBlockPos(), teState.setValue(hasTE, true), Block.UPDATE_ALL_IMMEDIATE);
            }

            // The server serializes first use. Automatic assembly never reserves the screen.
            boolean first = scr.owner == null;
            if (first) te.claim(side, player);
            if (heldItem == null && sneaking) {
                new SetURLData(pos, scr.side, scr.url).sendTo(sender);

                return InteractionResult.SUCCESS;
            } else if (heldItem != null) {
                if (!te.hasUpgrade(side, heldItem)) {
                    if ((scr.rightsFor(player) & ScreenRights.MANAGE_UPGRADES) == 0) {
                        Util.toast(player, "restrictions");
                        return InteractionResult.CONSUME;
                    }

                    if (te.addUpgrade(side, heldItem, player, false)) {
                        if (!player.isCreative())
                            heldItem.shrink(1);

                        Util.toast(player, ChatFormatting.AQUA, "upgradeOk");
                        // beta-18: advancements removed (admin-only mod)
                    } else
                        Util.toast(player, "upgradeError");

                }
                return InteractionResult.CONSUME;
            } else {
                if ((scr.rightsFor(player) & ScreenRights.INTERACT) == 0) {
                    Util.toast(player, "restrictions");
                    return InteractionResult.CONSUME;
                }

                Vector2i tmp = new Vector2i();

                float hitX = ((float) hit.getLocation().x) - (float) te.getBlockPos().getX();
                float hitY = ((float) hit.getLocation().y) - (float) te.getBlockPos().getY();
                float hitZ = ((float) hit.getLocation().z) - (float) te.getBlockPos().getZ();

                if (hit2pixels(side, hit.getBlockPos(), new Vector3i(hit.getBlockPos()), scr, hitX, hitY, hitZ, tmp))
                    te.click(side, tmp, player instanceof ServerPlayer sp ? sp : null);
                return InteractionResult.CONSUME;
            }
        }
//        else if(sneaking) {
//            Util.toast(player, "turnOn");
//            return InteractionResult.SUCCESS;
//        }

        Vector2i size = Multiblock.measure(world, pos, side);
        // A single panel can be activated manually. Do not auto-spawn six browsers when placed.
        if (size.x < 1 || size.y < 1) return InteractionResult.PASS;

        if (size.x > CommonConfig.Screen.maxScreenSizeX || size.y > CommonConfig.Screen.maxScreenSizeY) {
            Util.toast(player, "tooBig", CommonConfig.Screen.maxScreenSizeX, CommonConfig.Screen.maxScreenSizeY);
            return InteractionResult.SUCCESS;
        }

        Vector3i err = Multiblock.check(world, pos, size, side);
        if (err != null) {
            Util.toast(player, "invalid", err.toString());
            return InteractionResult.SUCCESS;
        }

        boolean created = false;
        Log.info("Click-create path: te=%s screens=%d at %s side %s",
                te == null ? "null" : "BE", te == null ? -1 : te.screenCount(), pos.toString(), side);
        Log.info("Player %s (UUID %s) created a screen at %s of size %dx%d", player.getName(), player.getGameProfile().id().toString(), pos.toString(), size.x, size.y);

        if (te == null) {
            BlockPos bp = pos.toBlock();
            world.setBlockAndUpdate(bp, world.getBlockState(bp).setValue(hasTE, true));
            te = (ScreenBlockEntity) world.getBlockEntity(bp);
            created = true;
        }

        if (te == null) return InteractionResult.FAIL;
        ScreenData screen = te.addScreen(side, size, null, player, true);
        if (sneaking) new SetURLData(pos, side, screen.url).sendTo(sender);
        if (created && !world.isClientSide())
            Util.toast(player, ChatFormatting.AQUA, "screenCreated");

        return InteractionResult.SUCCESS;
    }

    /**
     * Called by setPlacedBy: scans all six faces for a complete rectangle of
     * screen blocks (2x2 or bigger) and turns it into a screen automatically,
     * so "just place the blocks" works without a right-click.
     */
    private static void tryAutoCreate(Level world, BlockPos position, Player player) {
        for (BlockSide side : BlockSide.values()) {
            Vector3i pos = new Vector3i(position);
            Multiblock.findOrigin(world, pos, side, null);

            Vector2i size = Multiblock.measure(world, pos, side);
            if (size.x < 2 && size.y < 2) // auto-create only when at least two blocks touch
                continue;

            if (size.x > CommonConfig.Screen.maxScreenSizeX || size.y > CommonConfig.Screen.maxScreenSizeY)
                continue;

            if (Multiblock.check(world, pos, size, side) != null)
                continue; //has holes / edges are not clean

            ScreenBlockEntity te = (ScreenBlockEntity) world.getBlockEntity(pos.toBlock());
            if (te != null && te.getScreen(side) != null)
                continue; //already a screen there

            Log.info("Auto-creating a screen at %s of size %dx%d", pos.toString(), size.x, size.y);

            if (te == null) {
                BlockPos bp = pos.toBlock();
                world.setBlockAndUpdate(bp, world.getBlockState(bp).setValue(hasTE, true));
                te = (ScreenBlockEntity) world.getBlockEntity(bp);
            }

            if (te != null) {
                te.addScreen(side, size, null, null, true);
                if (player != null)
                    Util.toast(player, ChatFormatting.AQUA, "screenCreated");
            }

            return; //one screen per placement is enough
        }
    }

    public static boolean hit2pixels(BlockSide side, BlockPos bpos, Vector3i pos, ScreenData scr, float hitX, float hitY, float hitZ, Vector2i dst) {
        if(side.right.x < 0)
            hitX -= 1.f;

        if(side.right.z < 0 || side == BlockSide.TOP || side == BlockSide.BOTTOM)
            hitZ -= 1.f;

        Vector3f rel = new Vector3f(hitX, hitY, hitZ);

        // this dot is acting as a "get distance from plane" where the plane is the edge of the screen
        float cx = rel.dot(side.right.toFloat()) - 2.f / 16.f;
        float cy = rel.dot(side.up.toFloat()) - 2.f / 16.f;
        float sw = ((float) scr.size.x) - 4.f / 16.f;
        float sh = ((float) scr.size.y) - 4.f / 16.f;

        cx /= sw;
        cy /= sh;

        if (cx >= 0.f && cx <= 1.0 && cy >= 0.f && cy <= 1.f) {
            if (side != BlockSide.BOTTOM)
                cy = 1.f - cy;

            switch (scr.rotation) {
                case ROT_90:
                    cy = 1.0f - cy;
                    break;

                case ROT_180:
                    cx = 1.0f - cx;
                    cy = 1.0f - cy;
                    break;

                case ROT_270:
                    cx = 1.0f - cx;
                    break;
            }

            cx *= (float) scr.resolution.x;
            cy *= (float) scr.resolution.y;

            if (scr.rotation.isVertical) {
                dst.x = (int) cy;
                dst.y = (int) cx;
            } else {
                dst.x = (int) cx;
                dst.y = (int) cy;
            }

            return true;
        }

        return false;
    }

    /************************************************* DESTRUCTION HANDLING *************************************************/

    private void onDestroy(Level world, BlockPos pos, Player ply) {
        if (!world.isClientSide()) {
            Vector3i bp = new Vector3i(pos);
            Multiblock.BlockOverride override = new Multiblock.BlockOverride(bp, Multiblock.OverrideAction.SIMULATE);

            for (BlockSide bs : BlockSide.values())
                destroySide(world, bp.clone(), bs, override, ply);
        }
    }

    private void destroySide(Level world, Vector3i pos, BlockSide side, Multiblock.BlockOverride override, Player
            source) {
        Multiblock.findOrigin(world, pos, side, override);
        BlockPos bp = pos.toBlock();
        BlockEntity te = world.getBlockEntity(bp);

        if (te instanceof ScreenBlockEntity) {
            // trace who is destroying screens (temporary diagnostics)
            Log.warning("destroySide: clearing screen at %s side %s", bp.toShortString(), side);
            ((ScreenBlockEntity) te).onDestroy(source);
            // 26.x KEEPS the block entity across same-block state changes, so
            // removing the block entity explicitly is required here; otherwise
            // a stale BE with a dead screen list gets saved to disk
            world.removeBlockEntity(bp);
            world.setBlock(bp, world.getBlockState(bp).setValue(hasTE, false), Block.UPDATE_ALL_IMMEDIATE); //Destroy tile entity.
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        onDestroy(level, pos, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
        if (!ctx.getLevel().isClientSide() && !ScreenData.canControl(ctx.getPlayer())) return null;
        return super.getStateForPlacement(ctx);
    }

    @Override
    public void setPlacedBy(Level world, @NotNull BlockPos pos, @NotNull BlockState
            state, @org.jetbrains.annotations.Nullable LivingEntity whoDidThisShit, @NotNull ItemStack stack) {
        if (world.isClientSide() || !(whoDidThisShit instanceof Player p) || !ScreenData.canControl(p)) return;

        Multiblock.BlockOverride override = new Multiblock.BlockOverride(new Vector3i(pos), Multiblock.OverrideAction.IGNORE);
        Vector3i[] neighbors = new Vector3i[6];

        neighbors[0] = new Vector3i(pos.getX() + 1, pos.getY(), pos.getZ());
        neighbors[1] = new Vector3i(pos.getX() - 1, pos.getY(), pos.getZ());
        neighbors[2] = new Vector3i(pos.getX(), pos.getY() + 1, pos.getZ());
        neighbors[3] = new Vector3i(pos.getX(), pos.getY() - 1, pos.getZ());
        neighbors[4] = new Vector3i(pos.getX(), pos.getY(), pos.getZ() + 1);
        neighbors[5] = new Vector3i(pos.getX(), pos.getY(), pos.getZ() - 1);

        for (Vector3i neighbor : neighbors) {
            if (world.getBlockState(neighbor.toBlock()).getBlock() instanceof ScreenBlock) {
                for (BlockSide bs : BlockSide.values())
                    destroySide(world, neighbor.clone(), bs, override, (whoDidThisShit instanceof Player) ? ((Player) whoDidThisShit) : null);
            }
        }

        // Auto-create: when the last block of a complete rectangle is placed,
        // the screen appears without any right-click (configurable).
        if (CommonConfig.Screen.autoCreateScreens && whoDidThisShit instanceof Player player && !world.isClientSide())
            tryAutoCreate(world, pos, player);
    }

    /************************************************* STUFF THAT'S UNLIKELY TO BE TOUCHED BUT NEEDS TO BE HERE *************************************************/

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(emitting) ? 15 : 0;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return state.getValue(emitting);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(hasTE) ? new ScreenBlockEntity(pos, state) : null;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(properties);
    }
}
