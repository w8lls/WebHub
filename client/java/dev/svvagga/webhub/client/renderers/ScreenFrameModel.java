package dev.svvagga.webhub.client.renderers;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.*;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import dev.svvagga.webhub.block.ScreenBlock;

/** Neighbour mask follows the original WebHub 16 sprites. Evaluated at chunk bake,
 * so existing walls need no block state migration and the frame costs nothing per tick. */
public final class ScreenFrameModel extends WrapperBlockStateModel {
    private final Material.Baked[] masks = new Material.Baked[16];

    public static void register() {
        ModelLoadingPlugin.register(ctx -> ctx.modifyBlockModelAfterBake().register((model, context) ->
                context.state().getBlock() instanceof ScreenBlock
                  ? new ScreenFrameModel(model,context.baker()) : model));
    }
    private ScreenFrameModel(BlockStateModel model, ModelBaker baker) {
        super(model);
        for (int i=0;i<16;i++) {
            var mat = new Material(Identifier.fromNamespaceAndPath("webhub","block/screen"+i));
            masks[i]=baker.materials().get(mat, () -> "WebHub frame");
        }
    }

    @Override public Object createGeometryKey(BlockAndTintGetter world, BlockPos pos, BlockState state, RandomSource random) {
        return null;
    }
    private static int edge(BlockAndTintGetter world, BlockPos pos, Direction d, int bit) {
        return world.getBlockState(pos.relative(d)).getBlock() instanceof ScreenBlock ? 0 : bit;
    }
    @Override public void emitQuads(QuadEmitter out, BlockAndTintGetter world, BlockPos pos, BlockState state,
                                    RandomSource random, Predicate<Direction> cull) {
        out.pushTransform(q -> {
            Direction face = q.lightFace();
            boolean flat = face.getAxis() == Direction.Axis.Y;
            Direction right = flat ? Direction.EAST : face.getCounterClockWise();
            Direction top = flat ? (face==Direction.UP ? Direction.NORTH : Direction.SOUTH) : Direction.UP;
            int mask = edge(world,pos,top.getOpposite(),1) | edge(world,pos,right,2)
                    | edge(world,pos,top,4) | edge(world,pos,right.getOpposite(),8);
            q.materialBake(masks[mask], MutableQuadView.BAKE_LOCK_UV);
            return true;
        });
        try { super.emitQuads(out,world,pos,state,random,cull); }
        finally { out.popTransform(); }
    }
}
