package com.straykdr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * All version-sensitive Minecraft calls live in this one file.
 * If a future version renames something, this is the only place to fix.
 * (26.2+: Minecraft.setScreen -> setScreenAndShow, Minecraft.screen -> gui.screen())
 */
final class Compat {
    private Compat() { }

    static Screen currentScreen(Minecraft mc) { return mc.gui.screen(); }

    static void openScreen(Minecraft mc, Screen screen) { mc.setScreenAndShow(screen); }
}
