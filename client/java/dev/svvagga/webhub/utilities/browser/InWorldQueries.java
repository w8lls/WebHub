package dev.svvagga.webhub.utilities.browser;

import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.utilities.browser.handlers.js.queries.GetSizeQuery;
import dev.svvagga.webhub.utilities.data.BlockSide;

public class InWorldQueries {
   private static final GetSizeQuery getSize = new GetSizeQuery();

   public static void attach(ScreenBlockEntity blockEntity, BlockSide side, WDClientBrowser browser) {
      browser.setBe(blockEntity, side);
      browser.queryHandlers().put(getSize.getName(), getSize);
   }
}
