package com.straykdr;

import com.straykdr.ModConfig.Side;
import com.straykdr.WarTracker.ClanStat;
import com.straykdr.WarTracker.PlayerStat;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.*;

public class WarScreen extends Screen {
    private enum Tab { CLANS, PLAYERS }

    private static final int ROW = 18;
    private static final int GREEN = 0xFF55FF55, RED = 0xFFFF5555, GRAY = 0xFFAAAAAA, WHITE = 0xFFFFFFFF, GOLD = 0xFFFFAA00;

    private Tab tab = Tab.CLANS;
    private int scrollPx;
    private EditBox input;
    private int left, right, listTop, listBottom;
    private final List<String> clanRowKeys = new ArrayList<>(); // for click handling

    public WarScreen() { super(Component.literal("War Tracker")); }

    @Override
    protected void init() {
        left = 16; right = width - 16; listTop = 112; listBottom = height - 8;
        int y = 70;
        addRenderableWidget(Button.builder(Component.literal("Clans"), b -> { tab = Tab.CLANS; scrollPx = 0; })
            .bounds(left, y, 60, 16).build());
        addRenderableWidget(Button.builder(Component.literal("Players"), b -> { tab = Tab.PLAYERS; scrollPx = 0; })
            .bounds(left + 64, y, 60, 16).build());

        input = new EditBox(font, left + 140, y, 90, 16, Component.literal("Clan tag"));
        input.setMaxLength(16);
        input.setHint(Component.literal("clan tag"));
        addRenderableWidget(input);
        addRenderableWidget(Button.builder(Component.literal("+ Ally"), b -> addClan(Side.ALLY))
            .bounds(left + 234, y, 46, 16).build());
        addRenderableWidget(Button.builder(Component.literal("+ Enemy"), b -> addClan(Side.ENEMY))
            .bounds(left + 284, y, 52, 16).build());
        addRenderableWidget(Button.builder(Component.literal("Reset war"), b -> StrayKdrMod.WAR.reset())
            .bounds(right - 70, y, 70, 16).build());
    }

    private void addClan(Side s) {
        String t = input.getValue().trim();
        if (t.isEmpty()) return;
        StrayKdrMod.CONFIG.setSide(t, s);
        input.setValue("");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        super.extractRenderState(g, mx, my, pt);

        WarTracker w = StrayKdrMod.WAR;
        int a = w.sideKills(Side.ALLY), e = w.sideKills(Side.ENEMY);

        // header
        g.text(font, "WAR TRACKER  \u00b7  " + w.lengthString() + "  \u00b7  " + w.clans.size()
            + " clans  \u00b7  " + w.players.size() + " fighters", left, 8, WHITE, false);
        g.text(font, "[K] close", right - font.width("[K] close"), 8, GRAY, false);

        // score bar
        g.fill(left, 20, right, 44, 0xFF0B3B0B);
        g.fill(left, 20, right, 21, 0xFF00CC00);
        String as = String.valueOf(a), es = String.valueOf(e);
        int cx = width / 2;
        bigText(g, as, cx - 22 - font.width(as) * 2, 26, WHITE);
        bigText(g, "-", cx - 4, 26, GRAY);
        bigText(g, es, cx + 22, 26, WHITE);
        g.text(font, "ALLIES", cx - 30 - font.width(as) * 2 - font.width("ALLIES") - 6, 29, GREEN, false);
        g.text(font, "ENEMIES", cx + 30 + font.width(es) * 2 + 6, 29, RED, false);
        String res = a == e ? "TIED" : (a > e ? "WINNING" : "LOSING");
        g.text(font, res, right - font.width(res) - 6, 29, a == e ? GRAY : (a > e ? GREEN : RED), false);

        // stat line
        String stats = String.format(Locale.ROOT,
            "Kills %d (%.1f/min)    Ally KDR %.2f    Enemy KDR %.2f    Best streak %d",
            w.totalKills, w.killsPerMin(), w.sideKdr(Side.ALLY), w.sideKdr(Side.ENEMY), w.bestStreak());
        g.text(font, stats, left, 52, GOLD, false);
        g.text(font, "Click a clan's side box to cycle NONE > ALLY > ENEMY", left, 60, GRAY, false);

        if (tab == Tab.CLANS) drawClans(g, mx, my); else drawPlayers(g);
    }

