package com.straykdr;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * stray.gg death messages look like:
 *   [sword] Leaks37 ... "Nukerzz was defeated by Leaks37 (4.56\u2665)"
 *   "Lil_Bouncy21 ate Dark_Night82 like a carrot (3.31\u2665)"      (custom message, killer first)
 * so roles are decided by TEMPLATES ({victim} was defeated by {killer}), not by word order.
 */
public final class ChatParser {
    private static final String NAME = "[A-Za-z0-9_]{3,16}";
    private static final List<Pattern> templates = new ArrayList<>();
    private static Pattern legacyKill, chat, health, killerIcon, victimIcon;
    private static String lastUnmatched = null;

    private ChatParser() { }

    public static void compile() {
        templates.clear();
        for (String t : StrayKdrMod.CONFIG.templates) {
            try { templates.add(fromTemplate(t)); } catch (Exception ignored) { }
        }
        legacyKill = safe(StrayKdrMod.CONFIG.killRegex, ModConfig.DEFAULT_KILL);
        chat = safe(StrayKdrMod.CONFIG.chatRegex, ModConfig.DEFAULT_CHAT);
        String h = StrayKdrMod.CONFIG.healthRegex;
        health = (h == null || h.isBlank()) ? null : safe(h, "\\(\\d+(?:[.,]\\d+)?\\s*\\S\\)");
        killerIcon = iconPattern(StrayKdrMod.CONFIG.killerIcons);
        victimIcon = iconPattern(StrayKdrMod.CONFIG.victimIcons);
    }

    /** "{killer} ate {victim} like a carrot" -> regex with named groups killer/victim (+ optional killerClan/victimClan). */
    static Pattern fromTemplate(String t) {
        Matcher m = Pattern.compile("\\{(killer|victim)}").matcher(t);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        while (m.find()) {
            sb.append(Pattern.quote(t.substring(last, m.start())));
            String g = m.group(1);
            sb.append("[^A-Za-z0-9_\\s\\[]{0,3}\\s*")                          // optional icon(s)
              .append("(?:\\[(?<").append(g).append("Clan>[^\\]]{1,16})\\]\\s*)?") // optional [CLAN]
              .append("(?<").append(g).append(">").append(NAME).append(")");
            last = m.end();
        }
        sb.append(Pattern.quote(t.substring(last)));
        return Pattern.compile(sb.toString());
    }

    private static Pattern iconPattern(String icons) {
        if (icons == null || icons.isEmpty()) return null;
        StringBuilder cls = new StringBuilder();
        icons.codePoints().forEach(cp -> cls.append(String.format("\\x{%X}", cp)));
        return Pattern.compile("[" + cls + "]\\s*(?:\\[(?<clan>[^\\]]{1,16})\\]\\s*)?(?<name>" + NAME + ")");
    }

    private static Pattern safe(String re, String fallback) {
        try { return Pattern.compile(re); } catch (Exception e) { return Pattern.compile(fallback); }
    }

    public static String lastUnmatched() { return lastUnmatched; }

    public static void handle(String line) {
        if (line == null || line.startsWith("[KDR]")) return;
        boolean debug = StrayKdrMod.CONFIG.debug;
        if (debug) debugSay("RAW: " + line);

        Matcher c = chat.matcher(line);
        if (c.find()) ClanResolver.learn(c.group("name"), c.group("clan"));

        boolean looksLikeDeath = health == null || health.matcher(line).find();
        if (!looksLikeDeath) return;   // protects against players typing fake death messages

        String victim = null, killer = null, vc = null, kc = null;

        // 1) templates (most precise)
        for (Pattern p : templates) {
            Matcher m = p.matcher(line);
            if (m.find()) { victim = m.group("victim"); killer = m.group("killer"); vc = opt(m, "victimClan"); kc = opt(m, "killerClan"); break; }
        }
        // 2) icons: killer has the sword, victim has the skull
        if (victim == null && killerIcon != null && victimIcon != null) {
            Matcher km = killerIcon.matcher(line), vm = victimIcon.matcher(line);
            if (km.find() && vm.find()) {
                killer = km.group("name"); kc = opt(km, "clan");
                victim = vm.group("name"); vc = opt(vm, "clan");
            }
        }
        // 3) legacy regex from config
        if (victim == null) {
            Matcher m = legacyKill.matcher(line);
            if (m.find()) { victim = m.group("victim"); killer = m.group("killer"); vc = opt(m, "victimClan"); kc = opt(m, "killerClan"); }
        }

        if (victim == null) {
            if (health != null && health.matcher(line).find()) {   // looks like a death message but no template fits
                lastUnmatched = line;
                if (debug) debugSay("UNMATCHED death message -> add a template with /kdr template add <text>");
            }
            return;
        }
        if (victim.equalsIgnoreCase(killer)) return;

        if (vc != null) ClanResolver.learn(victim, vc); else vc = ClanResolver.resolve(victim);
        if (kc != null) ClanResolver.learn(killer, kc); else kc = ClanResolver.resolve(killer);

        StrayKdrMod.WAR.record(victim, vc, killer, kc);

        if (StrayKdrMod.CONFIG.autoLookup) {
            if (vc == null) GuildLookup.request(victim);
            if (kc == null) GuildLookup.request(killer);
        }
    }

    private static void debugSay(String s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("[KDR] " + s), false);
    }

    private static String opt(Matcher m, String group) {
        try { return m.group(group); } catch (IllegalArgumentException e) { return null; }
    }
}
