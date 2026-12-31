package dev.svvagga.webhub.client.renderers;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.entity.ScreenData;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.browser.ScreenSamplersAccess;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector3f;
import dev.svvagga.webhub.utilities.math.Vector3i;

public class ScreenRenderer implements BlockEntityRenderer<ScreenBlockEntity, ScreenRenderer.State> {

   private static RenderPipeline screenPipeline;
   private static final Map<Identifier, RenderType> renderTypes = new HashMap<>();
   private static final Map<Identifier, RenderType> shaderTypes = new HashMap<>();
   private static final java.util.function.BooleanSupplier shaderActive = shaderCheck();
   private static java.util.function.BooleanSupplier shaderCheck(){
      if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris"))return ()->false;
      try{
         var api=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
         var instance=api.getMethod("getInstance").invoke(null);
         var check=api.getMethod("isShaderPackInUse");
         return ()->{
            try{return Boolean.TRUE.equals(check.invoke(instance));}
            catch(ReflectiveOperationException ex){return true;}
         };
      }catch(ReflectiveOperationException | LinkageError e){return ()->true;}
   }

   public static void forget(Identifier id) { renderTypes.remove(id); shaderTypes.remove(id); }
   public static void refreshTextures() {
      renderTypes.clear();shaderTypes.clear();
      for (var b : dev.svvagga.webhub.utilities.browser.WDBrowsers.liveBrowsers())
         b.refreshTexture();
   }

   /**
    * beta-23: re-applies the browser quality factor to every live in-world
    * screen browser and re-resizes them, so the "Качество браузера" slider
    * takes effect immediately (Chromium repaints at the new resolution).
    */
   public static void resizeAllForQuality() {
      try {
         var proxy = (dev.svvagga.webhub.client.ClientProxy) dev.svvagga.webhub.WebHub.PROXY;
         var list = new java.util.ArrayList<>(proxy.getScreens());

         for (var tes : list) {
            for (int i = 0; i < tes.screenCount(); i++) {
               var scr = tes.getScreen(i);
               if (scr == null || !(scr.browser instanceof dev.svvagga.webhub.utilities.browser.WDClientBrowser wd))
                  continue;

               try {
                  if (scr.rotation.isVertical)
                     wd.resize(scr.resolution.y, scr.resolution.x);
                  else
                     wd.resize(scr.resolution.x, scr.resolution.y);
               } catch (Throwable t) {
                  // cosmetic; keep going through the remaining screens
               }
            }
         }
      } catch (Throwable t) {
         // not on the client / screens list unavailable: ignore
      }
   }

