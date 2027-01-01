package com.yukasu.duraguard.gui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.yukasu.duraguard.Col;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;

/**
 * Kenarları yumuşatılmış şekiller. Köşeler geometriyle çizilir, dıştaki bir piksellik şeffaf şerit kenarı yumuşatır.
 * Ardışık şekiller tek GUI öğesinde birikir; metin, eşya veya dönüşüm gelince gönderilir.
 */
final class Draw {
    @FunctionalInterface
    interface Paint {
        int at(float x, float y);
    }

    final GuiGraphicsExtractor g;
    final Font font;
    private final float guiScale;
    private float scale = 1f;
    /** Her rengin saydamlığı bununla çarpılır (açılış ve sekme geçişleri). */
    float alpha = 1f;

    private float[] xy = new float[4096];
    private int[] cols = new int[2048];
    private int n;
    private float minX, minY, maxX, maxY;

    Draw(GuiGraphicsExtractor g) {
        this.g = g;
        Minecraft mc = Minecraft.getInstance();
        font = mc.font;
        guiScale = (float) mc.getWindow().getGuiScale();
    }

    // --- Biriktirme ---

    private void v(float x, float y, int c) {
        if (n * 2 + 2 > xy.length) {
            xy = Arrays.copyOf(xy, xy.length * 2);
            cols = Arrays.copyOf(cols, cols.length * 2);
        }
        if (n == 0) {
            minX = maxX = x;
            minY = maxY = y;
        } else {
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        xy[n * 2] = x;
        xy[n * 2 + 1] = y;
        cols[n++] = alpha >= 1f ? c : Col.mulAlpha(c, alpha);
    }

    void flush() {
        if (n == 0) return;
        Matrix3x2f pose = new Matrix3x2f(g.pose());
        ScreenRectangle scissor = g.scissorStack.peek();
        int x = (int) Math.floor(minX), y = (int) Math.floor(minY);
        ScreenRectangle b = new ScreenRectangle(x, y, (int) Math.ceil(maxX) - x, (int) Math.ceil(maxY) - y).transformMaxBounds(pose);
        if (scissor != null) b = scissor.intersection(b);
        if (b != null) g.guiRenderState.addGuiElement(new Shape(Arrays.copyOf(xy, n * 2), Arrays.copyOf(cols, n), pose, scissor, b));
        n = 0;
    }

    private record Shape(float[] xy, int[] cols, Matrix3x2f pose, ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer out) {
            for (int i = 0; i < cols.length; i++) out.addVertexWith2DPose(pose, xy[i * 2], xy[i * 2 + 1]).setColor(cols[i]);
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }
    }

    // --- Dönüşüm ve kırpma ---

    void push(float x, float y, float s) {
        flush();
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        scale *= s;
    }

    void pop(float s) {
        flush();
        g.pose().popMatrix();
        scale /= s;
    }

    void clip(float x, float y, float w, float h) {
        flush();
        g.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
    }

    void unclip() {
        flush();
        g.disableScissor();
    }

    // --- Şekiller ---

    /** Bir ekran pikseli kaç GUI birimi. */
    float px() {
        return 1f / (guiScale * scale);
    }

    void rect(float x, float y, float w, float h, int c) {
        quad(x, y, w, h, c, c, c, c);
    }

    /** Köşe renkleri: sol üst, sağ üst, sağ alt, sol alt. */
    void quad(float x, float y, float w, float h, int tl, int tr, int br, int bl) {
        v(x, y, tl);
        v(x, y + h, bl);
        v(x + w, y + h, br);
        v(x + w, y, tr);
    }

    private static final int SEG = 6;

    /** Saat yönünün tersine (ekranda) köşe noktaları; e: dışa doğru genişletme. r sırası: sol üst, sol alt, sağ alt, sağ üst. */
    private static float[] contour(float x, float y, float w, float h, float[] r, float e) {
        float[] p = new float[(SEG + 1) * 8];
        int k = 0;
        for (int c = 0; c < 4; c++) {
            float rad = Math.min(r[c], Math.min(w, h) / 2f);
            float ccx = c == 0 || c == 1 ? x + rad : x + w - rad;
            float ccy = c == 0 || c == 3 ? y + rad : y + h - rad;
            float out = Math.max(0f, rad + e);
            // Yarıçap eksiye düşerse köşeyi içeri kaydır
            float under = Math.min(0f, rad + e);
            ccx += c == 0 || c == 1 ? -under : under;
            ccy += c == 0 || c == 3 ? -under : under;
            for (int i = 0; i <= SEG; i++) {
                double a = Math.PI * 1.5 - (c + (double) i / SEG) * Math.PI / 2;
                p[k++] = ccx + (float) Math.cos(a) * out;
                p[k++] = ccy + (float) Math.sin(a) * out;
            }
        }
        return p;
    }

