package com.yukasu.duraguard.gui;

import com.yukasu.duraguard.Alerts;
import com.yukasu.duraguard.Catalog;
import com.yukasu.duraguard.Col;
import com.yukasu.duraguard.Config;
import com.yukasu.duraguard.DuraGuardClient;
import com.yukasu.duraguard.Guard;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Durability Guard menüsü. */
public final class GuardScreen extends Ui {
    private enum Tab {
        STATUS("Durum", "Üzerindeki eşyaların son hali"),
        ITEMS("Eşyalar", "Hangi eşyalar korunsun"),
        GUARD("Koruma", "Nerede ve neyi durdurayım"),
        ALERTS("Uyarı", "Sınıra gelince nasıl haber vereyim"),
        SETTINGS("Ayarlar", "Tema, gösterge yeri ve tuşlar");

        final String title, sub;

        Tab(String title, String sub) {
            this.title = title;
            this.sub = sub;
        }
    }

    private static final String[] FILTERS = {"Tümü", "Alet", "Silah", "Zırh", "Diğer"};
    private static final float SIDE_W = 92, PAD = 10, CELL = 21, ROW = 40;

    // Menü kapanıp açılınca kaldığı yerden sürsün
    private static Tab tab = Tab.STATUS;
    private static int filter;
    private static String query = "";