   private static RenderPipeline screenPipeline() {
      if (screenPipeline == null) {
         screenPipeline = RenderPipeline.builder(new Snippet[]{RenderPipelines.ENTITY_EMISSIVE_SNIPPET})
            .withLocation(Identifier.fromNamespaceAndPath("webhub", "pipeline/screen"))
            .withShaderDefine("NO_OVERLAY")
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withFragmentShader(Identifier.fromNamespaceAndPath("webhub", "screen"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withCull(false)
            .build();
      }

      return screenPipeline;
   }
   private int submitDiagCount;
   private int extractDiagCount;
   private final Vector3f mid = new Vector3f();
   private final Vector3i tmpi = new Vector3i();
   private final Vector3f tmpf = new Vector3f();

   private static RenderType renderTypeFor(Identifier textureId,boolean shader) {
      // Iris recognizes the standard cutout block entity pass. Do not send
      // shader parameters as RGBA into a pack's fragment program.
      if(shader)return shaderTypes.computeIfAbsent(textureId,
             net.minecraft.client.renderer.rendertype.RenderTypes::entityCutout);
      RenderPipeline pl = screenPipeline();
      var map = renderTypes;
      return map.computeIfAbsent(
         textureId,
         id -> RenderType.create(
            "webhub_screen_" + id.getPath(),
            RenderSetup.builder(pl).withTexture("Sampler0", id, ScreenSamplersAccess::browser).createRenderSetup()
         )
      );
   }

   public ScreenRenderer.State createRenderState() {
      return new ScreenRenderer.State();
   }

   @Override public int getViewDistance() { return 160; }

   public boolean shouldRenderOffScreen() {
      return true;
   }

   public void extractRenderState(ScreenBlockEntity te, ScreenRenderer.State state, float partialTick, Vec3 cameraPos, CrumblingOverlay crumbling) {
      BlockEntityRenderState.extractBase(te, state, crumbling);
      if ((Boolean.getBoolean("wd.autotest") || "1".equals(System.getenv("WD_AUTOTEST"))) && this.extractDiagCount++ % 200 == 0) {
         Log.info("ScreenRenderer.extractRenderState called #" + this.extractDiagCount + " screens=" + te.screenCount(), new Object[0]);
      }

      state.screens.clear();
      // The full-window web overlay covers the entire scene. Preserve the audio clock,
      // but let the visibility sweep suspend the underlying compositor and GPU uploads.
      if(net.minecraft.client.Minecraft.getInstance().screen instanceof dev.svvagga.webhub.client.gui.GuiBrowserOverlay)return;
      var pos = te.getBlockPos();
      double dx = pos.getX()+.5-cameraPos.x, dy = pos.getY()+.5-cameraPos.y, dz = pos.getZ()+.5-cameraPos.z;
      double d2 = WebHub.PROXY.distanceTo(te, cameraPos);
      if (d2 <= WebHub.INSTANCE.loadDistance2) {
         var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
         var frustum = camera.getCullFrustum();
         for (int i = 0; i < te.screenCount(); i++) {
            ScreenData scr = te.getScreen(i);
            var n = scr.side.forward;
            if (dx*n.x + dy*n.y + dz*n.z > -.48) continue;
            var right = scr.side.right;
            var up = scr.side.up;
            int w = scr.size.x-1, h = scr.size.y-1;
            if (frustum != null && !frustum.isVisible(new net.minecraft.world.phys.AABB(pos)
                  .expandTowards(right.x*w + up.x*h, right.y*w + up.y*h, right.z*w + up.z*h))) continue;
            Identifier texId = null;
            WDClientBrowser clientBrowser = null;
            {
               if (scr.browser == null) scr.createBrowser(te, true);
               if (scr.browser instanceof WDClientBrowser cb) {
                  cb.markRendered();
                  cb.setDistance(d2, scr.pictureFade);
                  texId = cb.getTextureId();
                  clientBrowser = cb;
                  scr.mouseType = cb.getCursorOrdinal();
               }
            }

            if (texId != null) {
               ScreenRenderer.ScreenView view = new ScreenRenderer.ScreenView();
               view.texId = texId;
               view.browser = clientBrowser;
               view.detail = clientBrowser.detail();
               view.side = scr.side;
               view.sizeX = scr.size.x;
               view.sizeY = scr.size.y;
               view.rotation = scr.rotation;
               view.turnOnTime = scr.turnOnTime;
               this.tmpi.set(scr.side.right);
               this.tmpi.mul(scr.size.x);
               this.tmpi.addMul(scr.side.up, scr.size.y);
               this.tmpf.set(this.tmpi);
               this.mid.set(0.5F, 0.5F, 0.5F);
               this.mid.addMul(this.tmpf, 0.5F);
               this.tmpf.set(scr.side.left);
               this.mid.addMul(this.tmpf, 0.5F);
               this.tmpf.set(scr.side.down);
               this.mid.addMul(this.tmpf, 0.5F);
               view.midX = this.mid.x;
               view.midY = this.mid.y;
               view.midZ = this.mid.z;
               float sw = scr.size.x * 0.5F - 0.125F;
               float sh = scr.size.y * 0.5F - 0.125F;
               if (scr.rotation.isVertical) {
                  float tmp = sw;
                  sw = sh;
                  sh = tmp;
               }

               view.sw = sw;
               view.sh = sh;
               state.screens.add(view);
            }
         }
      }
   }

   public void submit(ScreenRenderer.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
      long now = System.currentTimeMillis();
      if ((Boolean.getBoolean("wd.autotest") || "1".equals(System.getenv("WD_AUTOTEST"))) && this.submitDiagCount < 3) {
         this.submitDiagCount++;
         Log.info(
            "ScreenRenderer.submit: views="
               + state.screens.size()
               + (
                  state.screens.isEmpty()
                     ? ""
                     : " tex=" + state.screens.get(0).texId + " size=" + state.screens.get(0).sizeX + "x" + state.screens.get(0).sizeY
               ),
            new Object[0]
         );
      }

      for (ScreenRenderer.ScreenView view : state.screens) {
         poseStack.pushPose();
         poseStack.translate(view.midX, view.midY, view.midZ);
         switch (view.side) {
            case BOTTOM:
               poseStack.mulPose(Axis.XP.rotationDegrees(90));
               break;
            case TOP:
               poseStack.mulPose(Axis.XN.rotationDegrees(90));
               break;
            case NORTH:
               poseStack.mulPose(Axis.YN.rotationDegrees(180.0F));
            case SOUTH:
            default:
               break;
            case WEST:
               poseStack.mulPose(Axis.YN.rotationDegrees(90.0F));
               break;
            case EAST:
               poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
         }

         float ft = Math.clamp((float)(now - view.turnOnTime) / 100.0F, 0.0F, 1.0F);
         if (ft < 1.0F) {
            poseStack.scale(ft, ft, 1.0F);
         }

         if (!view.rotation.isNull) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(view.rotation.angle));
         }

         float sw = view.sw;
         float sh = view.sh;
         Identifier texId = view.texId;
         if (texId != null) {
            int light = 15728880;
            // beta-22: brightness lives in the shader now (see screenPipeline()).
            // One quad, full vertex color - no additive boost pass.
            boolean shader=shaderActive.getAsBoolean();
            collector.submitCustomGeometry(poseStack, renderTypeFor(texId,shader), (pose, consumer) -> {
               vertex(consumer, pose, shader?-1:view.detail, -sw, -sh, 0.505F, 0.0F, 1.0F);
               vertex(consumer, pose, shader?-1:view.detail, sw, -sh, 0.505F, 1.0F, 1.0F);
               vertex(consumer, pose, shader?-1:view.detail, sw, sh, 0.505F, 1.0F, 0.0F);
               vertex(consumer, pose, shader?-1:view.detail, -sw, sh, 0.505F, 0.0F, 0.0F);
            });
         }

         poseStack.popPose();
      }
   }

   private static void vertex(VertexConsumer consumer, Pose pose, int detail, float x, float y, float z, float u, float v) {
      consumer.addVertex(pose, x, y, z)
         .setUv(u, v)
         // Per-vertex bytes carry exact percentages without compiling hundreds of shader variants.
         .setColor(detail<0 ? 0xFFFFFFFF : ((detail&255)<<24)|((ClientConfig.screenBrightness&255)<<16)|
                    ((ClientConfig.screenBrightness>>8)<<8)|ClientConfig.screenContrast)
         .setOverlay(detail<0?655360:0)
         .setLight(15728880)
         .setNormal(pose, 0.0F, 0.0F, 1.0F);
   }

   public static class ScreenView {
      public Identifier texId;
      public int detail;
      public WDClientBrowser browser;
      public BlockSide side;
      public int sizeX;
      public int sizeY;
      public Rotation rotation;
      public long turnOnTime;
      public float sw;
      public float sh;
      public float midX;
      public float midY;
      public float midZ;
   }

   public static class State extends BlockEntityRenderState {
      public final List<ScreenRenderer.ScreenView> screens = new ArrayList<>();
   }
}
