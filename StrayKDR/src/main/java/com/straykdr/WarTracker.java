package com.straykdr;

import com.straykdr.ModConfig.Side;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Holds every statistic of the current war. */
public class WarTracker {
    public static class Stat {
        public int kills, deaths, streak, best;
        public double kdr() { return deaths == 0 ? kills : (double) kills / deaths; }
    }
    public static class ClanStat extends Stat {
        public String name;
        public int peakActive;      // most distinct fighters active at once (sliding window)
        public double peakKdr;      // highest KDR reached (after N kills)
        public final Map<String, Long> seen = new HashMap<>();
    }
    public static class PlayerStat extends Stat {
        public String name, clan;
        public int unKills, unDeaths;   // counted while the clan was still unknown
    }

    public final Map<String, ClanStat> clans = new LinkedHashMap<>();
    public final Map<String, PlayerStat> players = new LinkedHashMap<>();
    public long startMs = 0;
    public int totalKills = 0;

    public void reset() {
        clans.clear(); players.clear(); startMs = 0; totalKills = 0;
    }

    public void record(String victim, String victimClan, String killer, String killerClan) {
        long now = System.currentTimeMillis();
        if (startMs == 0) startMs = now;
        totalKills++;

        PlayerStat k = player(killer, killerClan);
        PlayerStat v = player(victim, victimClan);
        k.kills++; k.streak++; k.best = Math.max(k.best, k.streak);
        v.deaths++; v.streak = 0;
        if (killerClan == null) k.unKills++;
        if (victimClan == null) v.unDeaths++;

        if (killerClan != null) clanHit(killerClan, killer, true, now);
        if (victimClan != null) clanHit(victimClan, victim, false, now);
    }

    /** A clan was just discovered for a player: move his earlier unassigned kills/deaths into the clan totals. */
    public void backfill(String name, String clan) {
        PlayerStat p = players.get(name.toLowerCase(Locale.ROOT));
        if (p == null) return;
        p.clan = clan;
        if (p.unKills == 0 && p.unDeaths == 0) return;
        ClanStat c = clans.computeIfAbsent(clan.toLowerCase(Locale.ROOT), x -> new ClanStat());
        c.name = clan;
        c.kills += p.unKills; c.deaths += p.unDeaths;
        c.best = Math.max(c.best, p.best);
        c.seen.put(name.toLowerCase(Locale.ROOT), System.currentTimeMillis());
        c.peakActive = Math.max(c.peakActive, c.seen.size());
        if (c.kills >= StrayKdrMod.CONFIG.peakKdrMinKills) c.peakKdr = Math.max(c.peakKdr, c.kdr());
        p.unKills = 0; p.unDeaths = 0;
    }

    private PlayerStat player(String name, String clan) {
        PlayerStat p = players.computeIfAbsent(name.toLowerCase(Locale.ROOT), x -> new PlayerStat());
        p.name = name;
        if (clan != null) p.clan = clan;
        return p;
    }

    private void clanHit(String clan, String player, boolean kill, long now) {
        ClanStat c = clans.computeIfAbsent(clan.toLowerCase(Locale.ROOT), x -> new ClanStat());
        c.name = clan;
        if (kill) { c.kills++; c.streak++; c.best = Math.max(c.best, c.streak); }
        else { c.deaths++; c.streak = 0; }

        c.seen.put(player.toLowerCase(Locale.ROOT), now);
        long cutoff = now - StrayKdrMod.CONFIG.activeWindowSeconds * 1000L;
        c.seen.values().removeIf(t -> t < cutoff);
        c.peakActive = Math.max(c.peakActive, c.seen.size());
        if (c.kills >= StrayKdrMod.CONFIG.peakKdrMinKills) c.peakKdr = Math.max(c.peakKdr, c.kdr());
    }

    // ---- war score (always computed from CURRENT side assignments, so changing a side updates retroactively)
    public int sideKills(Side s)  { return sum(s, true); }
    public int sideDeaths(Side s) { return sum(s, false); }
    private int sum(Side s, boolean kills) {
        int t = 0;
        for (ClanStat c : clans.values())
            if (StrayKdrMod.CONFIG.side(c.name) == s) t += kills ? c.kills : c.deaths;
        return t;
    }
    public double sideKdr(Side s) {
        int d = sideDeaths(s);
        return d == 0 ? sideKills(s) : (double) sideKills(s) / d;
    }

    public long elapsedMs() { return startMs == 0 ? 0 : System.currentTimeMillis() - startMs; }

    public String lengthString() {
        long s = elapsedMs() / 1000;
        return String.format(Locale.ROOT, "%dh %02dm %02ds", s / 3600, (s / 60) % 60, s % 60);
    }

    public double killsPerMin() {
        double min = elapsedMs() / 60000.0;
        return min < 0.1 ? 0 : totalKills / min;
    }

    public int bestStreak() {
        int b = 0;
        for (PlayerStat p : players.values()) b = Math.max(b, p.best);
        return b;
    }
}
