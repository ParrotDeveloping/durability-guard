package com.yukasu.duraguard.gui;

import com.yukasu.duraguard.Alerts;
import com.yukasu.duraguard.Col;
import com.yukasu.duraguard.Config;
import com.yukasu.duraguard.DuraGuardClient;
import com.yukasu.duraguard.Guard;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/** Uyarı kartları, kırmızı ekran kenarı, elindeki eşyanın göstergesi ve hotbar kilitleri. */
public final class Hud {
    public enum Kind { LOCK, EARLY, INFO, ON, OFF }

    private static final class Card {
        final Kind kind;
        final String key;
        ItemStack stack;
        String title, sub;
        float frac, limit;
        long start, hit;
        float y = Float.NaN;

        Card(Kind kind, String key) {
            this.kind = kind;
            this.key = key;
        }
    }

    private static final float SECONDS = 2.8f, W = 176, H = 34;
    private static final List<Card> CARDS = new ArrayList<>();
    private static float flash;
    private static float shown;
    private static float value = -1f;
    private static String valueId = "";
    private static float lockPop;
    private static final float[] SLOT = new float[9];
    private static long last = System.nanoTime();

    private Hud() {}

    public static void card(Kind kind, ItemStack s, String title, String sub) {
        if (kind == Kind.LOCK) {
            if (Config.get().vignette) flash = 1f;
            lockPop = 1f;
        }
        if (!Config.get().cards) return;
        Card c = push(kind, kind + Guard.id(s), title, sub);
        c.stack = s;
        c.frac = (float) Guard.remaining(s) / s.getMaxDamage();
        c.limit = (float) Guard.limit(s) / s.getMaxDamage();
    }

    public static void toggled(boolean on) {
        CARDS.removeIf(c -> c.kind == Kind.ON || c.kind == Kind.OFF);
        push(on ? Kind.ON : Kind.OFF, "toggle", on ? "Koruma açık" : "Koruma kapalı", on ? "İtemlerin sınırda durdurulacak" : "İtemlerin artık kırılabilir");
        Alerts.play(on ? 1.5f : 0.8f);
    }

    private static Card push(Kind kind, String key, String title, String sub) {
        long now = System.nanoTime();
        Card c = null;
        for (Card x : CARDS) if (x.key.equals(key)) c = x;
        if (c == null || age(c, now) > SECONDS - 0.25f) {
            CARDS.remove(c);
            c = new Card(kind, key);
            c.start = now;
            CARDS.addFirst(c);
            if (CARDS.size() > 3) CARDS.removeLast();
        }
        c.hit = now;
        c.title = title;
        c.sub = sub;
        return c;
    }