    private void band(float[] in, float[] out, Paint pin, Paint pout) {
        int m = in.length / 2;
        for (int i = 0; i < m; i++) {
            int j = (i + 1) % m;
            float ax = in[i * 2], ay = in[i * 2 + 1], bx = in[j * 2], by = in[j * 2 + 1];
            float cx = out[j * 2], cy = out[j * 2 + 1], dx = out[i * 2], dy = out[i * 2 + 1];
            v(ax, ay, pin.at(ax, ay));
            v(dx, dy, pout.at(dx, dy));
            v(cx, cy, pout.at(cx, cy));
            v(bx, by, pin.at(bx, by));
        }
    }

    private static Paint faded(Paint p, float m) {
        return m == 0f ? (x, y) -> p.at(x, y) & 0xFFFFFF : (x, y) -> Col.mulAlpha(p.at(x, y), m);
    }

    void round(float x, float y, float w, float h, float r, int c) {
        round(x, y, w, h, new float[] {r, r, r, r}, (a, b) -> c);
    }

    void round(float x, float y, float w, float h, float r, Paint p) {
        round(x, y, w, h, new float[] {r, r, r, r}, p);
    }

    void round(float x, float y, float w, float h, float[] r, Paint p) {
        if (w <= 0f || h <= 0f) return;
        float f = px() / 2f;
        float[] in = contour(x, y, w, h, r, -f);
        float cx = x + w / 2f, cy = y + h / 2f;
        int cc = p.at(cx, cy), m = in.length / 2;
        for (int i = 0; i < m; i += 2) { // iki dilim bir dörtgen
            int j = (i + 1) % m, k = (i + 2) % m;
            v(cx, cy, cc);
            v(in[i * 2], in[i * 2 + 1], p.at(in[i * 2], in[i * 2 + 1]));
            v(in[j * 2], in[j * 2 + 1], p.at(in[j * 2], in[j * 2 + 1]));
            v(in[k * 2], in[k * 2 + 1], p.at(in[k * 2], in[k * 2 + 1]));
        }
        band(in, contour(x, y, w, h, r, f), p, faded(p, 0f));
    }

    /** Yatay geçişli yuvarlak dikdörtgen. */
    void roundH(float x, float y, float w, float h, float r, int left, int right) {
        round(x, y, w, h, r, (px, py) -> Col.mix(left, right, (px - x) / w));
    }

    void stroke(float x, float y, float w, float h, float r, float t, Paint p) {
        float[] rr = {r, r, r, r};
        float f = px() / 2f;
        float[] a = contour(x, y, w, h, rr, -t - f), b = contour(x, y, w, h, rr, -t + f), c = contour(x, y, w, h, rr, -f), d = contour(x, y, w, h, rr, f);
        Paint zero = faded(p, 0f);
        band(a, b, zero, p);
        band(b, c, p, p);
        band(c, d, p, zero);
    }

    void stroke(float x, float y, float w, float h, float r, float t, int c) {
        stroke(x, y, w, h, r, t, (a, b) -> c);
    }

    /** Şeklin dışına doğru sönen ışık veya gölge. */
    void glow(float x, float y, float w, float h, float r, float spread, int c) {
        float[] rr = {r, r, r, r};
        Paint p = (a, b) -> c;
        float[] prev = contour(x, y, w, h, rr, -px());
        float prevA = 1f;
        for (int i = 1; i <= 4; i++) {
            float t = i / 4f, a = (1f - t) * (1f - t);
            float[] next = contour(x, y, w, h, rr, spread * t);
            band(prev, next, faded(p, prevA), faded(p, a));
            prev = next;
            prevA = a;
        }
    }

    void circle(float cx, float cy, float r, int c) {
        round(cx - r, cy - r, r * 2, r * 2, r, c);
    }

    void ring(float cx, float cy, float r, float t, int c) {
        int seg = Math.clamp((int) (r * 1.6f), 24, 96);
        float f = px() / 2f;
        float[] rad = {r - t - f, r - t + f, r - f, r + f};
        int z = c & 0xFFFFFF;
        int[] col = {z, c, c, z};
        for (int i = 0; i < seg; i++) {
            double a0 = -i * Math.PI * 2 / seg, a1 = -(i + 1) * Math.PI * 2 / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            for (int k = 0; k < 3; k++) {
                float in = Math.max(0f, rad[k]), out = Math.max(0f, rad[k + 1]);
                v(cx + c0 * in, cy + s0 * in, col[k]);
                v(cx + c0 * out, cy + s0 * out, col[k + 1]);
                v(cx + c1 * out, cy + s1 * out, col[k + 1]);
                v(cx + c1 * in, cy + s1 * in, col[k]);
            }
        }
    }

