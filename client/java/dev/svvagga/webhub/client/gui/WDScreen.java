package dev.svvagga.webhub.client.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import dev.svvagga.webhub.client.gui.controls.Container;
import dev.svvagga.webhub.client.gui.controls.Control;
import dev.svvagga.webhub.client.gui.controls.Event;
import dev.svvagga.webhub.client.gui.loading.FillControl;
import dev.svvagga.webhub.client.gui.loading.GuiLoader;
import dev.svvagga.webhub.client.gui.loading.JsonOWrapper;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.server_bound.C2SMessageACQuery;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Bounds;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;
import org.jetbrains.annotations.Nullable;

public abstract class WDScreen extends Screen {
   public static WDScreen CURRENT_SCREEN = null;
   protected final ArrayList<Control> controls = new ArrayList<>();
   protected final ArrayList<Control> postDrawList = new ArrayList<>();
   private final HashMap<Class<? extends Event>, Method> eventMap = new HashMap<>();
   protected boolean quitOnEscape = true;
   protected boolean defaultBackground = true;
   protected int syncTicks = 40;
   private int syncTicksLeft = -1;

   public WDScreen(Component component) {
      super(component);
      Method[] methods = this.getClass().getMethods();

      for (Method m : methods) {
         if (m.getAnnotation(GuiSubscribe.class) != null) {
            if (!Modifier.isPublic(m.getModifiers())) {
               throw new RuntimeException("Found non public @GuiSubscribe");
            }

            Class<?>[] params = m.getParameterTypes();
            if (params.length != 1 || !Event.class.isAssignableFrom(params[0])) {
               throw new RuntimeException("Invalid parameters for @GuiSubscribe");
            }

            this.eventMap.put((Class<? extends Event>)params[0], m);
         }
      }
   }

   protected <T extends Control> T addControl(T ctrl) {
      this.controls.add(ctrl);
      return ctrl;
   }

   public int screen2DisplayX(int x) {
      double ret = (double)x / this.width * this.minecraft.getWindow().getWidth();
      return (int)ret;
   }

   public int screen2DisplayY(int y) {
      double ret = (double)y / this.height * this.minecraft.getWindow().getHeight();
      return (int)ret;
   }

   public int display2ScreenX(int x) {
      double ret = (double)x / this.minecraft.getWindow().getWidth() * this.width;
      return (int)ret;
   }

   public int display2ScreenY(int y) {
      double ret = (double)y / this.minecraft.getWindow().getHeight() * this.height;
      return (int)ret;
   }

   protected void centerControls() {
      Bounds bounds = Control.findBounds(this.controls);
      int diffX = (this.width - bounds.maxX - bounds.minX) / 2;
      int diffY = (this.height - bounds.maxY - bounds.minY) / 2;

      for (Control ctrl : this.controls) {
         int x = ctrl.getX();
         int y = ctrl.getY();
         ctrl.setPos(x + diffX, y + diffY);
      }
   }

   public void extractRenderState(GuiGraphicsExtractor poseStack, int mouseX, int mouseY, float ptt) {
      if (this.defaultBackground) {
         poseStack.fill(0, 0, this.width, this.height, -1072689136);
      }

      for (Control ctrl : this.controls) {
         ctrl.draw(poseStack, mouseX, mouseY, ptt);
      }

      for (Control ctrl : this.postDrawList) {
         ctrl.postDraw(poseStack, mouseX, mouseY, ptt);
      }
   }

   public boolean isInGameUi() {
      return true;
   }