    private static float age(Card c, long now) {
        return (now - c.hit) / 1e9f;
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof GuardScreen) return; // menü kendi katmanında çizer
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        Draw d = new Draw(g);
        if (mc.player != null) {
            hotbar(d, mc.player, dt);
            gauge(d, mc.player, dt, now);
        }
        overlay(d, dt, now);
        d.flush();
    }

    /** Menü açıkken de görünmesi gerekenler: deneme düğmesinin sonucu. */
    static void overlay(Draw d, float dt, long now) {
        if (flash > 0f) {
            vignette(d, flash);
            flash = Math.max(0f, flash - dt / 0.75f);
        }
        float y = d.g.guiHeight() * 0.6f;
        for (int i = CARDS.size() - 1; i >= 0; i--) if (age(CARDS.get(i), now) > SECONDS) CARDS.remove(i);
        for (Card c : CARDS) {
            c.y = Float.isNaN(c.y) ? y : c.y + (y - c.y) * (1f - (float) Math.exp(-dt * 14f));
            card(d, c, now);
            y += H + 5;
        }
    }

    static void frame(long now) {
        last = now;
    }

    private static void vignette(Draw d, float f) {
        float w = d.g.guiWidth(), h = d.g.guiHeight(), e = Math.min(w, h) * 0.24f;
        int c = Col.argb(Theme.BAD, 0.42f * f * f), z = Theme.BAD & 0xFFFFFF;
        d.quad(0, 0, w, e, c, c, z, z);
        d.quad(0, h - e, w, e, z, z, c, c);
        d.quad(0, 0, e, h, c, z, z, c);
        d.quad(w - e, 0, e, h, z, c, c, z);
    }

    private static void card(Draw d, Card c, long now) {
        float t = (now - c.start) / 1e9f, left = SECONDS - age(c, now);
        float in = Ease.outBack(Math.clamp(t / 0.32f, 0f, 1f)), out = Ease.outCubic(Math.clamp(left / 0.25f, 0f, 1f));
        Theme th = Theme.current();
        int accent = switch (c.kind) {
            case LOCK -> Theme.BAD;
            case EARLY -> Theme.WARN;
            case INFO, ON -> th.a();
            case OFF -> 0x949DAC;
        };
        // Engellenen harekette kart başını iki yana sallar
        float since = age(c, now), shake = c.kind == Kind.LOCK && since < 0.45f ? (float) Math.sin(since * 48f) * 4f * (1f - since / 0.45f) : 0f;
        float w = Math.max(W, 44 + Math.max(d.width(c.title), d.width(c.sub) * d.small()) + 10), s = 0.86f + 0.14f * in;
        d.alpha = out * Math.clamp(t / 0.14f, 0f, 1f);
        d.push(d.g.guiWidth() / 2f + shake, c.y + H / 2 + (1f - in) * 12f - (1f - out) * 6f, s);
        float x = -w / 2, y = -H / 2;
        d.glow(x, y + 2, w, H, 9, 12, 0x66000000);
        d.glow(x, y, w, H, 9, 10, Col.argb(accent, 0.12f + 0.25f * Math.max(0f, 1f - since / 0.6f)));
        d.round(x, y, w, H, 9, 0xEE0E1117);
        d.round(x, y, 34, H, new float[] {9, 9, 0, 0}, (a, b) -> Col.argb(accent, 0.15f));
        d.stroke(x, y, w, H, 9, 0.7f, (a, b) -> Col.argb(accent, 0.65f - 0.45f * (a - x) / w));
        if (c.stack != null) {
            d.item(c.stack, x + 17, 0, 18);
            if (c.kind == Kind.LOCK) {
                float pop = Ease.outBack(Math.clamp((t - 0.12f) / 0.25f, 0f, 1f));
                d.flush();
                d.g.nextStratum();
                d.circle(x + 27, 9, 5.6f * pop, 0xFF0E1117);
                if (pop > 0.1f) d.lock(x + 27, 9, 7f * pop, 1f - Math.clamp((t - 0.25f) / 0.12f, 0f, 1f), 0xFF000000 | Theme.BAD);
            }
        } else {
            float lvl = Ease.outCubic(Math.clamp((t - 0.05f) / 0.5f, 0f, 1f));
            d.shield(x + 17, 0, 17, c.kind == Kind.ON ? lvl : 1f - lvl, t * 2f, Col.argb(accent, 1f), Col.argb(th.a(), 1f), Col.argb(th.b(), 1f));
        }
        boolean bar = c.stack != null && c.kind != Kind.INFO;
        d.text(c.title, x + 42, bar ? -12.5f : -9f, Theme.TEXT);
        d.text(c.sub, x + 42, bar ? -1.5f : 2f, d.small(), Theme.MUTED);
        if (bar) d.bar(x + 42, 9f, w - 52, 3, c.frac * Ease.outCubic(Math.clamp(t / 0.5f, 0f, 1f)), c.limit, Col.argb(accent, 0.7f), Col.argb(accent, 1f));
        d.pop(s);
        d.alpha = 1f;
    }

    /** Kilitli eşyaların köşesinde küçük kilit. */
    private static void hotbar(Draw d, LocalPlayer p, float dt) {
        boolean on = Config.get().hotbar && Config.get().enabled && !p.isSpectator() && !p.hasInfiniteMaterials();
        float x0 = d.g.guiWidth() / 2 - 88, y0 = d.g.guiHeight() - 19;
        boolean lifted = false;
        for (int i = 0; i < 9; i++) {
            boolean lock = on && Guard.locked(p.getInventory().getItem(i));
            SLOT[i] = Math.clamp(SLOT[i] + (lock ? dt : -dt) / 0.22f, 0f, 1f);
            if (SLOT[i] <= 0f) continue;
            if (!lifted) d.g.nextStratum();
            lifted = true;
            float k = Ease.outBack(SLOT[i]);
            d.circle(x0 + i * 20 + 2.5f, y0 + 2.5f, 4.4f * k, 0xE60E1117);
            d.lock(x0 + i * 20 + 2.5f, y0 + 2.5f, 5.6f * k, 1f - SLOT[i], 0xFF000000 | Theme.BAD);
        }
    }

    private static void gauge(Draw d, LocalPlayer p, float dt, long now) {
        Config cfg = Config.get();
        ItemStack s = p.getMainHandItem();
        boolean ok = cfg.enabled && cfg.hud && Guard.protects(s) && !p.isSpectator() && !p.hasInfiniteMaterials();
        shown = Math.clamp(shown + (ok ? dt : -dt) / 0.2f, 0f, 1f);
        lockPop = Math.max(0f, lockPop - dt / 0.4f);
        if (!ok || shown <= 0f) {
            if (!ok) valueId = "";
            return;
        }
        int left = Guard.remaining(s), max = s.getMaxDamage();
        String id = Guard.id(s);
        // Başka alete geçince sayaç eski değerden yenisine akar
        if (value < 0f) value = left;
        value += (left - value) * (1f - (float) Math.exp(-dt * (id.equals(valueId) ? 18f : 12f)));
        if (Math.abs(left - value) < 0.6f) {
            value = left;
            valueId = id;
        }
        Guard.State st = Guard.state(s);
        boolean bypass = DuraGuardClient.BYPASS.isDown();
        int color = bypass ? Theme.WARN : Theme.state(st);
        String text = Alerts.num(Math.round(value)), sub = bypass ? "zorla" : st == Guard.State.LOCKED ? "kilitli" : "sınır " + Alerts.num(Guard.limit(s));
        float sm = d.small(), w = 25 + Math.max(d.width(text), d.width(sub) * sm) + 6, h = 20;
        float cx = d.g.guiWidth() / 2f, x, y = d.g.guiHeight() - 21;
        if (cfg.hudPos == Config.HUD_LEFT) x = cx - 125 - w;
        else if (cfg.hudPos == Config.HUD_RIGHT) x = cx + 125;
        else {
            x = cx - w / 2;
            y = d.g.guiHeight() / 2f + 16;
        }
        float e = Ease.outCubic(shown);
        d.alpha = e;
        y += (1f - e) * 8f;
        d.round(x, y, w, h, 7, 0x990B0D12);
        if (st == Guard.State.LOCKED) d.stroke(x, y, w, h, 7, 0.7f, Col.argb(color, 0.35f + 0.65f * lockPop));
        float gx = x + 11.5f, gy = y + h / 2, a0 = (float) Math.PI * 0.75f, full = (float) Math.PI * 1.5f;
        d.arc(gx, gy, 8, 2.2f, a0, a0 + full, k -> 0x33FFFFFF);
        d.arc(gx, gy, 8, 2.2f, a0, a0 + full * Math.clamp(value / max, 0.01f, 1f), k -> Col.argb(color, 0.6f + 0.4f * k));
        d.lock(gx, gy + 0.6f, 6.5f + 3f * lockPop, st == Guard.State.LOCKED && !bypass ? 0f : 1f, Col.argb(color, 1f));
        d.text(text, x + 24, y + 3, Theme.TEXT);
        d.text(sub, x + 24, y + 12.2f, sm, Col.argb(color, 1f));
        d.alpha = 1f;
    }
}
