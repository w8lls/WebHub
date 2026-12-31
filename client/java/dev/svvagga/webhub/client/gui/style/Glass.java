package dev.svvagga.webhub.client.gui.style;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import dev.svvagga.webhub.client.gui.controls.TextField;
import java.util.Map;

/** Geometry is in GUI pixels, independent of resolution and font packs. */
public final class Glass {
    private Glass() {}
    public static String tr(String key) { return Component.translatable("webhub.ui." + key).getString(); }
    public static void select(TextField field) {
        field.focus();
        field.getMcField().moveCursorToEnd(false);
        field.getMcField().setHighlightPos(0);
    }

    public static void round(GuiGraphicsExtractor g,int x,int y,int w,int h,int color) {
        if(w<8 || h<8) { g.fill(x,y,x+w,y+h,color); return; }
        g.fill(x+3,y,x+w-3,y+1,color);
        g.fill(x+1,y+1,x+w-1,y+3,color);
        g.fill(x,y+3,x+w,y+h-3,color);
        g.fill(x+1,y+h-3,x+w-1,y+h-1,color);
        g.fill(x+3,y+h-1,x+w-3,y+h,color);
    }

    public static void panel(GuiGraphicsExtractor g,int x,int y,int w,int h) {
        round(g,x-2,y+2,w+4,h+2,0x42020719);
        round(g,x,y,w,h,0xEB7095C5);
        round(g,x+1,y+1,w-2,h-2,0xFF101A34);
        g.fillGradient(x+2,y+2,x+w-2,y+h-2,0xFB284673,0xFD100F26);
        g.fill(x+5,y+1,x+w-5,y+2,0x5495E7FF);
    }

    public static void field(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean active) {
        round(g,x,y,w,h,active?0xFF77E7FF:0xFF516D9A);
        round(g,x+1,y+1,w-2,h-2,0xFF09142B);
    }

    private static final Map<String,int[]> GLYPHS = Map.ofEntries(
        Map.entry("back",new int[]{0,0x20,0x60,0xc0,0x180,0x300,0x7ff,0x300,0x180,0xc0,0x60,0x20}),
        Map.entry("fwd",new int[]{0,0x80,0xc0,0x60,0x30,0x18,0x7ff,0x18,0x30,0x60,0xc0,0x80}),
        Map.entry("reload",new int[]{0,0x1f2,0x31a,0x40e,0x41e,0x400,0x400,0x402,0x402,0x204,0x18c,0xf8}),
        Map.entry("home",new int[]{0x40,0xe0,0x1b0,0x318,0x60c,0xc06,0x1a0b,0x208,0x2e8,0x2a8,0x2a8,0x3b8}),
        Map.entry("power",new int[]{0x40,0x40,0x148,0x244,0x442,0x442,0x402,0x402,0x204,0x108,0xf0}),
        Map.entry("close",new int[]{0,0,0x202,0x104,0x88,0x50,0x20,0x50,0x88,0x104,0x202}),
        Map.entry("min",new int[]{0,0,0,0,0,0,0x7ff,0x7ff}),
        Map.entry("screen",new int[]{0,0xffe,0x1001,0x1001,0x1001,0x1001,0x1001,0x1001,0x1001,0xffe,0x40,0x3f8}),
        Map.entry("settings",new int[]{0,0x100,0x380,0x1eff,0x380,0x100,0,0x10,0x38,0x1fef,0x38,0x10}),
        Map.entry("star",new int[]{0x40,0xe0,0xa0,0x110,0x1f1f,0x802,0x404,0x208,0x208,0x248,0x5b4,0x60c,0x404}),
        Map.entry("saved",new int[]{0x40,0xe0,0xe0,0x1f0,0x1fff,0xffe,0x7fc,0x3f8,0x3f8,0x3f8,0x7bc,0x70c,0x404}),
        Map.entry("go",new int[]{0,0x40,0x60,0x30,0x18,0xc,0x1ffe,0xc,0x18,0x30,0x60,0x40}),
        Map.entry("reset",new int[]{0,0,0x400,0x4f8,0x70c,0x602,0x7c2,2,2,0x204,0x18c,0xf8})
    );
    public static void icon(GuiGraphicsExtractor g,String id,int cx,int cy,int color) {
        int[] rows = GLYPHS.get(id);
        if(rows == null) return;
        for(int i=0;i<rows.length;i++) {
            int bits = rows[i];
            while(bits!=0) {
                int start=Integer.numberOfTrailingZeros(bits);
                int count=Integer.numberOfTrailingZeros(~(bits>>>start));
                g.fill(cx+7-start-count,cy-6+i,cx+7-start,cy-5+i,color);
                bits &= ~(((1<<count)-1)<<start);
            }
        }
    }
}
