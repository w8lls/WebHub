/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.client.gui.controls;

public abstract class Event<T extends Control> {

    protected T source;

    public T getSource() {
        return source;
    }
}
