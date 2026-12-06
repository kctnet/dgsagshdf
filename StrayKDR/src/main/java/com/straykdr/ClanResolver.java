package com.straykdr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.scores.PlayerTeam;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The server does NOT show clans in the tab list, so clans are learned from several places:
 *  1. clan tags inside kill messages          (ChatParser)
 *  2. "[CLAN] Name:" in regular chat          (ChatParser)
 *  3. scoreboard team prefix / nametag / tab display name of the player, if the server sets one
 * Everything learned is cached (player -> clan) for the rest of the session.
 */
public final class ClanResolver {
    private static final Pattern TAG = Pattern.compile("\\[([^\\]]{1,16})\\]");
    private static final Map<String, String> CACHE = new HashMap<>();
    /** clan (lowercase) -> member count, filled by /guild who lookups */
    public static final Map<String, Integer> MEMBERS = new HashMap<>();

    private ClanResolver() { }

    public static void learn(String player, String clan) {
        if (player != null && clan != null && !clan.isBlank()) {
            CACHE.put(player.toLowerCase(Locale.ROOT), clan);
            StrayKdrMod.WAR.backfill(player, clan);   // kills/deaths recorded while the clan was unknown
        }
    }

    public static String resolveCached(String player) {
        return CACHE.get(player.toLowerCase(Locale.ROOT));
    }

    public static void clearCache() { CACHE.clear(); }

    /** Everything the mod can see about a player - used by /kdr whois to find where the clan is shown. */
    public static String debugInfo(String player) {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder();
        if (mc.level == null) return "not in a world";
        PlayerTeam team = mc.level.getScoreboard().getPlayersTeam(player);
        sb.append("team=").append(team == null ? "none" : "'" + team.getPlayerPrefix().getString() + "|" + team.getPlayerSuffix().getString() + "'");
        PlayerInfo pi = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(player);
        sb.append(" tab=").append(pi == null ? "not listed" : pi.getTabListDisplayName() == null ? "default" : "'" + pi.getTabListDisplayName().getString() + "'");
        String ent = mc.level.players().stream()
            .filter(p -> p.getGameProfile().name().equalsIgnoreCase(player))
            .map(p -> "'" + p.getDisplayName().getString() + "'").findFirst().orElse("not nearby");
        sb.append(" entity=").append(ent);
        sb.append(" cached=").append(CACHE.getOrDefault(player.toLowerCase(Locale.ROOT), "none"));
        return sb.toString();
    }

    /** @return clan tag or null if unknown */
    public static String resolve(String player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            StringBuilder sb = new StringBuilder();
            PlayerTeam team = mc.level.getScoreboard().getPlayersTeam(player);
            if (team != null) sb.append(team.getPlayerPrefix().getString());
            if (mc.getConnection() != null) {
                PlayerInfo pi = mc.getConnection().getPlayerInfo(player);
                if (pi != null && pi.getTabListDisplayName() != null)
                    sb.append(pi.getTabListDisplayName().getString());
            }
            mc.level.players().stream()
                .filter(p -> p.getGameProfile().name().equalsIgnoreCase(player))
                .findFirst()
                .ifPresent(p -> sb.append(p.getDisplayName().getString()));

            Matcher m = TAG.matcher(sb);
            if (m.find()) learn(player, m.group(1));
        }
        return CACHE.get(player.toLowerCase(Locale.ROOT));
    }
}
