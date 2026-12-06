package com.straykdr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds a player's clan with the server's own command:   /guild who <nick>
 * The server answers with a chest GUI titled "Guild <ClanName>". We read the title (and the item
 * names/lore for a member count), then close the GUI again.
 *
 * Rate limited: one lookup at a time, ~1.5 s apart, every nick is asked only once.
 * Each lookup briefly opens a GUI on your screen, so use it between fights (or /kdr lookupall).
 */
public final class GuildLookup {
    private static final Pattern TITLE = Pattern.compile("Guild\\s+(\\S+)");
    private static final Pattern MEMBERS = Pattern.compile("(?i)(?:members?|cz\\u0142onk\\w*|czlonk\\w*)\\D{0,20}?(\\d+)(?:\\s*/\\s*(\\d+))?");

    private static final Deque<String> queue = new ArrayDeque<>();
    private static final Set<String> tried = new HashSet<>();
    private static String current;       // nick being looked up (null for a GUI the player opened manually)
    private static boolean waiting;      // command sent, waiting for the GUI
    private static String pendingClan;   // GUI opened, waiting a few ticks for the items to arrive
    private static Screen pendingScreen;
    private static int readDelay, timeout, cooldown;
    public static final List<String> lastDump = new ArrayList<>();

    private GuildLookup() { }

    public static void request(String player) {
        String k = player.toLowerCase(Locale.ROOT);
        if (tried.contains(k) || queue.contains(player) || queue.size() >= 30) return;
        if (ClanResolver.resolveCached(player) != null) return;
        queue.add(player);
    }

    public static void forget() { queue.clear(); tried.clear(); }

    public static int queued() { return queue.size(); }

    public static void tick(Minecraft mc) {
        if (mc.player == null) return;
        if (cooldown > 0) cooldown--;

        // 1) GUI opened -> wait for items -> read -> close
        if (pendingClan != null) {
            if (--readDelay <= 0) finish(mc);
            return;
        }
        // 2) waiting for the GUI after sending the command
        if (waiting) {
            if (--timeout <= 0) { waiting = false; current = null; cooldown = 30; }   // no GUI: player has no guild / command failed
            return;
        }
        // 3) send the next lookup
        if (current == null && cooldown == 0 && !queue.isEmpty() && Compat.currentScreen(mc) == null) {
            current = queue.poll();
            tried.add(current.toLowerCase(Locale.ROOT));
            mc.player.connection.sendCommand("guild who " + current);
            waiting = true;
            timeout = 60;
        }
    }

    /** Called whenever any screen is initialised. */
    public static void onScreen(Minecraft mc, Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?>)) return;
        Matcher m = TITLE.matcher(screen.getTitle().getString());
        if (!m.find()) return;
        pendingClan = m.group(1);
        pendingScreen = screen;
        readDelay = 6;          // let the server fill the slots
        waiting = false;
    }

    private static void finish(Minecraft mc) {
        String clan = pendingClan;
        if (pendingScreen instanceof AbstractContainerScreen<?> cs) readMembers(cs, clan);
        if (current != null) {
            ClanResolver.learn(current, clan);
            if (Compat.currentScreen(mc) == pendingScreen) mc.player.closeContainer();   // only auto-close our own lookups
            if (StrayKdrMod.CONFIG.debug) StrayKdrMod.say(current + " -> " + clan);
            cooldown = 30;
        }
        pendingClan = null; pendingScreen = null; current = null;
    }

    private static void readMembers(AbstractContainerScreen<?> screen, String clan) {
        lastDump.clear();
        var slots = screen.getMenu().slots;
        int chestSlots = Math.max(0, slots.size() - 36);          // skip the player's inventory
        for (int i = 0; i < chestSlots; i++) {
            Slot s = slots.get(i);
            ItemStack st = s.getItem();
            if (st.isEmpty()) continue;
            StringBuilder sb = new StringBuilder(st.getHoverName().getString());
            ItemLore lore = st.get(DataComponents.LORE);
            if (lore != null) lore.lines().forEach(l -> sb.append(" | ").append(l.getString()));
            lastDump.add("slot " + i + ": " + sb);
            Matcher mm = MEMBERS.matcher(sb);
            if (mm.find()) ClanResolver.MEMBERS.put(clan.toLowerCase(Locale.ROOT), Integer.parseInt(mm.group(1)));
        }
    }
}