    /** Radar süpürmesi: angle açısında parlak, geriye doğru sönen dilim. */
    void sweep(float cx, float cy, float r, float angle, float length, int c) {
        int seg = 14;
        for (int i = 0; i < seg; i++) {
            float t0 = (float) i / seg, t1 = (float) (i + 1) / seg;
            float a0 = angle - t0 * length, a1 = angle - t1 * length;
            int c0 = Col.mulAlpha(c, (1f - t0) * (1f - t0)), c1 = Col.mulAlpha(c, (1f - t1) * (1f - t1));
            v(cx, cy, c0);
            v(cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, c0);
            v(cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, c1);
            v(cx, cy, c1);
        }
    }

    void line(float x0, float y0, float x1, float y1, float t, int c) {
        float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4f) return;
        float nx = -dy / len, ny = dx / len, f = px() / 2f;
        float[] off = {-t / 2 - f, -t / 2 + f, t / 2 - f, t / 2 + f};
        int z = c & 0xFFFFFF;
        int[] col = {z, c, c, z};
        for (int k = 0; k < 3; k++) {
            float a = off[k], b = off[k + 1];
            v(x0 + nx * a, y0 + ny * a, col[k]);
            v(x0 + nx * b, y0 + ny * b, col[k + 1]);
            v(x1 + nx * b, y1 + ny * b, col[k + 1]);
            v(x1 + nx * a, y1 + ny * a, col[k]);
        }
    }

    // --- Metin ve eşya ---

    int width(String s) {
        return font.width(s);
    }

    void text(String s, float x, float y, int c) {
        text(s, x, y, 1f, c);
    }

    void text(String s, float x, float y, float s0, int c) {
        int col = Col.mulAlpha(c, alpha);
        if (col >>> 24 < 6 || s.isEmpty()) return;
        // Piksele oturt; yoksa yazı tipi bulanık/kırık görünür
        float p = px();
        push(Math.round(x / p) * p, Math.round(y / p) * p, s0);
        g.text(font, s, 0, 0, col, false);
        pop(s0);
    }

    /** Küçük yazı için, ekran pikseline tam oturan ölçek. */
    float small() {
        return Math.max(1f, Math.round(guiScale * 0.7f)) / guiScale;
    }

    void center(String s, float cx, float y, float s0, int c) {
        text(s, cx - font.width(s) * s0 / 2f, y, s0, c);
    }

    void right(String s, float x1, float y, float s0, int c) {
        text(s, x1 - font.width(s) * s0, y, s0, c);
    }

    String ellipsis(String s, float maxWidth) {
        if (font.width(s) <= maxWidth) return s;
        return font.plainSubstrByWidth(s, (int) maxWidth - font.width("…")).stripTrailing() + "…";
    }

    /** cx, cy: merkez; size: kenar uzunluğu. */
    void item(ItemStack stack, float cx, float cy, float size) {
        if (stack.isEmpty() || size < 1f) return;
        float s = size / 16f;
        push(cx - size / 2f, cy - size / 2f, s);
        g.fakeItem(stack, 0, 0);
        pop(s);
    }

    // --- Bu moda özel şekiller ---

    interface Along {
        int at(float t);
    }

    /** a0'dan a1'e (ekranda saat yönünde) yay; uçları yuvarlak. r dış yarıçap, t kalınlık. */
    void arc(float cx, float cy, float r, float t, float a0, float a1, Along c) {
        float span = a1 - a0;
        if (span <= 0.001f) return;
        int seg = Math.max(2, (int) Math.ceil(span * Math.max(6f, r * 0.5f)));
        float f = px() / 2f;
        float[] rad = {r - t - f, r - t + f, r - f, r + f};
        float m = r - t / 2f;
        circle(cx + (float) Math.cos(a0) * m, cy + (float) Math.sin(a0) * m, t / 2f, c.at(0f));
        circle(cx + (float) Math.cos(a1) * m, cy + (float) Math.sin(a1) * m, t / 2f, c.at(1f));
        for (int i = seg; i > 0; i--) {
            float t0 = (float) i / seg, t1 = (float) (i - 1) / seg;
            float c0 = (float) Math.cos(a0 + span * t0), s0 = (float) Math.sin(a0 + span * t0), c1 = (float) Math.cos(a0 + span * t1), s1 = (float) Math.sin(a0 + span * t1);
            int k0 = c.at(t0), k1 = c.at(t1);
            for (int k = 0; k < 3; k++) {
                int i0 = k == 0 ? k0 & 0xFFFFFF : k0, o0 = k == 2 ? k0 & 0xFFFFFF : k0, i1 = k == 0 ? k1 & 0xFFFFFF : k1, o1 = k == 2 ? k1 & 0xFFFFFF : k1;
                v(cx + c0 * rad[k], cy + s0 * rad[k], i0);
                v(cx + c0 * rad[k + 1], cy + s0 * rad[k + 1], o0);
                v(cx + c1 * rad[k + 1], cy + s1 * rad[k + 1], o1);
                v(cx + c1 * rad[k], cy + s1 * rad[k], i1);
            }
        }
    }

    /** Kalkanın u (-1..1) sütunundaki alt kenarı; 0 üst, 1 uç. */
    private static float shieldBottom(float u) {
        return 0.42f + 0.58f * (float) Math.pow(1f - Math.abs(u), 0.62);
    }

    /** İçi level kadar dolu, yüzeyi dalgalanan kalkan. h: yükseklik. */
    void shield(float cx, float cy, float h, float level, float time, int line, int fillTop, int fillBottom) {
        float w = h * 0.84f, x0 = cx - w / 2f, y0 = cy - h / 2f;
        int n = 16;
        float[] ux = new float[n + 1];
        for (int i = 0; i <= n; i++) ux[i] = -(float) Math.cos(Math.PI * i / n); // kenarlarda sık
        for (int i = 0; i < n; i++) {
            float xa = x0 + (ux[i] + 1) / 2 * w, xb = x0 + (ux[i + 1] + 1) / 2 * w;
            float ba = y0 + shieldBottom(ux[i]) * h, bb = y0 + shieldBottom(ux[i + 1]) * h;
            quadPoints(xa, y0, xa, ba, xb, bb, xb, y0, Col.mulAlpha(fillBottom, 0.16f));
            if (level <= 0.001f) continue;
            float amp = level >= 0.999f ? 0f : 0.035f * h;
            float sa = y0 + (1f - level) * h + amp * (float) Math.sin(ux[i] * 3.2f + time * 2.4f), sb = y0 + (1f - level) * h + amp * (float) Math.sin(ux[i + 1] * 3.2f + time * 2.4f);
            sa = Math.clamp(sa, y0, ba);
            sb = Math.clamp(sb, y0, bb);
            int ta = Col.mix(fillTop, fillBottom, (sa - y0) / h), tb = Col.mix(fillTop, fillBottom, (sb - y0) / h);
            v(xa, sa, ta);
            v(xa, ba, fillBottom);
            v(xb, bb, fillBottom);
            v(xb, sb, tb);
        }
        float t = Math.max(px() * 1.5f, h * 0.075f);
        for (int i = 0; i < n; i++) {
            line(x0 + (ux[i] + 1) / 2 * w, y0 + shieldBottom(ux[i]) * h, x0 + (ux[i + 1] + 1) / 2 * w, y0 + shieldBottom(ux[i + 1]) * h, t, line);
        }
        line(x0, y0 + shieldBottom(-1) * h, x0, y0, t, line);
        line(x0 + w, y0, x0 + w, y0 + shieldBottom(1) * h, t, line);
        line(x0, y0, x0 + w, y0, t, line);
    }

    private void quadPoints(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int c) {
        v(ax, ay, c);
        v(bx, by, c);
        v(cx, cy, c);
        v(dx, dy, c);
    }

    /** Asma kilit; open 0..1 halkayı kaldırır. s: yaklaşık yükseklik. */
    void lock(float cx, float cy, float s, float open, int c) {
        float bw = s * 0.78f, bh = s * 0.52f, by = cy - s * 0.02f, r = s * 0.27f, lift = open * s * 0.2f, t = Math.max(px(), s * 0.13f);
        float top = by - s * 0.14f - lift;
        arc(cx, top, r, t, (float) Math.PI, (float) Math.PI * 2f, k -> c);
        line(cx - r + t / 2, top, cx - r + t / 2, by + t * 0.5f, t, c);
        line(cx + r - t / 2, top, cx + r - t / 2, open > 0.05f ? top + s * 0.1f : by + t * 0.5f, t, c);
        round(cx - bw / 2, by, bw, bh, s * 0.12f, c);
    }

    /** Dolu kısmı frac olan çubuk; limit konumunda kilit çizgisi. */
    void bar(float x, float y, float w, float h, float frac, float limit, int left, int right) {
        round(x, y, w, h, h / 2f, 0xFF232A34);
        if (limit > 0f) round(x, y, Math.max(h, w * limit), h, h / 2f, Col.argb(Theme.BAD, 0.28f));
        if (frac > 0.002f) roundH(x, y, Math.max(h, w * frac), h, h / 2f, left, right);
        if (limit > 0f) rect(x + w * limit - px(), y - 1f, px() * 2f, h + 2f, 0xD9FFFFFF);
    }
}