    private final ItemStack[] tabIcons = {new ItemStack(Items.SPYGLASS), new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.SHIELD),
            new ItemStack(Items.BELL), new ItemStack(Items.ANVIL)};
    private final ItemStack demoPick = new ItemStack(Items.DIAMOND_PICKAXE);
    private EditBox search;
    private float open;
    private float tabTime = 1f;
    private List<Catalog.Entry> shown = List.of();
    private float clearArmed;

    public GuardScreen() {
        super(Component.literal("Durability Guard"));
    }

    @Override
    protected void init() {
        search = addWidget(new EditBox(font, 0, 0, 100, 10, Component.literal("Eşya ara")));
        search.setBordered(false);
        search.setMaxLength(60);
        search.setTextColor(Theme.TEXT);
        search.setTextShadow(false);
        search.setValue(query);
        search.setResponder(s -> {
            if (!s.equals(query)) {
                query = s;
                refilter();
            }
        });
        refilter();
    }

    private void refilter() {
        String q = Catalog.normalize(query.trim());
        List<Catalog.Entry> list = new ArrayList<>();
        for (Catalog.Entry e : Catalog.entries()) {
            if ((filter == 0 || e.group.ordinal() == filter - 1) && (q.isEmpty() || e.search.contains(q))) list.add(e);
        }
        shown = list;
        pageTime = 0f;
        scrollTop("grid");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        closing = true;
    }

    /** Kapanış animasyonu bitince ekranı gerçekten kapat. */
    @Override
    public void tick() {
        if (closing && open <= 0f) minecraft.gui.setScreen(null);
    }

    @Override
    public void removed() {
        cfg.save();
    }

    // --- Çerçeve ---

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        long t = System.nanoTime();
        dt = Math.min(0.1f, (t - now) / 1e9f);
        now = t;
        open = Math.clamp(open + (closing ? -dt / 0.15f : dt / 0.34f), 0f, 1f);
        theme = Theme.current();
        d = new Draw(g);
        d.alpha = Ease.outCubic(open);
        d.quad(0, 0, width, height, 0x66000000, 0x66000000, 0xB3000000, 0xB3000000);
        d.quad(0, height * 0.72f, width, height * 0.28f, Col.argb(theme.b(), 0f), Col.argb(theme.b(), 0f), Col.argb(theme.b(), 0.13f), Col.argb(theme.b(), 0.13f));
        embers(0, 0, width, height, 46, 1f);
        d.flush();
    }

    /** Örsten yükselen kıvılcımlar. */
    private void embers(float x0, float y0, float w, float h, int count, float strength) {
        float time = seconds();
        for (int i = 0; i < count; i++) {
            float r1 = hash(i * 3 + 1), r2 = hash(i * 3 + 2), r3 = hash(i * 3 + 3);
            float life = (time * (0.05f + 0.09f * r1) + r2) % 1f;
            float x = x0 + r3 * w + (float) Math.sin(time * (0.5f + r1) + i) * 14f, y = y0 + h * (1.03f - 0.95f * life);
            float al = strength * Math.min(1f, life * 8f) * (1f - life) * (0.55f + 0.45f * (float) Math.sin(time * (3f + 5f * r2) + i));
            float r = 0.6f + 1.1f * r2;
            int c = Col.mix(0xFFF3D6, theme.at(r1), Math.min(1f, life * 1.8f + 0.2f));
            d.glow(x - r, y - r, r * 2, r * 2, r, r * 4f, Col.argb(c, 0.22f * al));
            d.circle(x, y, r, Col.argb(c, 0.85f * al));
        }
    }

    private static float hash(int i) {
        double v = Math.sin(i * 127.1) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        if (d == null || closing && open <= 0f) return;
        beginFrame();
        tabTime = Math.min(1f, tabTime + dt / 0.28f);
        pageTime += dt;
        clearArmed = Math.max(0f, clearArmed - dt);

        float w = Math.min(452, width - 12), h = Math.min(264, height - 12), x = (width - w) / 2f, y = (height - h) / 2f;
        float s = closing ? 0.94f + 0.06f * open : 0.88f + 0.12f * Ease.outBack(open);
        float ga = closing ? open : Ease.outCubic(open);
        d.alpha = ga;
        d.push(width / 2f * (1 - s), height / 2f * (1 - s) + (closing ? 0f : (1f - Ease.outCubic(open)) * 14f), s);

        panel(x, y, w, h);
        sidebar(x, y, h);
        float cx = x + SIDE_W + PAD, cy = y + 32, cw = w - SIDE_W - PAD * 2, ch = h - 32 - PAD, in = Ease.outCubic(tabTime);
        d.alpha = ga * in;
        d.text(tab.title, cx, y + 9, Theme.TEXT);
        d.text(tab.sub, cx, y + 20, d.small(), Theme.MUTED);
        cy += (1f - in) * 10f;
        switch (tab) {
            case STATUS -> status(cx, cy, cw, ch);
            case ITEMS -> items(cx, cy, cw, ch);
            case GUARD -> guard(cx, cy, cw, ch);
            case ALERTS -> alerts(cx, cy, cw, ch);
            case SETTINGS -> settings(cx, cy, cw, ch);
        }
        d.alpha = ga;
        drawRipples();
        d.pop(s);
        d.flush();
        g.nextStratum();
        d.alpha = 1f;
        Hud.frame(now);
        Hud.overlay(d, dt, now);
        d.flush();
    }

    private void panel(float x, float y, float w, float h) {
        d.glow(x, y + 4, w, h, 12, 26, 0x80000000);
        d.glow(x, y, w, h, 12, 18, Col.argb(theme.a(), 0.08f + (cfg.enabled ? 0.05f * pulse(2f) : 0f)));
        d.round(x, y, w, h, 12, (a, b) -> Col.mix(Theme.PANEL_TOP, Theme.PANEL_BOTTOM, (b - y) / h));
        // Aynı kıvılcımlar panelin camında, yazının altında daha sönük
        d.clip(x + 2, y + 2, w - 4, h - 4);
        embers(x, y, w, h, 26, 0.4f);
        d.unclip();
        // Kenarda dönen ışık
        float t = seconds() * 0.9f, ccx = x + w / 2f, ccy = y + h / 2f;
        d.stroke(x, y, w, h, 12, 0.8f, (a, b) -> {
            float k = 0.5f + 0.5f * (float) Math.cos((float) Math.atan2((b - ccy) * w / h, a - ccx) - t);
            return Col.argb(theme.at(1f - k), 0.12f + 0.75f * k * k * k);
        });
    }

    private void sidebar(float x, float y, float h) {
        d.round(x + 0.8f, y + 0.8f, SIDE_W - 0.8f, h - 1.6f, new float[] {11.2f, 11.2f, 0, 0}, (a, b) -> Theme.SIDE);
        // Logo: kalkan, elindeki eşyanın dayanıklılığı kadar dolu
        ItemStack held = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
        float target = !cfg.enabled ? 0f : held.isDamageableItem() ? (float) Guard.remaining(held) / held.getMaxDamage() : 1f;
        d.shield(x + 19, y + 19.5f, 20, anim("in:logo", target, 5f), seconds(), Col.argb(cfg.enabled ? theme.a() : 0x7D8796, 1f), Col.argb(theme.a(), 1f), Col.argb(theme.b(), 1f));
        d.text("Durability", x + 33, y + 10, Theme.TEXT);
        d.text("Guard", x + 33, y + 20, Col.argb(theme.a(), 1f));

        float top = y + 40, step = 24, sel = anim("tab", tab.ordinal(), 16f);
        d.roundH(x + 7, top + sel * step, SIDE_W - 14, 21, 6, Col.argb(theme.a(), 0.26f), Col.argb(theme.b(), 0.07f));
        d.round(x + 7, top + sel * step + 5, 2, 11, 1, Col.argb(theme.a(), 1f));
        for (Tab t : Tab.values()) {
            float ty = top + t.ordinal() * step;
            float ha = anim("tabh" + t, hover(x + 7, ty, SIDE_W - 14, 21) || tab == t ? 1 : 0, 14f);
            if (tab != t) d.round(x + 7, ty, SIDE_W - 14, 21, 6, Col.argb(0xFFFFFF, 0.06f * ha));
            d.item(tabIcons[t.ordinal()], x + 20 + ha * 1.5f, ty + 10.5f, 11 + ha * 1.5f);
            d.text(t.title, x + 31 + ha * 1.5f, ty + 6.5f, Col.mix(Theme.MUTED, Theme.TEXT, ha));
            hit(x + 7, ty, SIDE_W - 14, 21, (a, b) -> {
                if (tab == t) return;
                tab = t;
                tabTime = 0f;
                pageTime = 0f;
                setFocused(null);
                click(1.1f);
            });
        }

        // Ana anahtar
        float by = y + h - 47, bw = SIDE_W - 14, on = anim("power", cfg.enabled ? 1 : 0, 9f), ha = anim("powerh", hover(x + 7, by, bw, 26) ? 1 : 0, 14f);
        if (on > 0.01f) d.glow(x + 7, by, bw, 26, 8, 8, Col.argb(theme.a(), on * (0.16f + 0.10f * pulse(3f))));
        int off = Col.mix(0xFF1D222B, 0xFF272E39, ha);
        d.roundH(x + 7, by, bw, 26, 8, Col.mix(off, Col.argb(theme.a(), 1f), on), Col.mix(off, Col.argb(theme.b(), 1f), on));
        int ink = Col.mix(Theme.MUTED, Theme.INK, on);
        d.lock(x + 21, by + 13, 11, 1f - on, ink);
        d.text(cfg.enabled ? "AÇIK" : "KAPALI", x + 33, by + 9, ink);
        hit(x + 7, by, bw, 26, (a, b) -> {
            cfg.enabled = !cfg.enabled;
            cfg.save();
            ripple(a, b, cfg.enabled ? theme.a() : 0x949DAC);
            click(cfg.enabled ? 1.3f : 0.8f);
        });
        d.center(cfg.enabled ? cfg.all ? "Hepsi korunuyor" : protectedRules() + " item seçili" : "Koruma durdu", x + SIDE_W / 2f, y + h - 14, d.small(), Theme.MUTED);
    }

    private int protectedRules() {
        int n = 0;
        for (Config.Rule r : cfg.rules) if (r.on) n++;
        return n;
    }

    // --- Durum ---

    private record Worn(ItemStack stack, int slot) {}

    private void status(float x, float y, float w, float h) {
        LocalPlayer p = minecraft.player;
        if (p == null) return;
        ItemStack held = p.getMainHandItem();
        boolean has = held.isDamageableItem();
        float in = stagger(0), before = d.alpha, small = d.small();
        d.alpha *= in;
        int color = has ? cfg.enabled ? Theme.state(Guard.state(held)) : 0x7D8796 : 0x7D8796;
        d.round(x, y, w, 88, 9, (a, b) -> Col.mix(Col.argb(color, 0.17f), Theme.CARD, (a - x) / w * 1.4f));

        // Yay göstergesi
        float gx = x + 46, gy = y + 47, a0 = (float) Math.PI * 0.75f, full = (float) Math.PI * 1.5f;
        float frac = has ? (float) Guard.remaining(held) / held.getMaxDamage() : 0f, f = anim("in:hero", frac, 6f);
        d.arc(gx, gy, 34, 5, a0, a0 + full, k -> 0x1FFFFFFF);
        if (has) {
            float lim = (float) Guard.limit(held) / held.getMaxDamage();
            boolean prot = Guard.protects(held);
            if (prot) d.arc(gx, gy, 34, 5, a0, a0 + full * lim, k -> Col.argb(Theme.BAD, 0.35f));
            if (f > 0.004f) {
                float ea = a0 + full * f;
                d.glow(gx + (float) Math.cos(ea) * 31.5f - 2, gy + (float) Math.sin(ea) * 31.5f - 2, 4, 4, 2, 9, Col.argb(color, 0.3f + 0.25f * pulse(3f)));
                d.arc(gx, gy, 34, 5, a0, ea, k -> Col.argb(color, 0.45f + 0.55f * k));
            }
            if (prot) {
                float la = a0 + full * lim, c = (float) Math.cos(la), s = (float) Math.sin(la);
                d.line(gx + c * 26.5f, gy + s * 26.5f, gx + c * 36.5f, gy + s * 36.5f, 1.4f, 0xFFFFFFFF);
            }
            d.item(held, gx, gy - 1 + (float) Math.sin(seconds() * 1.8f) * 1.5f, 28);
            d.center("%" + Math.round(f * 100), gx, gy + 25, small, Col.argb(color, 1f));
        } else {
            d.shield(gx, gy, 26, 0f, seconds(), 0xFF5A6473, 0, 0xFF5A6473);
        }

        float tx = x + 94;
        if (has) {
            Guard.State st = Guard.state(held);
            int left = Guard.remaining(held), toLock = left - Guard.limit(held);
            d.text(d.ellipsis(held.getHoverName().getString(), w - 104), tx, y + 14, Theme.MUTED);
            String big = Alerts.num(Math.round(f * held.getMaxDamage()));
            d.text(big, tx, y + 27, 2f, Theme.TEXT);
            d.text("/ " + Alerts.num(held.getMaxDamage()), tx + d.width(big) * 2 + 5, y + 34, Theme.FAINT);
            String msg = !cfg.enabled ? "Koruma kapalı" : switch (st) {
                case LOCKED -> "Kilitli, kırılmasın diye durduruluyor";
                case EARLY -> "Azalıyor, kilide " + Alerts.num(toLock) + " kaldı";
                case OK -> "Güvende, kilide " + Alerts.num(toLock) + " var";
                case NONE -> "Bu eşya korunmuyor";
            };
            d.circle(tx + 2.5f, y + 54, 2.4f + 0.5f * pulse(4f), Col.argb(color, 1f));
            d.text(msg, tx + 9, y + 50, Theme.TEXT);
        } else {
            d.text("Elinde yıpranan bir şey yok", tx, y + 24, Theme.TEXT);
            d.text("Bir alet, silah ya da zırh al; dayanıklılığını burada gör.", tx, y + 38, small, Theme.MUTED);
        }
        d.text(cfg.saves == 0 ? "Henüz araya girmem gerekmedi" : Alerts.num(cfg.saves) + " kez araya girdim", tx, y + 69, small, Theme.FAINT);
        d.alpha = before;

        // Üzerindekiler, en yıpranmıştan başlayarak
        List<Worn> list = new ArrayList<>();
        for (int i = 0; i <= 40; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isDamageableItem()) list.add(new Worn(s, i));
        }
        list.sort(java.util.Comparator.comparingDouble(e -> (double) Guard.remaining(e.stack) / e.stack.getMaxDamage()));
        int locked = 0;
        for (Worn e : list) if (Guard.locked(e.stack)) locked++;
        d.text("Üzerindekiler", x + 1, y + 96, Theme.TEXT);
        d.right(list.isEmpty() ? "" : list.size() + " eşya" + (locked > 0 ? ", " + locked + " kilitli" : ""), x + w - 1, y + 97, small, locked > 0 ? 0xFF000000 | Theme.BAD : Theme.MUTED);
        float ly = y + 109, lh = h - 109, cw = (w - 6) / 2;
        if (list.isEmpty()) {
            d.round(x, ly, w, lh, 7, 0x33000000);
            d.center("Envanterinde dayanıklılığı olan eşya yok", x + w / 2, ly + lh / 2 - 4, 1f, Theme.MUTED);
            return;
        }
        float y0 = beginPage("worn", x, ly, w, lh, (list.size() + 1) / 2 * 36 - 6);
        for (int i = 0; i < list.size(); i++) {
            float ry = y0 + (i >> 1) * 36;
            if (ry > ly + lh || ry + 30 < ly) continue;
            wornCard(list.get(i), Math.min(i, 8) + 1, x + (i & 1) * (cw + 6), ry, cw);
        }
        endPage("worn", x, ly, w, lh);
    }

    private void wornCard(Worn e, int order, float x, float y, float w) {
        ItemStack s = e.stack;
        String id = Guard.id(s), key = "w" + e.slot;
        float in = stagger(order), before = d.alpha, frac = (float) Guard.remaining(s) / s.getMaxDamage();
        d.alpha *= in;
        y += (1f - in) * 8f;
        boolean prot = Guard.protects(s);
        int color = Theme.state(Guard.state(s));
        float ha = anim(key, hover(x, y, w, 30) ? 1 : 0, 14f);
        d.round(x, y, w, 30, 7, Col.mix(Theme.CARD, Theme.CARD_HOVER, ha));
        d.item(s, x + 15, y + 15, 16 + ha * 1.5f);
        d.text(d.ellipsis(s.getHoverName().getString(), w - 52), x + 28, y + 5, prot ? Theme.TEXT : Theme.MUTED);
        d.bar(x + 28, y + 21, w - 78, 3, anim("in:" + key, frac, 6f), prot ? (float) Guard.limit(s) / s.getMaxDamage() : 0f, Col.argb(color, 0.6f), Col.argb(color, 1f));
        d.right(Alerts.num(Guard.remaining(s)), x + w - 24, y + 19.3f, d.small(), Theme.MUTED);
        // Kalkan düğmesi: bu eşya türünü koru ya da bırak
        float bx = x + w - 11.5f, bh = anim(key + "s", hover(x + w - 22, y, 22, 30) ? 1 : 0, 16f);
        d.shield(bx, y + 15, 12 + bh * 2, anim(key + "l", prot ? 1 : 0, 9f), seconds(), prot ? Col.argb(theme.a(), 1f) : 0xFF5A6473, Col.argb(theme.a(), 0.9f), Col.argb(theme.b(), 0.9f));
        hit(x + w - 22, y, 22, 30, (a, b) -> {
            setProtected(id, !prot);
            ripple(a, b, prot ? 0x949DAC : theme.a());
            click(prot ? 0.8f : 1.25f);
        });
        d.alpha = before;
    }

    private void setProtected(String id, boolean on) {
        Config.Rule r = cfg.find(id);
        if (r == null) {
            if (cfg.all && on) return;
            r = new Config.Rule(id);
            cfg.rules.addFirst(r);
        }
        r.on = on;
        // Genel davranışla aynı hale gelen kural listede kalabalık etmesin
        if (r.limit == 0 && r.on == cfg.all) cfg.rules.remove(r);
    }

    // --- Eşyalar ---

    private void items(float x, float y, float w, float h) {
        segment("scope", x, y, w, 20, new String[] {"Tüm itemler", "Sadece seçtiklerim"}, cfg.all ? 0 : 1, i -> cfg.all = i == 0);
        y += 26;
        h -= 26;
        float listW = Math.min(140, w * 0.42f), gridW = w - listW - 8;
        int cols = Math.max(4, (int) ((gridW - 5) / CELL));

        boolean foc = search.isFocused();
        float fa = anim("search", foc ? 1 : hover(x, y, gridW, 17) ? 0.4f : 0, 12f);
        d.round(x, y, gridW, 17, 6, Col.mix(0x40000000, 0x73000000, fa));
        d.stroke(x, y, gridW, 17, 6, 0.7f, Col.mix(0x1AFFFFFF, Col.argb(theme.a(), 0.9f), fa));
        d.ring(x + 9.5f, y + 7.8f, 3.4f, 1f, Theme.MUTED);
        d.line(x + 12, y + 10.4f, x + 14.2f, y + 12.6f, 1.2f, Theme.MUTED);
        search.setX((int) x + 19);
        search.setY((int) y + 5);
        search.setWidth((int) gridW - 36);
        if (query.isEmpty() && !foc) d.text("Eşya ara…", x + 19, y + 4.7f, Theme.FAINT);
        if (d.alpha > 0.6f) {
            d.flush();
            search.extractRenderState(d.g, (int) mx, (int) my, 0f);
        }
        if (!query.isEmpty()) {
            cross(x + gridW - 9, y + 8.5f, 2.6f, hover(x + gridW - 16, y, 16, 17) ? Theme.TEXT : Theme.MUTED);
            hit(x + gridW - 16, y, 16, 17, (a, b) -> search.setValue(""));
        }
        float fx = x;
        for (int i = 0; i < FILTERS.length; i++) {
            int idx = i;
            fx += chip("f" + i, fx, y + 22, FILTERS[i], filter == i, () -> {
                filter = idx;
                refilter();
            }) + 3;
        }

        float gy = y + 40, gh = h - 40;
        d.round(x, gy, gridW, gh, 7, 0x33000000);
        int rows = (shown.size() + cols - 1) / cols;
        float inner = (gridW - cols * CELL) / 2f, sc = scroll("grid", x, gy, gridW, gh, rows * CELL + 6);
        beginClip(x, gy, gridW, gh);
        Catalog.Entry tip = null;
        int first = Math.max(0, (int) ((sc - 3) / CELL)), last = Math.min(rows, (int) ((sc + gh) / CELL) + 1);
        // Önce tüm zeminler (tek parça), sonra eşyalar
        for (int pass = 0; pass < 2; pass++) {
            for (int i = first * cols; i < Math.min(shown.size(), last * cols); i++) {
                int r = i / cols, c = i % cols;
                Catalog.Entry e = shown.get(i);
                float px = x + inner + c * CELL, py = gy + 3 + r * CELL - sc;
                float born = Math.clamp((pageTime - ((r - first) + c) * 0.014f) / 0.22f, 0f, 1f);
                if (born <= 0f) continue;
                Config.Rule rule = cfg.find(e.id);
                boolean hv = hover(px, py, CELL, CELL), prot = cfg.all ? rule == null || rule.on : rule != null && rule.on;
                float ha = anim("c" + e.id, hv ? 1 : 0, 18f), sa = anim("s" + e.id, rule != null ? 1 : 0, 11f);
                if (pass == 0) {
                    if (hv) tip = e;
                    if (ha > 0.01f) d.round(px + 1, py + 1, CELL - 2, CELL - 2, 5, Col.argb(0xFFFFFF, 0.10f * ha));
                    if (sa > 0.01f) {
                        int col = rule != null && !rule.on ? 0x949DAC : theme.a();
                        float g = (1f - Ease.outBack(sa)) * 5f;
                        d.round(px + 1 + g, py + 1 + g, CELL - 2 - g * 2, CELL - 2 - g * 2, 5, Col.argb(col, 0.18f * sa));
                        d.stroke(px + 1 + g, py + 1 + g, CELL - 2 - g * 2, CELL - 2 - g * 2, 5, 0.9f, Col.argb(col, sa * (0.7f + 0.25f * pulse(3f))));
                    }
                    hit(px, py, CELL, CELL, (a, b) -> toggleRule(e, px + CELL / 2, py + CELL / 2));
                } else {
                    d.item(e.icon, px + CELL / 2, py + CELL / 2, 14f * Ease.outBack(born) * (1f + 0.16f * ha));
                    if (!prot && cfg.all) {
                        d.flush();
                        d.g.nextStratum();
                        d.round(px + 3, py + 3, CELL - 6, CELL - 6, 4, 0x99101318);
                        cross(px + CELL / 2, py + CELL / 2, 3f, 0xFF000000 | Theme.BAD);
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            d.center("Eşleşen eşya yok", x + gridW / 2, gy + gh / 2 - 8, 1f, Theme.MUTED);
            d.center("Başka bir ad ya da kategori dene", x + gridW / 2, gy + gh / 2 + 4, d.small(), Theme.FAINT);
        }
        endClip();
        scrollbar("grid", x + gridW - 3, gy + 4, gh - 8);

        rules(x + gridW + 8, y, listW, h);
        if (tip != null) tooltip(tip);
    }

    private void toggleRule(Catalog.Entry e, float x, float y) {
        Config.Rule r = cfg.find(e.id);
        if (r != null) {
            remove(r);
            click(0.8f);
        } else {
            forget("in:rule" + e.id);
            forget("ry" + e.id);
            cfg.rules.addFirst(new Config.Rule(e.id));
            scrollTop("rules");
            ripple(x, y, theme.a());
            click(1.25f);
        }
    }

    private void remove(Config.Rule r) {
        cfg.rules.remove(r);
        forget("in:rule" + r.id);
        forget("ry" + r.id);
    }

    private void rules(float x, float y, float w, float h) {
        float s = d.small();
        d.text((cfg.all ? "Özel kural " : "Seçili ") + cfg.rules.size(), x + 1, y + 4.7f, Theme.TEXT);
        if (!cfg.rules.isEmpty()) {
            String label = clearArmed > 0f ? "Emin misin?" : "Temizle";
            float tw = d.width(label) * s;
            d.right(label, x + w - 1, y + 6, s, clearArmed > 0f ? 0xFF000000 | Theme.BAD : hover(x + w - tw - 6, y, tw + 6, 17) ? Theme.TEXT : Theme.MUTED);
            hit(x + w - tw - 6, y, tw + 6, 17, (a, b) -> {
                if (clearArmed > 0f) for (Config.Rule r : List.copyOf(cfg.rules)) remove(r);
                click(clearArmed > 0f ? 0.7f : 1f);
                clearArmed = clearArmed > 0f ? 0f : 2.5f;
            });
        }
        float ly = y + 20, lh = h - 20;
        d.round(x, ly, w, lh, 7, 0x33000000);
        if (cfg.rules.isEmpty()) {
            float cx = x + w / 2, cy = ly + lh / 2;
            d.shield(cx, cy - 24, 24, cfg.all ? 1f : 0.12f, seconds(), Col.argb(cfg.all ? theme.a() : 0x7D8796, 0.9f), Col.argb(theme.a(), 0.8f), Col.argb(theme.b(), 0.8f));
            d.center(cfg.all ? "Hepsi korunuyor" : "Henüz seçim yok", cx, cy - 3, 1f, Theme.TEXT);
            d.center(cfg.all ? "Farklı sınır vermek ya da muaf" : "Korumak istediğin eşyalara", cx, cy + 11, s, Theme.MUTED);
            d.center(cfg.all ? "tutmak için soldan eşya seç" : "soldan tıkla", cx, cy + 20, s, Theme.MUTED);
            return;
        }
        float sc = scroll("rules", x, ly, w, lh, cfg.rules.size() * ROW + 6);
        beginClip(x, ly, w, lh);
        for (int i = 0; i < cfg.rules.size(); i++) {
            Config.Rule r = cfg.rules.get(i);
            float ry = ly + 3 + anim("ry" + r.id, i * ROW, 14f) - sc;
            if (ry <= ly + lh && ry + ROW >= ly) ruleRow(r, x + 3, ry, w - 6);
        }
        endClip();
        scrollbar("rules", x + w - 2.5f, ly + 4, lh - 8);
    }

    private void ruleRow(Config.Rule r, float x, float y, float w) {
        Catalog.Entry e = Catalog.get(r.id);
        float in = anim("in:rule" + r.id, 1, 12f), h = ROW - 3, s = d.small(), before = d.alpha;
        d.alpha *= in;
        x += (1f - in) * 24f;
        float ha = anim("rh" + r.id, hover(x, y, w, h) ? 1 : 0, 14f), on = anim("ro" + r.id, r.on ? 1 : 0, 12f);
        d.round(x, y, w, h, 6, Col.mix(Theme.CARD, Theme.CARD_HOVER, ha));
        if (e != null) d.item(e.icon, x + 13, y + 12, 14);
        d.text(d.ellipsis(e != null ? e.name : r.id, w - 58), x + 24, y + 8, Col.mix(Theme.FAINT, Theme.TEXT, 0.3f + 0.7f * on));
        toggle("rt" + r.id, x + w - 31, y + 7.5f, 17, 8.5f, r.on, () -> r.on = !r.on);
        cross(x + w - 6.5f, y + 11.8f, 2.2f, hover(x + w - 12, y + 5, 12, 13) ? 0xFF000000 | Theme.BAD : Theme.FAINT);
        hit(x + w - 12, y + 5, 12, 13, (a, b) -> {
            remove(r);
            click(0.75f);
        });

        float ty = y + 28;
        if (!r.on) {
            d.text("Korunmuyor, kırılabilir", x + 6, ty - 3, s, Theme.MUTED);
        } else if (e != null) {
            // Sürükleyince bu eşyaya özel sınır; sağdaki değere tıklayınca genele döner
            int max = e.max, lim = Guard.limit(max, r.limit);
            boolean own = r.limit > 0;
            String val = own ? Alerts.num(lim) : "genel " + Alerts.num(lim);
            float vw = 40, tw = w - vw - 14, tx = x + 7, p = anim("rv" + r.id, (float) Math.sqrt((lim - 1f) / Math.max(1, max - 2)), 20f);
            d.round(tx, ty - 1.5f, tw, 3, 1.5f, 0xFF232A34);
            d.roundH(tx, ty - 1.5f, Math.max(3, tw * p), 3, 1.5f, Col.argb(own ? theme.b() : 0x5A6473, 1f), Col.argb(own ? theme.a() : 0x7D8796, 1f));
            d.circle(tx + tw * p, ty, 3f + ha * 0.5f, 0xFFFFFFFF);
            boolean vh = own && hover(x + w - vw - 2, ty - 6, vw + 2, 12);
            d.right(vh ? "sıfırla" : val, x + w - 5, ty - 2.6f, s, vh ? Theme.TEXT : own ? Col.argb(theme.a(), 1f) : Theme.MUTED);
            dragHit(tx - 4, ty - 6, tw + 8, 12, tx, tw, v -> r.limit = Math.clamp(1 + Math.round(v * v * (max - 2)), Guard.MIN_LIMIT, Math.max(Guard.MIN_LIMIT, max - 1)));
            if (own) hit(x + w - vw - 2, ty - 6, vw + 2, 12, (a, b) -> {
                r.limit = 0;
                click(0.9f);
            });
        }
        d.alpha = before;
    }

    private void tooltip(Catalog.Entry e) {
        Config.Rule r = cfg.find(e.id);
        float s = d.small();
        boolean prot = cfg.all ? r == null || r.on : r != null && r.on;
        String l1 = Alerts.num(e.max) + " dayanıklılık, " + (prot ? Alerts.num(Guard.limit(e.max, r == null ? 0 : r.limit)) + " kalınca kilitlenir" : "korunmuyor");
        String l2 = r != null ? "Listeden çıkarmak için tıkla" : cfg.all ? "Özel kural eklemek için tıkla" : "Korumak için tıkla";
        float w = Math.max(d.width(e.name), Math.max(d.width(l1), d.width(l2)) * s) + 12, h = 32;
        float x = (float) Math.min(mx + 9, width - w - 4), y = (float) Math.max(4, my - h - 4);
        d.flush();
        d.g.nextStratum();
        d.round(x, y, w, h, 5, 0xF2090B10);
        d.stroke(x, y, w, h, 5, 0.6f, Col.argb(prot ? theme.a() : 0x7D8796, 0.6f));
        d.text(e.name, x + 6, y + 4, Theme.TEXT);
        d.text(l1, x + 6, y + 14.5f, s, Theme.MUTED);
        d.text(l2, x + 6, y + 22.5f, s, Theme.FAINT);
    }

    // --- Koruma ---

    private void guard(float x, float y, float w, float h) {
        float cw = (w - 6) / 2, y0 = beginPage("guard", x, y, w, h, 238), s = d.small();
        preview(x, y0, w);
        d.text("Kilit sınırı", x + 1, y0 + 63, Theme.TEXT);
        segment("unit", x + w - 110, y0 + 58, 110, 16, new String[] {"Puan", "Yüzde"}, cfg.percent ? 1 : 0, i -> cfg.percent = i == 1);
        if (cfg.percent) {
            slider(1, x, y0 + 76, w, "Kalan dayanıklılık", "%" + cfg.pct, (cfg.pct - 1) / 49f, v -> cfg.pct = 1 + (int) Math.round(v * 49));
        } else {
            // Küçük sayılarda ince ayar için karekök ölçek
            slider(1, x, y0 + 76, w, "Kalan dayanıklılık", cfg.points + " puan", (float) Math.sqrt((cfg.points - 5) / 995f), v -> cfg.points = 5 + (int) Math.round(v * v * 199) * 5);
        }
        d.text(cfg.percent ? "Her eşyanın kendi ömrüne göre hesaplanır." : "Ömrü bu sayıdan kısa eşyalarda (altın kazma gibi) sınır kendiliğinden %20 olur.", x + 1, y0 + 105, s, Theme.FAINT);
        float c0 = y0 + 118;
        card(2, x, c0, cw, "Kazmayı durdur", "Blok kırılmaz", cfg.mine, () -> cfg.mine = !cfg.mine);
        card(3, x + cw + 6, c0, cw, "Vurmayı durdur", "Canlılara saldırılmaz", cfg.attack, () -> cfg.attack = !cfg.attack);
        card(4, x, c0 + 38, cw, "Sağ tıkı durdur", "Yay, kalkan, olta, çapa…", cfg.use, () -> cfg.use = !cfg.use);
        card(5, x + cw + 6, c0 + 38, cw, "Yedeğe geç", "Hotbar'daki sağlam alet", cfg.swap, () -> cfg.swap = !cfg.swap);
        d.text("Acil durumda " + keyName(DuraGuardClient.BYPASS) + " tuşunu basılı tutarsan hiçbir şey durdurulmaz.", x + 1, c0 + 80, s, Theme.MUTED);
        endPage("guard", x, y, w, h);
    }

    /** Sınırın ne yaptığını gösteren küçük sahne: kazma yıpranır, çizgiye gelince kilitlenir. */
    private void preview(float x, float y, float w) {
        float cycle = seconds() % 4.2f, wear = Ease.outCubic(Math.clamp(cycle / 2.3f, 0f, 1f)) * 0.35f + 0.65f * Math.clamp(cycle / 2.3f, 0f, 1f);
        int max = demoPick.getMaxDamage(), limit = Guard.limit(max, 0);
        float lim = (float) limit / max, frac = 1f - (1f - lim) * wear;
        boolean stopped = cycle >= 2.3f;
        float since = cycle - 2.3f, fade = Math.min(1f, (4.2f - cycle) / 0.3f) * Math.min(1f, cycle / 0.2f);
        int col = stopped ? Theme.BAD : frac < lim + 0.18f ? Theme.WARN : Theme.GOOD;
        d.round(x, y, w, 50, 9, (a, b) -> Col.mix(Col.argb(col, 0.14f), Theme.CARD, (a - x) / w * 1.3f));
        float before = d.alpha;
        d.alpha *= fade;
        // Kazarken sallanır, kilitlenince titreyip durur
        float swing = stopped ? (since < 0.4f ? (float) Math.sin(since * 50) * 0.12f * (1f - since / 0.4f) : 0f) : -0.35f + 0.45f * Math.abs((float) Math.sin(cycle * 7f));
        d.flush();
        d.g.pose().pushMatrix();
        d.g.pose().translate(x + 27, y + 25);
        d.g.pose().rotate(swing);
        d.item(demoPick, 0, 0, 24);
        d.g.pose().popMatrix();
        d.text(stopped ? "Kilitlendi, kazma durdu" : "Kazıyor…", x + 54, y + 10, Theme.TEXT);
        d.right(Alerts.num(Math.round(frac * max)) + " / " + Alerts.num(max), x + w - 40, y + 11.5f, d.small(), Theme.MUTED);
        d.bar(x + 54, y + 29, w - 94, 5, frac, lim, Col.argb(col, 0.6f), Col.argb(col, 1f));
        float pop = stopped ? Ease.outBack(Math.clamp(since / 0.3f, 0f, 1f)) : 0f;
        if (stopped && since < 0.7f) d.ring(x + w - 20, y + 25, 8 + since * 22, 1.2f, Col.argb(Theme.BAD, 0.6f * (1f - since / 0.7f)));
        d.lock(x + w - 20, y + 25, 13 + 3 * pop, 1f - Math.clamp(pop, 0f, 1f), stopped ? 0xFF000000 | Theme.BAD : 0xFF5A6473);
        d.alpha = before;
    }

    // --- Uyarı ---

    private void alerts(float x, float y, float w, float h) {
        float cw = (w - 6) / 2, y0 = beginPage("alerts", x, y, w, h, 252);
        card(0, x, y0, cw, "Uyarı kartı", "Nişangâhın altında çıkar", cfg.cards, () -> cfg.cards = !cfg.cards);
        card(1, x + cw + 6, y0, cw, "Kırmızı kenar", "Durdurunca ekran parlar", cfg.vignette, () -> cfg.vignette = !cfg.vignette);
        card(2, x, y0 + 38, cw, "Canlı gösterge", "Elindeki eşyanın kalanı", cfg.hud, () -> cfg.hud = !cfg.hud);
        card(3, x + cw + 6, y0 + 38, cw, "Hotbar kilidi", "Kilitlinin köşesinde simge", cfg.hotbar, () -> cfg.hotbar = !cfg.hotbar);
        card(4, x, y0 + 76, cw, "Zırhı izle", "Zırh ve elytra azalınca uyar", cfg.armor, () -> cfg.armor = !cfg.armor);
        card(5, x + cw + 6, y0 + 76, cw, "Uyarı sesi", "Kilitlenince çalar", cfg.sound, () -> cfg.sound = !cfg.sound);
        slider(6, x, y0 + 116, w, "Erken uyarı", cfg.early == 0 ? "kapalı" : "kilide " + cfg.early + " kala", cfg.early / 300f, v -> cfg.early = (int) Math.round(v * 30) * 10);
        slider(7, x, y0 + 148, w, "Ses düzeyi", "%" + Math.round(cfg.volume * 100), cfg.volume, v -> cfg.volume = Math.round(v * 20) / 20f);
        segment("sound", x, y0 + 184, w, 20, Alerts.SOUND_NAMES, cfg.soundKind, i -> {
            cfg.soundKind = i;
            Alerts.play(1f);
        });
        float by = y0 + 214, ha = anim("demo", hover(x, by, w, 24) ? 1 : 0, 14f);
        d.glow(x, by, w, 24, 8, 6, Col.argb(theme.a(), 0.20f * ha));
        d.roundH(x, by, w, 24, 8, Col.argb(theme.a(), 0.85f + 0.15f * ha), Col.argb(theme.b(), 0.85f + 0.15f * ha));
        d.center("Uyarıyı dene", x + w / 2, by + 8, 1f, Theme.INK);
        hit(x, by, w, 24, (a, b) -> {
            ripple(a, b, theme.a());
            Alerts.demo();
        });
        endPage("alerts", x, y, w, h);
    }

    // --- Ayarlar ---

    private void settings(float x, float y, float w, float h) {
        float y0 = beginPage("settings", x, y, w, h, 220), s = d.small();
        d.text("Tema", x + 1, y0, Theme.TEXT);
        float tw = (w - 6 * (Theme.ALL.length - 1)) / Theme.ALL.length;
        for (int i = 0; i < Theme.ALL.length; i++) {
            int idx = i;
            Theme t = Theme.ALL[i];
            float tx = x + i * (tw + 6), ty = y0 + 13;
            float ha = anim("th" + i, hover(tx, ty, tw, 40) ? 1 : 0, 14f), sa = anim("ts" + i, cfg.theme == i ? 1 : 0, 12f);
            d.round(tx, ty, tw, 40, 7, Col.mix(Theme.CARD, Theme.CARD_HOVER, ha));
            d.shield(tx + tw / 2, ty + 15 - ha, 18, 0.35f + 0.65f * Math.max(sa, ha * 0.6f), seconds() + i, Col.argb(t.a(), 1f), Col.argb(t.a(), 1f), Col.argb(t.b(), 1f));
            if (sa > 0.01f) d.stroke(tx, ty, tw, 40, 7, 0.9f, Col.argb(t.a(), sa));
            d.center(t.name(), tx + tw / 2, ty + 29, s, Col.mix(Theme.MUTED, Theme.TEXT, Math.max(ha, sa)));
            hit(tx, ty, tw, 40, (a, b) -> {
                cfg.theme = idx;
                ripple(a, b, t.a());
                click(1.2f);
            });
        }
        d.text("Canlı göstergenin yeri", x + 1, y0 + 63, Theme.TEXT);
        segment("pos", x, y0 + 75, w, 20, new String[] {"Hotbar solu", "Hotbar sağı", "Nişangâh altı"}, cfg.hudPos, i -> cfg.hudPos = i);
        card(1, x, y0 + 102, w, "Menü sesi", "Menüdeki tıklama sesleri", cfg.uiSounds, () -> cfg.uiSounds = !cfg.uiSounds);

        float ky = y0 + 145;
        d.text("Tuşlar", x + 1, ky, Theme.TEXT);
        KeyMapping[] keys = {DuraGuardClient.MENU, DuraGuardClient.TOGGLE, DuraGuardClient.BYPASS};
        for (int i = 0; i < keys.length; i++) {
            float yy = ky + 13 + i * 18;
            d.round(x, yy, w, 16, 5, Theme.CARD);
            d.text(Component.translatable(keys[i].getName()).getString(), x + 7, yy + 5, s, Theme.MUTED);
            String k = keyName(keys[i]);
            float kw = d.width(k) * s + 8;
            d.round(x + w - kw - 4, yy + 2.5f, kw, 11, 3, Col.argb(theme.a(), 0.22f));
            d.text(k, x + w - kw, yy + 5.2f, s, Theme.TEXT);
        }
        d.text("Değiştirmek için: Seçenekler › Kontroller › Tuş Atamaları", x + 1, ky + 69, s, Theme.FAINT);
        endPage("settings", x, y, w, h);
    }

    private static String keyName(KeyMapping k) {
        return k.isUnbound() ? "atanmadı" : k.getTranslatedKeyMessage().getString();
    }

    // --- Girdi ---

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (closing) return true;
        boolean overSearch = tab == Tab.ITEMS && search.isMouseOver(e.x(), e.y());
        if (!overSearch) setFocused(null);
        return press(e.x(), e.y()) || overSearch && super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (closing) return true;
        if (!search.isFocused() && DuraGuardClient.MENU.matches(e)) {
            onClose();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        // Yazmaya başlayınca arama kendiliğinden odaklansın (menüyü açan tuşun harfi hariç)
        if (!search.isFocused() && tab == Tab.ITEMS && seconds() > 0.5f && e.isAllowedChatCharacter() && e.codepoint() != ' ') setFocused(search);
        return super.charTyped(e);
    }
}
