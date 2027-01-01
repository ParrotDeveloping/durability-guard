package com.yukasu.duraguard.gui;

import com.yukasu.duraguard.Col;
import com.yukasu.duraguard.Config;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Her kare baştan çizilen menünün parçaları. Tıklanabilir alanlar çizim sırasında {@link #hits} listesine yazılır,
 * hareketli değerler {@link #anim} ile hedefine yumuşakça gider.
 */
abstract class Ui extends Screen {
    interface Click {
        void at(double x, double y);
    }

    private record Hit(float x, float y, float w, float h, Click click) {
        boolean has(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    private static final class Ripple {
        final float x, y;
        final int color;
        float t;

        Ripple(float x, float y, int color) {
            this.x = x;
            this.y = y;
            this.color = color;
        }
    }

    final Config cfg = Config.get();
    private final Map<String, Float> anims = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private final List<Ripple> ripples = new ArrayList<>();
    private final Map<String, float[]> scrolls = new HashMap<>(); // {şimdiki, hedef, üst sınır}
    private String hoverScroll;
    private Click drag;
    private float[] clip; // geçerli tıklama kırpması {x0, y0, x1, y1}

    Draw d;
    Theme theme;
    float dt;
    /** Sayfanın açılışından beri geçen süre; kartlar buna göre sırayla yerine oturur. */
    float pageTime;
    long now = System.nanoTime();
    final long openedAt = now;
    double mx, my;
    boolean closing;

    Ui(Component title) {
        super(title);
    }

    void beginFrame() {
        hits.clear();
        hoverScroll = null;
        clip = null;
        mx = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
        my = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
    }

    // --- Sayfa ---

    float beginPage(String id, float x, float y, float w, float h, float content) {
        float sc = scroll(id, x, y, w, h, content);
        beginClip(x - 2, y - 2, w + 4, h + 4);
        return y - sc;
    }

    void endPage(String id, float x, float y, float w, float h) {
        endClip();
        scrollbar(id, x + w + 3, y, h);
    }

    void beginClip(float x, float y, float w, float h) {
        d.clip(x, y, w, h);
        clip = new float[] {x, y, x + w, y + h};
    }

    void endClip() {
        d.unclip();
        clip = null;
    }

    float stagger(int order) {
        return Ease.outCubic(Math.clamp((pageTime - order * 0.035f) / 0.25f, 0f, 1f));
    }

    // --- Parçalar ---

    void card(int order, float x, float y, float w, String title, String sub, boolean on, Runnable flip) {
        float in = stagger(order), before = d.alpha;
        d.alpha *= in;
        y += (1f - in) * 8f;
        float ha = anim("k" + title, hover(x, y, w, 33) ? 1 : 0, 14f), oa = anim("ko" + title, on ? 1 : 0, 12f);
        d.round(x, y, w, 33, 7, Col.mix(Theme.CARD, Theme.CARD_HOVER, ha));
        if (oa > 0.01f) d.stroke(x, y, w, 33, 7, 0.7f, (a, b) -> Col.argb(theme.at((a - x) / w), 0.45f * oa * (1f - 0.7f * (a - x) / w)));
        d.text(title, x + 9, y + 7, Col.mix(Theme.MUTED, Theme.TEXT, 0.4f + 0.6f * oa));
        d.text(sub, x + 9, y + 19, d.small(), Theme.MUTED);
        toggleShape("kt" + title, x + w - 32, y + 10.5f, 23, 12, on);
        hit(x, y, w, 33, (a, b) -> {
            flip.run();
            click(on ? 0.85f : 1.2f);
        });
        d.alpha = before;
    }

    void toggle(String id, float x, float y, float w, float h, boolean on, Runnable flip) {
        toggleShape(id, x, y, w, h, on);
        hit(x - 2, y - 2, w + 4, h + 4, (a, b) -> {
            flip.run();
            click(on ? 0.85f : 1.2f);
        });
    }

    void toggleShape(String id, float x, float y, float w, float h, boolean on) {
        float t = anim(id, on ? 1 : 0, 13f);
        if (t > 0.02f) d.glow(x, y, w, h, h / 2, 5, Col.argb(theme.a(), 0.20f * t));
        d.roundH(x, y, w, h, h / 2, Col.mix(0xFF2A313C, Col.argb(theme.a(), 1f), t), Col.mix(0xFF2A313C, Col.argb(theme.b(), 1f), t));
        // Topuz yoldayken uzar
        float r = h / 2 - 1.4f, stretch = (1f - Math.abs(2f * t - 1f)) * h * 0.3f, cx = x + h / 2 + (w - h) * t;
        d.round(cx - r - stretch / 2, y + h / 2 - r, r * 2 + stretch, r * 2, r, Col.mix(0xFF9AA4B2, 0xFFFFFFFF, t));
    }

    void slider(int order, float x, float y, float w, String title, String value, float t, DoubleConsumer set) {
        float in = stagger(order), before = d.alpha;
        d.alpha *= in;
        y += (1f - in) * 8f;
        float ha = anim("l" + title, hover(x, y, w, 27) ? 1 : 0, 14f), p = anim("lv" + title, Math.clamp(t, 0f, 1f), 20f);
        d.text(title, x + 1, y + 2, Theme.TEXT);
        d.right(value, x + w - 1, y + 2, 1f, Col.argb(theme.a(), 1f));
        float ty = y + 17, tw = w - 10, tx = x + 5;
        d.round(x, ty, w, 4, 2, 0xFF232A34);
        d.roundH(x, ty, 5 + tw * p, 4, 2, Col.argb(theme.b(), 1f), Col.argb(theme.a(), 1f));
        d.glow(tx + tw * p - 3, ty - 1, 6, 6, 3, 5 + ha * 3, Col.argb(theme.a(), 0.25f + 0.25f * ha));
        d.circle(tx + tw * p, ty + 2, 4 + ha, 0xFFFFFFFF);
        d.circle(tx + tw * p, ty + 2, 1.8f + ha * 0.4f, Col.argb(theme.a(), 1f));
        dragHit(x, y + 10, w, 17, tx, tw, set);
        d.alpha = before;
    }

    void dragHit(float x, float y, float w, float h, float trackX, float trackW, DoubleConsumer set) {
        hit(x, y, w, h, (a, b) -> {
            drag = (px, py) -> set.accept(Math.clamp((px - trackX) / trackW, 0.0, 1.0));
            drag.at(a, b);
            click(1f);
        });
    }

    /** Eşit bölmeli seçim; vurgu seçilene kayar. */
    void segment(String id, float x, float y, float w, float h, String[] names, int sel, IntConsumer set) {
        float p = anim("seg" + id, sel, 14f), step = (w - 4) / names.length;
        d.round(x, y, w, h, h * 0.35f, 0x4D000000);
        d.roundH(x + 2 + p * step, y + 2, step, h - 4, h * 0.25f, Col.argb(theme.a(), 0.36f), Col.argb(theme.b(), 0.36f));
        float s = h < 18 ? d.small() : 1f;
        for (int i = 0; i < names.length; i++) {
            int idx = i;
            float cx = x + 2 + step * i, ha = anim("segh" + id + i, i == sel || hover(cx, y, step, h) ? 1 : 0, 14f);
            d.center(names[i], cx + step / 2, y + h / 2 - 3.8f * s, s, Col.mix(Theme.MUTED, Theme.TEXT, ha));
            hit(cx, y, step, h, (a, b) -> {
                if (idx == sel) return;
                set.accept(idx);
                click(1.1f);
            });
        }
    }

    float chip(String id, float x, float y, String label, boolean on, Runnable run) {
        float s = d.small(), w = d.width(label) * s + 10;
        float a = anim("chip" + id, on ? 1 : 0, 12f), ha = anim("chiph" + id, hover(x, y, w, 14) ? 1 : 0, 14f);
        d.round(x, y, w, 14, 7, Col.mix(Col.argb(0xFFFFFF, 0.05f + 0.07f * ha), Col.argb(theme.a(), 0.9f), a));
        d.text(label, x + 5, y + 4.4f, s, Col.mix(Col.mix(Theme.MUTED, Theme.TEXT, ha), Theme.INK, a));
        hit(x, y, w, 14, (p, q) -> {
            run.run();
            click(1.1f);
        });
        return w;
    }

    void cross(float cx, float cy, float r, int c) {
        d.line(cx - r, cy - r, cx + r, cy + r, 1.1f, c);
        d.line(cx - r, cy + r, cx + r, cy - r, 1.1f, c);
    }

    void ripple(double x, double y, int color) {
        ripples.add(new Ripple((float) x, (float) y, color));
    }

    void drawRipples() {
        for (Iterator<Ripple> it = ripples.iterator(); it.hasNext(); ) {
            Ripple r = it.next();
            r.t += dt / 0.45f;
            if (r.t >= 1f) {
                it.remove();
                continue;
            }
            d.ring(r.x, r.y, 6 + Ease.outCubic(r.t) * 26, 2.2f * (1f - r.t) + 0.4f, Col.argb(r.color, 0.8f * (1f - r.t)));
        }
    }

    // --- Kaydırma ---

    float scroll(String id, float x, float y, float w, float h, float content) {
        float[] s = scrolls.computeIfAbsent(id, k -> new float[3]);
        s[2] = Math.max(0f, content - h);
        s[1] = Math.clamp(s[1], 0f, s[2]);
        s[0] += (s[1] - s[0]) * (1f - (float) Math.exp(-dt * 18f));
        if (hover(x, y, w, h)) hoverScroll = id;
        return s[0];
    }

    void scrollTop(String id) {
        float[] s = scrolls.get(id);
        if (s != null) s[1] = 0f;
    }

    void scrollbar(String id, float x, float y, float h) {
        float[] s = scrolls.get(id);
        if (s == null || s[2] <= 0.5f) return;
        float bar = Math.max(14, h * h / (h + s[2])), by = y + (h - bar) * s[0] / s[2];
        d.round(x, by, 2, bar, 1, Col.argb(theme.a(), 0.7f * anim("sb" + id, id.equals(hoverScroll) ? 1 : 0.35f, 10f)));
        hit(x - 3, y, 7, h, (px, py) -> {
            drag = (p, q) -> s[1] = Math.clamp((float) (q - y - bar / 2) / (h - bar), 0f, 1f) * s[2];
            drag.at(px, py);
        });
    }

    // --- Yardımcılar ---

    /** key için saklanan değeri hedefe yaklaştırır; "in:" ile başlayanlar sıfırdan belirir, ötekiler doğrudan hedeften başlar. */
    float anim(String key, float target, float speed) {
        Float v = anims.get(key);
        float n = v == null ? key.startsWith("in:") ? 0f : target : v + (target - v) * (1f - (float) Math.exp(-dt * speed));
        if (Math.abs(target - n) < 0.002f) n = target;
        anims.put(key, n);
        return n;
    }

    void forget(String key) {
        anims.remove(key);
    }

    float seconds() {
        return (now - openedAt) / 1e9f;
    }

    float pulse(float speed) {
        return 0.5f + 0.5f * (float) Math.sin(seconds() * speed);
    }

    boolean hover(float x, float y, float w, float h) {
        if (closing || drag != null) return false;
        if (clip != null && (mx < clip[0] || my < clip[1] || mx >= clip[2] || my >= clip[3])) return false;
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    void hit(float x, float y, float w, float h, Click c) {
        if (clip != null) {
            float x1 = Math.min(x + w, clip[2]), y1 = Math.min(y + h, clip[3]);
            x = Math.max(x, clip[0]);
            y = Math.max(y, clip[1]);
            w = x1 - x;
            h = y1 - y;
            if (w <= 0 || h <= 0) return;
        }
        hits.add(new Hit(x, y, w, h, c));
    }

    void click(float pitch) {
        if (cfg.uiSounds) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    /** En son çizilen, yani en üstteki alan kazanır. */
    boolean press(double x, double y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.has(x, y)) {
                h.click.at(x, y);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (drag != null) {
            drag.at(e.x(), e.y());
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (drag != null) {
            drag = null;
            return true;
        }
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        float[] s = hoverScroll == null ? null : scrolls.get(hoverScroll);
        if (s == null) return false;
        s[1] = Math.clamp(s[1] - (float) sy * 32f, 0f, s[2]);
        return true;
    }
}