    private void bigText(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().scale(2f, 2f);
        g.text(font, s, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private void ralign(GuiGraphicsExtractor g, String s, int xr, int y, int color) {
        g.text(font, s, xr - font.width(s), y, color, false);
    }

    private static int sideColor(Side s) { return s == Side.ALLY ? GREEN : s == Side.ENEMY ? RED : GRAY; }
    private static int sideBg(Side s) { return s == Side.ALLY ? 0x6600AA00 : s == Side.ENEMY ? 0x66AA0000 : 0x33888888; }
    private static String f2(double d) { return String.format(Locale.ROOT, "%.2f", d); }

    // ---------------------------------------------------------------- clans tab
    private void drawClans(GuiGraphicsExtractor g, int mx, int my) {
        WarTracker w = StrayKdrMod.WAR;

        Map<String, String> names = new LinkedHashMap<>();
        for (Map.Entry<String, ClanStat> en : w.clans.entrySet()) names.put(en.getKey(), en.getValue().name);
        for (String k : StrayKdrMod.CONFIG.sides.keySet()) names.putIfAbsent(k, k);

        List<String> keys = new ArrayList<>(names.keySet());
        keys.sort((x, y) -> {
            ClanStat cx = w.clans.get(x), cy = w.clans.get(y);
            int kx = cx == null ? -1 : cx.kills, ky = cy == null ? -1 : cy.kills;
            return kx != ky ? Integer.compare(ky, kx) : x.compareTo(y);
        });
        clanRowKeys.clear(); clanRowKeys.addAll(keys);

        int yh = listTop - 12;
        g.text(font, "Clan", left + 8, yh, GRAY, false);
        g.text(font, "Side", left + 112, yh, GRAY, false);
        ralign(g, "Kills", right - 206, yh, GRAY);
        ralign(g, "Deaths", right - 166, yh, GRAY);
        ralign(g, "KDR", right - 126, yh, GRAY);
        ralign(g, "Streak", right - 86, yh, GRAY);
        ralign(g, "Pk.Act", right - 46, yh, GRAY);
        ralign(g, "Pk.KDR", right - 6, yh, GRAY);

        clampScroll(keys.size());
        for (int i = 0; i < keys.size(); i++) {
            int y = listTop + i * ROW - scrollPx;
            if (y < listTop || y + ROW > listBottom) continue;
            String key = keys.get(i);
            ClanStat c = w.clans.get(key);
            String name = names.get(key);
            Side side = StrayKdrMod.CONFIG.side(name);

            g.fill(left, y, right, y + ROW - 1, sideBg(side));
            g.fill(left, y, left + 2, y + ROW - 1, sideColor(side));
            Integer mem = ClanResolver.MEMBERS.get(name.toLowerCase(Locale.ROOT));
            g.text(font, mem == null ? name : name + " (" + mem + ")", left + 8, y + 5, sideColor(side) == GRAY ? WHITE : sideColor(side), false);

            int bx = left + 110;
            boolean hover = mx >= bx && mx <= bx + 50 && my >= y && my < y + ROW - 1;
            g.fill(bx, y + 2, bx + 50, y + ROW - 3, hover ? 0xFF444444 : 0xFF222222);
            String st = side == Side.NEUTRAL ? "NONE" : side.name();
            g.text(font, st, bx + 25 - font.width(st) / 2, y + 5, sideColor(side), false);

            int k = c == null ? 0 : c.kills, d = c == null ? 0 : c.deaths;
            ralign(g, String.valueOf(k), right - 206, y + 5, GREEN);
            ralign(g, String.valueOf(d), right - 166, y + 5, RED);
            ralign(g, f2(c == null ? 0 : c.kdr()), right - 126, y + 5, WHITE);
            ralign(g, String.valueOf(c == null ? 0 : c.best), right - 86, y + 5, GOLD);
            ralign(g, String.valueOf(c == null ? 0 : c.peakActive), right - 46, y + 5, WHITE);
            ralign(g, c == null || c.peakKdr == 0 ? "-" : f2(c.peakKdr), right - 6, y + 5, WHITE);
        }
    }

    // -------------------------------------------------------------- players tab
    private void drawPlayers(GuiGraphicsExtractor g) {
        WarTracker w = StrayKdrMod.WAR;
        List<PlayerStat> list = new ArrayList<>(w.players.values());
        list.sort((x, y) -> Integer.compare(y.kills, x.kills));

        int yh = listTop - 12;
        g.text(font, "#  Player", left + 8, yh, GRAY, false);
        g.text(font, "Clan", left + 160, yh, GRAY, false);
        ralign(g, "Kills", right - 126, yh, GRAY);
        ralign(g, "Deaths", right - 86, yh, GRAY);
        ralign(g, "KDR", right - 46, yh, GRAY);
        ralign(g, "Streak", right - 6, yh, GRAY);

        clampScroll(list.size());
        for (int i = 0; i < list.size(); i++) {
            int y = listTop + i * ROW - scrollPx;
            if (y < listTop || y + ROW > listBottom) continue;
            PlayerStat p = list.get(i);
            Side side = StrayKdrMod.CONFIG.side(p.clan);
            g.fill(left, y, right, y + ROW - 1, sideBg(side));
            g.fill(left, y, left + 2, y + ROW - 1, sideColor(side));
            g.text(font, (i + 1) + "  " + p.name, left + 8, y + 5, WHITE, false);
            g.text(font, p.clan == null ? "?" : p.clan, left + 160, y + 5, sideColor(side), false);
            ralign(g, String.valueOf(p.kills), right - 126, y + 5, GREEN);
            ralign(g, String.valueOf(p.deaths), right - 86, y + 5, RED);
            ralign(g, f2(p.kdr()), right - 46, y + 5, WHITE);
            ralign(g, String.valueOf(p.best), right - 6, y + 5, GOLD);
        }
    }

    // ------------------------------------------------------------------- input
    private void clampScroll(int rows) {
        int max = Math.max(0, rows * ROW - (listBottom - listTop));
        scrollPx = Math.max(0, Math.min(scrollPx, max));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scrollPx -= (int) (sy * ROW * 2);
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x(), my = event.y();
        if (tab == Tab.CLANS && event.button() == InputConstants.MOUSE_BUTTON_LEFT && my >= listTop && my < listBottom) {
            int idx = ((int) my - listTop + scrollPx) / ROW;
            int bx = left + 110;
            if (idx >= 0 && idx < clanRowKeys.size() && mx >= bx && mx <= bx + 50) {
                String key = clanRowKeys.get(idx);
                ClanStat c = StrayKdrMod.WAR.clans.get(key);
                String name = c != null ? c.name : key;
                Side cur = StrayKdrMod.CONFIG.side(name);
                Side next = switch (cur) { case NEUTRAL -> Side.ALLY; case ALLY -> Side.ENEMY; case ENEMY -> Side.NEUTRAL; };
                StrayKdrMod.CONFIG.setSide(name, next);
                return true;
            }
        }
        return false;
    }
}
