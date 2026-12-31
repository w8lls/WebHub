package dev.svvagga.webhub.client.renderers;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.resources.Identifier;
import dev.svvagga.webhub.client.*;
import dev.svvagga.webhub.utilities.browser.ScreenSamplersAccess;

/** One shared mesh, bound to the existing tab or a nearby public player. */
public final class MinePadRenderer {
    private static final RenderType SHELL=RenderTypes.entityCutout(Identifier.fromNamespaceAndPath("webhub","textures/item/pad_material.png"));
    private static final java.util.Map<Identifier,RenderType> surfaces=new java.util.HashMap<>();
    public static void forget(Identifier id){surfaces.remove(id);}
    private static final float[] X={-.46f,.46f,.5f,.5f,.46f,-.46f,-.5f,-.5f};
    private static final float[] Y={-.295f,-.295f,-.255f,.255f,.295f,.295f,.255f,-.255f};

    public static void submit(PoseStack ps,SubmitNodeCollector collector,net.minecraft.client.player.AbstractClientPlayer player,float equip,float swing,int light) {
        MinePad.drawn();
        ps.pushPose();
        float bob=(float)Math.sin(Math.sqrt(swing)*Math.PI);
        float aspect=(float)Minecraft.getInstance().getWindow().getWidth()/Minecraft.getInstance().getWindow().getHeight();
        float size=.91f*Math.min(1,aspect/1.53f);
        ps.translate(0,-.086f-equip*.65f+.026f*bob,-.84f);
        ps.mulPose(Axis.XP.rotationDegrees(-10+4*bob));
        ps.scale(size,size,size);
        if(!player.isInvisible()){
            var renderer=Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(player);
            var skin=player.getSkin().body().texturePath();
            for(int side:new int[]{-1,1}){
                ps.pushPose();
                ps.translate(side*.549f,-.070f,.014f);
                ps.mulPose(Axis.YP.rotationDegrees(180));
                ps.mulPose(Axis.ZP.rotationDegrees(-side*13));
                ps.mulPose(Axis.XP.rotationDegrees(48));
                ps.scale(.8f,.8f,.8f);
                ps.translate(side*.37f,-.657f,0);
                if(side>0)renderer.renderRightHand(ps,collector,light,skin,player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE));
                else renderer.renderLeftHand(ps,collector,light,skin,player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE));
                ps.popPose();
            }
        }
        float angle=180*turn(player);
        ps.mulPose(Axis.XP.rotationDegrees(angle));
        var matrix=ps.last().pose();
        boolean front=matrix.transformDirection(0,0,1,new org.joml.Vector3f())
                .dot(matrix.transformPosition(0,0,.013f,new org.joml.Vector3f()))<0;
        surface(ps,collector,light,MinePad.powered(),front?OverlayBrowser.PAD.get():null);
        ps.mulPose(Axis.ZP.rotationDegrees(180));
        back(ps,collector,light);
        ps.popPose();
    }
    // Per-player interpolation. A reversal continues from the current angle.
    // The local view and a remote view use the same picture grant as the menu.
    private static final java.util.Map<net.minecraft.world.entity.player.Player,Turn> turns=new java.util.WeakHashMap<>();
    private static final class Turn {
        long time=System.nanoTime();
        float fraction;
        boolean target;
    }
    public static float turn(net.minecraft.world.entity.player.Player player) {
        boolean show=player==Minecraft.getInstance().player ? TabletAudio.showing() : TabletViews.showing(player);
        Turn state=turns.computeIfAbsent(player,k->new Turn());
        long now=System.nanoTime();
        float step=(now-state.time)/600_000_000f;
        state.time=now;
        state.fraction=Math.clamp(state.fraction+(state.target?step:-step),0f,1f);
        state.target=show;
        float f=state.fraction;
        return f*f*(3-2*f);
    }

    public static void held(PoseStack ps,SubmitNodeCollector out,int light,net.minecraft.world.entity.player.Player user,
                            net.minecraft.client.model.player.PlayerModel model){
        float progress=turn(user);
        // Hinge runs between both wrists. Use the actual posed shoulder pivots
        // so the hold follows sneaking and the slim and standard player models.
        model.root().translateAndRotate(ps);
        var r=model.rightArm;
        var l=model.leftArm;
        float sin=(float)Math.sin(r.xRot),cos=(float)Math.cos(r.xRot);
        ps.translate((r.x+l.x)/32f,(r.y+l.y)/32f+.598f*cos+.102f*sin,
                     (r.z+l.z)/32f+.598f*sin-.102f*cos);
        float tilt=21+159*progress;
        ps.mulPose(Axis.XP.rotationDegrees(tilt));
        // Auto-orient screen content and lettering when the tablet flips.
        if(tilt<90)ps.mulPose(Axis.ZP.rotationDegrees(180));
        ps.scale(.78f,.78f,.78f);
        ps.translate(0,0,.013f);

        // Only submit the emissive quad on the front. Its pipeline is double sided.
        var m=ps.last().pose();
        var normal=m.transformDirection(0,0,1,new org.joml.Vector3f());
        boolean front=normal.dot(m.transformPosition(0,0,.013f,new org.joml.Vector3f()))<0;
        boolean self=user==Minecraft.getInstance().player;
        var b=!front?null:self?OverlayBrowser.PAD.get():TabletViews.visible(user);
        boolean on=self?MinePad.powered():b!=null;
        if(self&&on&&front)MinePad.drawn();
        surface(ps,out,light,on,b);
        back(ps,out,light);
    }

    private static void back(PoseStack ps,SubmitNodeCollector out,int light){

        ps.translate(0,0,-.034f);
        ps.mulPose(Axis.YP.rotationDegrees(180));
        out.submitCustomGeometry(ps,SHELL,(pose,vc)->{
            for(int i=0;i<8;i++){
                int j=(i+1)&7;
                rim(vc,pose,i,j,1,0,.968f,.007f,0xFF889DB3,light);
                rim(vc,pose,i,j,.968f,.007f,0,.007f,0xFF344359,light);
            }
            for(int row=0;row<LOGO.length;row++)for(int col=0;col<LOGO[row].length();col++)
                if(LOGO[row].charAt(col)=='#')
                    rect(vc,pose,(col-8)*.023f,(3-row)*.023f,.0232f,.0232f,.009f,0xFFE1EFFB,light);
        });
    }
    public static void preview(net.minecraft.client.gui.GuiGraphicsExtractor gui){
        if(!MinePad.visible() || !TabletAudio.showing() || Minecraft.getInstance().screen!=null)return;
        MinePad.drawn();
        var crop=TabletAudio.preview();
        var b=OverlayBrowser.PAD.get();
        if(crop==null || b==null || !b.hasPaintedFrame() || b.getTextureId()==null)return;
        int w=Math.round(crop.width()*10000),h=Math.round(crop.height()*10000);
        float aspect=b.imageAspect()*w/h;
        int width=Math.max(1,Math.round(Math.min(gui.guiWidth()*.23f,gui.guiHeight()*.26f*aspect)));
        int height=Math.max(1,Math.round(width/aspect));
        int left=gui.guiWidth()-width-6;
        gui.fill(left-2,4,left+width+2,height+8,0xff121924);
        gui.fill(left,5,left+width,6,0xff67f6d6);
        gui.pose().pushMatrix();
        gui.pose().translate(left,6);
        gui.pose().scale((float)width/w,(float)height/h);
        gui.blit(RenderPipelines.GUI_TEXTURED,b.getTextureId(),0,0,crop.x()*10000,crop.y()*10000,w,h,10000,10000);
        gui.pose().popMatrix();
    }
    private static final String[] LOGO={
        ".####.#...#..####",
        "#.....#...#.#....",
        "#.....#...#.#....",
        ".###..#...#.#.###",
        "....#.#...#.#...#",
        "....#..#.#..#...#",
        "####....#....###."
    };
    private static void surface(PoseStack ps,SubmitNodeCollector collector,int light,boolean on,dev.svvagga.webhub.utilities.browser.WDClientBrowser b){
        collector.submitCustomGeometry(ps,SHELL,(pose,vc)->{
            // A rounded octagonal aluminium rim with dark glass inset and a raised edge.
            for(int i=0;i<8;i++){
                int j=(i+1)&7;
                rim(vc,pose,i,j,1,-.034f,1,0,0xFF3B495E,light);
                rim(vc,pose,i,j,1,0,.988f,.007f,i<4?0xFF89A2BC:0xFFDAE9F9,light);
                rim(vc,pose,i,j,.988f,.007f,.974f,.009f,0xFF425368,light);
                rim(vc,pose,i,j,.974f,.009f,0,.009f,0xFF111721,light);
            }
            rect(vc,pose,0,0,.924f,.510f,.011f,0xFF030507,light);
            rect(vc,pose,0,-.268f,.128f,.004f,.012f,0xFF93A9BE,light);
            rect(vc,pose,0,.271f,.012f,.012f,.012f,0xFF3C4B62,light);
            rect(vc,pose,.029f,.271f,.006f,.006f,.012f,on?0xFF67F6D6:0xFF20273C,15728880);
        });

        if(on && b!=null && b.hasPaintedFrame() && b.getTextureId()!=null && !(Minecraft.getInstance().screen instanceof dev.svvagga.webhub.client.gui.GuiBrowserOverlay)){
            Identifier id=b.getTextureId();
            RenderType glass=surfaces.computeIfAbsent(id,key->RenderType.create("webhub_pad",RenderSetup.builder(RenderPipelines.ENTITY_TRANSLUCENT_EMISSIVE)
                    .withTexture("Sampler0",id,ScreenSamplersAccess::plain).createRenderSetup()));
            float ratio=b.imageAspect();
            float w=Math.min(.924f,ratio*.510f),h=w/ratio;
            collector.submitCustomGeometry(ps,glass,(pose,vc)->rect(vc,pose,0,0,w,h,.013f,0xFFFFFFFF,15728880));
        }
    }
    private static void v(VertexConsumer vc,PoseStack.Pose p,float x,float y,float z,float u,float v,int color,int light){
        vc.addVertex(p,x,y,z).setColor(color).setUv(u,v).setOverlay(655360).setLight(light).setNormal(p,0,0,1);
    }
    private static void rect(VertexConsumer vc,PoseStack.Pose p,float x,float y,float w,float h,float z,int color,int light){
        v(vc,p,x-w/2,y-h/2,z,0,1,color,light);
        v(vc,p,x+w/2,y-h/2,z,1,1,color,light);
        v(vc,p,x+w/2,y+h/2,z,1,0,color,light);
        v(vc,p,x-w/2,y+h/2,z,0,0,color,light);
    }
    private static void rim(VertexConsumer vc,PoseStack.Pose p,int i,int j,float a,float z,float b,float z2,int color,int light){
        v(vc,p,X[i]*a,Y[i]*a,z,0,0,color,light);v(vc,p,X[j]*a,Y[j]*a,z,1,0,color,light);
        v(vc,p,X[j]*b,Y[j]*b,z2,1,1,color,light);v(vc,p,X[i]*b,Y[i]*b,z2,0,1,color,light);
    }
}
