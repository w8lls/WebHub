package dev.svvagga.webhub.utilities.data;

/**
 * Copy of the CefCursorType ordinals the cursors.png sheet is built around.
 * dev.svvagga.webhub.utilities.data.CefCursorType is not part of the released jcef-api build that
 * mcef-modern ships, so the mod carries its own copy.
 */
public enum CefCursorType {
	POINTER,
	CROSS,
	HAND,
	IBEAM,
	WAIT,
	PROGRESS,
	LEAF,
	NOT_ALLOWED,
	MOVE,
	NORTH_RESIZE,
	SOUTH_RESIZE,
	EAST_RESIZE,
	WEST_RESIZE,
	NORTHEAST_RESIZE,
	NORTHWEST_RESIZE,
	SOUTHEAST_RESIZE,
	SOUTHWEST_RESIZE,
	EASTWEST_RESIZE,
	NORTHSOUTH_RESIZE,
	NORTHEAST_SOUTHWEST_RESIZE,
	NORTHWEST_SOUTHEAST_RESIZE,
	COLUMN_RESIZE,
	ROW_RESIZE,
	MIDDLE_PAN,
	EAST_PAN,
	WEST_PAN,
	NORTH_PAN,
	SOUTH_PAN,
	NORTHEAST_PAN,
	NORTHWEST_PAN,
	SOUTHEAST_PAN,
	SOUTHWEST_PAN,
	GRAB,
	GRABBING;

	public static CefCursorType fromId(int id) {
		return values()[Math.floorMod(id, values().length)];
	}
}
