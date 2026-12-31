package dev.svvagga.webhub.utilities.browser;

import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.utilities.data.BlockSide;

public interface WDBrowser {
   void setBe(ScreenBlockEntity var1, BlockSide var2);

   ScreenBlockEntity getBe();

   BlockSide getSide();

   void loadURL(String var1);

   void executeJavaScript(String var1, String var2, int var3);

   void runJS(String var1, String var2);

   boolean isPageLoading();

   void resize(int var1, int var2);

   void setFocus(boolean var1);

   void close(boolean var1);

   String getURL();

   void sendMouseMove(int var1, int var2);

   void sendMousePress(int var1, int var2, int var3);

   void sendMouseRelease(int var1, int var2, int var3);

   void sendMouseScroll(int var1, int var2, double var3);

   void sendKeyPress(int var1, int var2, int var3);

   void sendKeyRelease(int var1, int var2, int var3);

   void sendKeyTyped(char var1, int var2);

   int getCursorOrdinal();
}
