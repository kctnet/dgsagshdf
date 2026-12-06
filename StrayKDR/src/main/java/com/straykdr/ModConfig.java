package com.straykdr;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Persistent settings: ALLY/ENEMY clan list + regexes used to parse the server's chat. */
public class ModConfig {
    public enum Side { ALLY, ENEMY, NEUTRAL }

    /**
     * Named groups REQUIRED: victim, killer. OPTIONAL: victimClan, killerClan.
     * Edit this in config/straykdr.json if the server's death message looks different
     * (use /kdr debug to see raw chat lines).
     */
    public static final String DEFAULT_KILL =
        "\\b(?:\\[(?<victimClan>[^\\]]{1,16})\\]\\s*)?(?<victim>\\w{3,16}) "
      + "(?:was slain by|was killed by|was shot by|was blown up by|was fireballed by|was pummeled by"
      + "|was impaled by|was speared by|was struck down by|was doomed to fall by|was burned to a crisp by"
      + "|was killed by magic while fighting|was shot off .{0,30} by|fell from a high place by|was knocked .{0,30} by)"
      + " (?:\\[(?<killerClan>[^\\]]{1,16})\\]\\s*)?(?<killer>\\w{3,16})";

    /** Learns "[CLAN] Player:" from normal chat. Groups: clan, name. */
    public static final String DEFAULT_CHAT =
        "\\[(?<clan>[A-Za-z0-9_]{1,16})\\]\\s*(?<name>[A-Za-z0-9_]{3,16})\\s*[:\u00bb>]";

    /**
     * Death-message templates. {killer} and {victim} are replaced by player names; an optional icon
     * and an optional [CLAN] tag in front of a name are ignored/learned automatically.
     * Add your own in-game with:  /kdr template add <text>
     */
    public static final List<String> DEFAULT_TEMPLATES = List.of(
        "{victim} was defeated by {killer}",
        "{killer} ate {victim} like a carrot",
        "{victim} was slain by {killer}",
        "{victim} was killed by {killer}",
        "{victim} was shot by {killer}",
        "{victim} was blown up by {killer}",
        "{victim} was fireballed by {killer}",
        "{victim} was pummeled by {killer}"
    );

    public List<String> templates = new ArrayList<>(DEFAULT_TEMPLATES);
    /** A line only counts as a kill if it matches this (the "(4.56♥)" health marker). Set to "" to disable. */
    public String healthRegex = "\\(\\d+(?:[.,]\\d+)?\\s*\\S\\)";
    /** Fallback: icon in front of the killer / the victim when no template matches. */
    public String killerIcons = "\u2694\uD83D\uDDE1";
    public String victimIcons = "\u2620\uD83D\uDC80";

    public Map<String, String> sides = new HashMap<>(); // lowercase clan -> ALLY / ENEMY
    public String killRegex = DEFAULT_KILL;
    public String chatRegex = DEFAULT_CHAT;
    public boolean hud = true;
    /** Automatically run "/guild who <nick>" for players whose clan is unknown. Off by default (opens a GUI briefly). */
    public boolean autoLookup = false;
    public boolean debug = false;
    public int activeWindowSeconds = 300; // a player counts as "active" if seen in a kill within this window
    public int peakKdrMinKills = 10;      // min. kills before a clan's KDR counts for "Peak KDR"

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("straykdr.json"); }

    public static ModConfig load() {
        try {
            if (Files.exists(file())) {
                ModConfig c = GSON.fromJson(Files.readString(file()), ModConfig.class);
                if (c != null) {
                    if (c.sides == null) c.sides = new HashMap<>();
                    if (c.templates == null || c.templates.isEmpty()) c.templates = new ArrayList<>(DEFAULT_TEMPLATES);
                    if (c.healthRegex == null) c.healthRegex = "";
                    if (c.killerIcons == null) c.killerIcons = "\u2694\uD83D\uDDE1";
                    if (c.victimIcons == null) c.victimIcons = "\u2620\uD83D\uDC80";
                    return c;
                }
            }
        } catch (Exception ignored) { }
        ModConfig c = new ModConfig();
        c.save();
        return c;
    }

    public void save() {
        try { Files.writeString(file(), GSON.toJson(this)); } catch (Exception ignored) { }
    }

    public Side side(String clan) {
        if (clan == null) return Side.NEUTRAL;
        String s = sides.get(clan.toLowerCase(Locale.ROOT));
        if (s == null) return Side.NEUTRAL;
        try { return Side.valueOf(s); } catch (Exception e) { return Side.NEUTRAL; }
    }

    public void setSide(String clan, Side side) {
        String k = clan.toLowerCase(Locale.ROOT);
        if (side == Side.NEUTRAL) sides.remove(k); else sides.put(k, side.name());
        save();
    }
}
