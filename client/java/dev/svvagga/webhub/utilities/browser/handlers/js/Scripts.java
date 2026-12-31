package dev.svvagga.webhub.utilities.browser.handlers.js;

import java.io.InputStream;
import java.lang.reflect.Field;
import dev.svvagga.webhub.utilities.browser.handlers.DisplayHandler;

public class Scripts {
   private static int index = 1;
   @FileName("assets/webhub/js/pointer_lock.js")
   public static final String POINTER_LOCK = get();
   @FileName("assets/webhub/js/mouse_event.js")
   public static final String MOUSE_EVENT = get();
   @FileName("assets/webhub/js/query_element.js")
   public static final String QUERY_ELEMENT = get();

   private static String get() {
      Field field = Scripts.class.getDeclaredFields()[index++];
      FileName name = field.getAnnotation(FileName.class);

      try {
         InputStream is = DisplayHandler.class.getClassLoader().getResourceAsStream(name.value());
         String text = new String(is.readAllBytes());
         is.close();
         return text;
      } catch (Throwable var4) {
         throw new RuntimeException(var4);
      }
   }
}
