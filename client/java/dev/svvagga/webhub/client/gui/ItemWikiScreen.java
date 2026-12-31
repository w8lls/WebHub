package dev.svvagga.webhub.client.gui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import dev.svvagga.webhub.item.ItemUpgrade;

public class ItemWikiScreen extends Screen {
   private final ItemStack stack;
   private final List<FormattedCharSequence> lines = new ArrayList<>();

   public ItemWikiScreen(ItemStack stack) {
      super(Component.translatable("webhub.wiki.title"));
      this.stack = stack;
   }

   protected void init() {
      int wrap = Math.min(this.width - 80, 300);
      this.lines.clear();
      if (this.stack.getItem() instanceof ItemUpgrade up) {
         this.addLine(Component.translatable("webhub.wiki.upgrade", new Object[]{up.type.wikiName}), wrap);
      } else if (this.stack.getItem() instanceof BlockItem) {
         this.addLine(Component.translatable("webhub.wiki.block"), wrap);
      }

      this.addLine(Component.translatable("webhub.wiki.about1"), wrap);
      this.addLine(Component.translatable("webhub.wiki.about2"), wrap);
      this.addLine(Component.translatable("webhub.wiki.about3"), wrap);
   }

   private void addLine(Component c, int wrap) {
      this.lines.addAll(this.font.split(c, wrap));
      this.lines.add(FormattedCharSequence.EMPTY);
   }

   public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float ptt) {
      gg.fill(0, 0, this.width, this.height, -1072689136);
      int y = Math.max(28, this.height / 2 - this.lines.size() * 9 / 2);
      gg.centeredText(this.font, this.title, this.width / 2, y - 22, -14264);
      gg.centeredText(this.font, this.stack.getHoverName(), this.width / 2, y - 10, -1);

      for (FormattedCharSequence l : this.lines) {
         gg.text(this.font, l, 40, y, -2039584);
         y += 9;
      }

      gg.text(this.font, Component.translatable("webhub.wiki.close"), 40, this.height - 20, -8355712);
   }

   public boolean isPauseScreen() {
      return false;
   }
}
