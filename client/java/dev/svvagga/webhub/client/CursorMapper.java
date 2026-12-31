package dev.svvagga.webhub.client;

import dev.svvagga.webhub.utilities.data.CefCursorType;

public class CursorMapper {
   public static int ordinalOf(int cefCursorId) {
      return switch (cefCursorId) {
         case 1 -> CefCursorType.CROSS.ordinal();
         case 2 -> CefCursorType.HAND.ordinal();
         case 3 -> CefCursorType.IBEAM.ordinal();
         case 4 -> CefCursorType.WAIT.ordinal();
         default -> CefCursorType.POINTER.ordinal();
         case 6 -> CefCursorType.EAST_RESIZE.ordinal();
         case 7 -> CefCursorType.NORTH_RESIZE.ordinal();
         case 8 -> CefCursorType.NORTHEAST_RESIZE.ordinal();
         case 9 -> CefCursorType.NORTHWEST_RESIZE.ordinal();
         case 10 -> CefCursorType.SOUTH_RESIZE.ordinal();
         case 11 -> CefCursorType.SOUTHEAST_RESIZE.ordinal();
         case 12 -> CefCursorType.SOUTHWEST_RESIZE.ordinal();
         case 13 -> CefCursorType.WEST_RESIZE.ordinal();
         case 14 -> CefCursorType.NORTHSOUTH_RESIZE.ordinal();
         case 15 -> CefCursorType.EASTWEST_RESIZE.ordinal();
         case 16 -> CefCursorType.NORTHEAST_SOUTHWEST_RESIZE.ordinal();
         case 17 -> CefCursorType.NORTHWEST_SOUTHEAST_RESIZE.ordinal();
         case 18 -> CefCursorType.COLUMN_RESIZE.ordinal();
         case 19 -> CefCursorType.ROW_RESIZE.ordinal();
         case 20 -> CefCursorType.MIDDLE_PAN.ordinal();
         case 21 -> CefCursorType.EAST_PAN.ordinal();
         case 22 -> CefCursorType.NORTH_PAN.ordinal();
         case 23 -> CefCursorType.NORTHEAST_PAN.ordinal();
         case 24 -> CefCursorType.NORTHWEST_PAN.ordinal();
         case 25 -> CefCursorType.SOUTH_PAN.ordinal();
         case 26 -> CefCursorType.SOUTHEAST_PAN.ordinal();
         case 27 -> CefCursorType.SOUTHWEST_PAN.ordinal();
         case 28 -> CefCursorType.WEST_PAN.ordinal();
         case 29 -> CefCursorType.MOVE.ordinal();
         case 30 -> CefCursorType.IBEAM.ordinal();
         case 34 -> CefCursorType.PROGRESS.ordinal();
         case 35 -> CefCursorType.NOT_ALLOWED.ordinal();
         case 38 -> CefCursorType.NOT_ALLOWED.ordinal();
         case 41 -> CefCursorType.GRAB.ordinal();
         case 42 -> CefCursorType.GRABBING.ordinal();
      };
   }
}
