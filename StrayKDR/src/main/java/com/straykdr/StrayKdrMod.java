package com.straykdr;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.straykdr.ModConfig.Side;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.Locale;

public class StrayKdrMod implements ClientModInitializer {
    public static ModConfig CONFIG;
    public static final WarTracker WAR = new WarTracker();
    private static KeyMapping openKey;
    private static boolean openNext;

    @Override
    public void onInitializeClient() {
        CONFIG = ModConfig.load();
        ChatParser.compile();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("straykdr", "main"));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.straykdr.open", InputConstants.Type.KEYSYM, InputConstants.KEY_K, category));

        // Server messages (death messages usually arrive as system messages) + normal player chat
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) ChatParser.handle(msg.getString()); });
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, ts) -> ChatParser.handle(msg.getString()));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openKey.consumeClick()) openNext = true;
            GuildLookup.tick(mc);
            if (openNext && Compat.currentScreen(mc) == null) { openNext = false; Compat.openScreen(mc, new WarScreen()); }
        });

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> GuildLookup.onScreen(mc, screen));

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath("straykdr", "war_hud"), (g, tick) -> renderHud(g));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, reg) -> dispatcher.register(
            ClientCommandManager.literal("kdr")
                .executes(c -> { openNext = true; return 1; })
                .then(ClientCommandManager.literal("reset").executes(c -> {
                    WAR.reset(); say("War stats reset."); return 1; }))
                .then(ClientCommandManager.literal("debug").executes(c -> {
                    CONFIG.debug = !CONFIG.debug; CONFIG.save();
                    say("Debug " + (CONFIG.debug ? "ON - raw chat lines will be printed" : "OFF")); return 1; }))
                .then(ClientCommandManager.literal("hud").executes(c -> {
                    CONFIG.hud = !CONFIG.hud; CONFIG.save();
                    say("HUD " + (CONFIG.hud ? "ON" : "OFF")); return 1; }))
                .then(ClientCommandManager.literal("reload").executes(c -> {
                    CONFIG = ModConfig.load(); ChatParser.compile(); say("Config reloaded."); return 1; }))
                .then(ClientCommandManager.literal("ally").then(
                    ClientCommandManager.argument("clan", StringArgumentType.word()).executes(c -> {
                        String clan = StringArgumentType.getString(c, "clan");
                        CONFIG.setSide(clan, Side.ALLY); say(clan + " -> ALLY"); return 1; })))
                .then(ClientCommandManager.literal("enemy").then(
                    ClientCommandManager.argument("clan", StringArgumentType.word()).executes(c -> {
                        String clan = StringArgumentType.getString(c, "clan");
                        CONFIG.setSide(clan, Side.ENEMY); say(clan + " -> ENEMY"); return 1; })))
                .then(ClientCommandManager.literal("remove").then(
                    ClientCommandManager.argument("clan", StringArgumentType.word()).executes(c -> {
                        String clan = StringArgumentType.getString(c, "clan");
                        CONFIG.setSide(clan, Side.NEUTRAL); say(clan + " removed"); return 1; })))
                .then(ClientCommandManager.literal("template")
                    .then(ClientCommandManager.literal("add").then(
                        ClientCommandManager.argument("text", StringArgumentType.greedyString()).executes(c -> {
                            String t = StringArgumentType.getString(c, "text");
                            if (!t.contains("{killer}") || !t.contains("{victim}")) {
                                say("Template must contain both {killer} and {victim}"); return 0; }
                            CONFIG.templates.add(t); CONFIG.save(); ChatParser.compile();
                            say("Template added: " + t); return 1; })))
                    .then(ClientCommandManager.literal("list").executes(c -> {
                        for (int i = 0; i < CONFIG.templates.size(); i++) say((i + 1) + ". " + CONFIG.templates.get(i));
                        return 1; }))
                    .then(ClientCommandManager.literal("remove").then(
                        ClientCommandManager.argument("index", IntegerArgumentType.integer(1)).executes(c -> {
                            int i = IntegerArgumentType.getInteger(c, "index") - 1;
                            if (i >= CONFIG.templates.size()) { say("No such template"); return 0; }
                            say("Removed: " + CONFIG.templates.remove(i)); CONFIG.save(); ChatParser.compile(); return 1; }))))
                .then(ClientCommandManager.literal("last").executes(c -> {
                    String l = ChatParser.lastUnmatched();
                    say(l == null ? "No unmatched death message yet" : "Last unmatched: " + l); return 1; }))
                .then(ClientCommandManager.literal("setclan").then(
                    ClientCommandManager.argument("player", StringArgumentType.word()).then(
                        ClientCommandManager.argument("clan", StringArgumentType.word()).executes(c -> {
                            String pl = StringArgumentType.getString(c, "player"), cl = StringArgumentType.getString(c, "clan");
                            ClanResolver.learn(pl, cl); say(pl + " -> clan " + cl); return 1; }))))
                .then(ClientCommandManager.literal("whois").then(
                    ClientCommandManager.argument("player", StringArgumentType.word()).executes(c -> {
                        String pl = StringArgumentType.getString(c, "player");
                        say(pl + ": " + ClanResolver.debugInfo(pl)); return 1; })))
                .then(ClientCommandManager.literal("lookup").then(
                    ClientCommandManager.argument("player", StringArgumentType.word()).executes(c -> {
                        String pl = StringArgumentType.getString(c, "player");
                        GuildLookup.forget(); GuildLookup.request(pl);
                        say("Looking up " + pl + " with /guild who ..."); return 1; })))
                .then(ClientCommandManager.literal("lookupall").executes(c -> {
                    WAR.players.values().stream().filter(p -> p.clan == null).forEach(p -> GuildLookup.request(p.name));
                    say(GuildLookup.queued() + " players queued for /guild who (one every ~1.5 s, a GUI flashes briefly)"); return 1; }))
                .then(ClientCommandManager.literal("autolookup").executes(c -> {
                    CONFIG.autoLookup = !CONFIG.autoLookup; CONFIG.save();
                    say("Auto lookup " + (CONFIG.autoLookup
                        ? "ON - a GUI will flash briefly for every unknown player. Make sure the server rules allow it."
                        : "OFF")); return 1; }))
                .then(ClientCommandManager.literal("dumpgui").executes(c -> {
                    if (GuildLookup.lastDump.isEmpty()) { say("No guild GUI read yet. Run /kdr lookup <nick> first."); return 0; }
                    GuildLookup.lastDump.stream().limit(15).forEach(StrayKdrMod::say); return 1; }))
        ));
    }

    public static void say(String s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("[KDR] " + s), false);
    }

    private static void renderHud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!CONFIG.hud || mc.options.hideGui || Compat.currentScreen(mc) instanceof WarScreen || WAR.totalKills == 0) return;
        int a = WAR.sideKills(Side.ALLY), e = WAR.sideKills(Side.ENEMY);
        String l1 = "\u00a7aALLIES \u00a7f" + a + " - " + e + " \u00a7cENEMIES";
        String l2 = String.format(Locale.ROOT, "\u00a77KDR  \u00a7a%.2f \u00a78| \u00a7c%.2f \u00a78| \u00a77%s",
            WAR.sideKdr(Side.ALLY), WAR.sideKdr(Side.ENEMY), WAR.lengthString());
        g.text(mc.font, l1, 6, 6, 0xFFFFFFFF, true);
        g.text(mc.font, l2, 6, 17, 0xFFFFFFFF, true);
    }
}
