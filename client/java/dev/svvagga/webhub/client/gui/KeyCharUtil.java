/*
 * Copyright (C) 2019 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.client.gui;

import org.lwjgl.glfw.GLFW;

import java.util.Optional;

/**
 * GLFW key name helper for keyboard driven screens (server terminal etc.).
 * Originally lived in the minePad GUI.
 */
public final class KeyCharUtil {

	private KeyCharUtil() {
	}

	public static Optional<Character> getChar(int keyCode, int scanCode) {
		String keystr = GLFW.glfwGetKeyName(keyCode, scanCode);
		if (keystr == null) {
			keystr = "\0";
		}
		if (keyCode == GLFW.GLFW_KEY_ENTER) {
			keystr = "\n";
		}
		if (keystr.isEmpty()) {
			return Optional.empty();
		}

		return Optional.of(keystr.charAt(keystr.length() - 1));
	}
}