   public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
   }

   public boolean charTyped(CharacterEvent e) {
      char codePoint = (char)e.codepoint();
      int modifiers = 0;
      boolean typed = false;

      for (Control ctrl : this.controls) {
         typed |= ctrl.keyTyped(codePoint, 0);
      }

      return typed;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      double mouseX = event.x();
      double mouseY = event.y();
      int button = event.buttonInfo().button();
      boolean clicked = false;
      Control clickedEl = null;

      for (Control ctrl : this.controls) {
         clicked = ctrl.mouseClicked(mouseX, mouseY, button);
         if (clicked) {
            clickedEl = ctrl;
            break;
         }
      }

      if (clicked) {
         for (Control control : this.controls) {
            if (control != clickedEl) {
               control.unfocus();
            }
         }
      }

      return clicked;
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      double mouseX = event.x();
      double mouseY = event.y();
      int button = event.buttonInfo().button();
      boolean mouseReleased = false;

      for (Control ctrl : this.controls) {
         mouseReleased = mouseReleased || ctrl.mouseReleased(mouseX, mouseY, button);
      }

      return mouseReleased;
   }

   public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
      double mouseX = event.x();
      double mouseY = event.y();
      int button = event.buttonInfo().button();
      boolean dragged = false;

      for (Control ctrl : this.controls) {
         dragged = dragged || ctrl.mouseClickMove(mouseX, mouseY, button, dragX, dragY);
      }

      return dragged;
   }

   protected void init() {
      CURRENT_SCREEN = this;
   }

   protected net.minecraft.client.gui.screens.TitleScreen titleParent;
   public WDScreen fromTitle(net.minecraft.client.gui.screens.TitleScreen title) {
      this.titleParent=title;
      return this;
   }

   public void onClose() {
      if (this.syncTicksLeft >= 0) {
         this.sync();
         this.syncTicksLeft = -1;
      }

      for (Control ctrl : this.controls) {
         ctrl.destroy();
      }

      CURRENT_SCREEN = null;
      if(titleParent!=null && minecraft.level==null)minecraft.setScreen(titleParent);
      else super.onClose();
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      double delta = verticalAmount;
      boolean scrolled = false;

      for (Control ctrl : this.controls) {
         scrolled = scrolled || ctrl.mouseScroll(mouseX, mouseY, delta);
      }

      return scrolled;
   }

   public void mouseMoved(double mouseX, double mouseY) {
      boolean moved = false;

      for (Control ctrl : this.controls) {
         moved = moved || ctrl.mouseMove(mouseX, mouseY);
      }

      super.mouseMoved(mouseX, mouseY);
   }

   public boolean keyPressed(KeyEvent e) {
      int keyCode = e.key();
      int scanCode = e.scancode();
      int modifiers = e.modifiers();
      boolean down = false;

      for (Control ctrl : this.controls) {
         down |= ctrl.keyDown(keyCode, scanCode, modifiers);
      }

      return this instanceof GuiKeyboard ? down : down || super.keyPressed(e);
   }

   public boolean keyReleased(KeyEvent e) {
      int keyCode = e.key();
      int scanCode = e.scancode();
      int modifiers = e.modifiers();
      boolean up = false;

      for (Control ctrl : this.controls) {
         up |= ctrl.keyUp(keyCode, scanCode, modifiers);
      }

      return up || super.keyReleased(e);
   }

   public Object actionPerformed(Event ev) {
      Method m = this.eventMap.get(ev.getClass());
      if (m != null) {
         try {
            return m.invoke(this, ev);
         } catch (IllegalAccessException var4) {
            Log.errorEx("Access to event %s of screen %s is denied", var4, new Object[]{ev.getClass().getSimpleName(), this.getClass().getSimpleName()});
         } catch (InvocationTargetException var5) {
            Log.errorEx("Event %s of screen %s failed", var5, new Object[]{ev.getClass().getSimpleName(), this.getClass().getSimpleName()});
         }
      }

      return null;
   }

   public <T extends Control> T getControlByName(String name) {
      for (Control ctrl : this.controls) {
         if (name.equals(ctrl.getName())) {
            return (T)ctrl;
         }

         if (ctrl instanceof Container) {
            Control ret = ((Container)ctrl).getByName(name);
            if (ret != null) {
               return (T)ret;
            }
         }
      }

      return null;
   }

   protected void addLoadCustomVariables(Map<String, Double> vars) {
   }

   public void loadFrom(Identifier resLoc) {
      try {
         JsonObject root = GuiLoader.getJson(resLoc);
         if (root == null) {
            throw new RuntimeException("Could not load GUI file " + resLoc.toString());
         }

         if (!root.has("controls") || !root.get("controls").isJsonArray()) {
            throw new RuntimeException("In GUI file " + resLoc.toString() + ": missing root 'controls' object.");
         }

         HashMap<String, Double> vars = new HashMap<>();
         vars.put("width", (double)this.width);
         vars.put("height", (double)this.height);
         vars.put("displayWidth", (double)this.minecraft.getWindow().getWidth());
         vars.put("displayHeight", (double)this.minecraft.getWindow().getHeight());
         this.addLoadCustomVariables(vars);

         for (JsonElement elem : root.get("controls").getAsJsonArray()) {
            this.controls.add(GuiLoader.create(new JsonOWrapper(elem.getAsJsonObject(), vars)));
         }

         Field[] fields = this.getClass().getDeclaredFields();

         for (Field f : fields) {
            f.setAccessible(true);
            FillControl fc = f.getAnnotation(FillControl.class);
            if (fc != null) {
               String name = fc.name().isEmpty() ? f.getName() : fc.name();
               Control ctrl = this.getControlByName(name);
               if (ctrl == null) {
                  if (fc.required()) {
                     throw new RuntimeException("In GUI file " + resLoc.toString() + ": missing required control " + name);
                  }
               } else {
                  if (!f.getType().isAssignableFrom(ctrl.getClass())) {
                     throw new RuntimeException("In GUI file " + resLoc.toString() + ": invalid type for control " + name);
                  }

                  try {
                     f.set(this, ctrl);
                  } catch (IllegalAccessException var14) {
                     if (fc.required()) {
                        throw new RuntimeException(var14);
                     }
                  }
               }
            }
         }

         if (root.has("center") && root.get("center").getAsBoolean()) {
            this.centerControls();
         }
      } catch (IOException var15) {
         var15.printStackTrace();
      }
   }

   public void resize(int width, int height) {
      for (Control ctrl : this.controls) {
         ctrl.destroy();
      }

      this.controls.clear();
      super.resize(width, height);
   }

   protected void requestAutocomplete(String beginning, boolean matchExact) {
      WDNetworkRegistry.INSTANCE.sendToServer(new C2SMessageACQuery(beginning, matchExact));
   }

   public void onAutocompleteResult(NameUUIDPair[] pairs) {
   }

   public void onAutocompleteFailure() {
   }

   protected void requestSync() {
      this.syncTicksLeft = this.syncTicks - 1;
   }

   protected boolean syncRequested() {
      return this.syncTicksLeft >= 0;
   }

   protected void abortSync() {
      this.syncTicksLeft = -1;
   }

   protected void sync() {
   }

   public void tick() {
      if (this.syncTicksLeft >= 0 && --this.syncTicksLeft < 0) {
         this.sync();
      }
   }

   public void drawItemStackTooltip(GuiGraphicsExtractor poseStack, ItemStack is, int x, int y) {
      poseStack.setTooltipForNextFrame(
         Screen.getTooltipFromItem(Minecraft.getInstance(), is).stream().map(c -> c.getVisualOrderText()).collect(Collectors.toList()), x, y
      );
   }

   public void drawTooltip(GuiGraphicsExtractor poseStack, List<String> lines, int x, int y) {
      poseStack.setTooltipForNextFrame(lines.stream().map(a -> FormattedCharSequence.forward(a, Style.EMPTY)).collect(Collectors.toList()), x, y);
   }

   public void requirePostDraw(Control ctrl) {
      if (!this.postDrawList.contains(ctrl)) {
         this.postDrawList.add(ctrl);
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public abstract boolean isForBlock(BlockPos var1, BlockSide var2);

   @Nullable
   public String getWikiPageName() {
      return null;
   }
}
