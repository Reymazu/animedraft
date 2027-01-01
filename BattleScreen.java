package animedraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** HUD duel transparan: petarung 3D tetap terlihat di dunia, UI dan efek digambar di atasnya. Koordinat 640x360. */
class BattleScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF, GOLD = 0xFFFFCD28, BLACK = 0xFF000000;
    private static final int LX = 210, RX = 430, CY = 200;   // perkiraan posisi petarung di layar

    private record Pop(String text, int x, int y, int color, float size, long start) {}
    private record Move(int actor, String type, String fx, String name, int amount, int hpA, int hpB, int hitMs, long start) {}

    private final String[] name = new String[2], face = new String[2], ability = new String[2], art = new String[2];
    private final int[] max = {1, 1}, hp = {1, 1};
    private final float[] shown = {1, 1}, ghost = {1, 1};
    private final List<Pop> pops = new ArrayList<>();
    private Move move;
    private boolean landed;
    private long introAt, koAt, championAt, shakeUntil, flashAt, now, last;
    private int loser, flashColor, step = -1;
    private float shake;
    private String champion = "";
    private GuiGraphicsExtractor g;

    BattleScreen() {
        super(Component.literal("Draft Battle"));
    }

    // ---- data dari plugin ----

    void receive(DataInputStream in) throws IOException {
        int kind = in.readByte();
        long t = System.currentTimeMillis();
        if (kind == 1) {
            for (int i = 0; i < 2; i++) {
                name[i] = in.readUTF();
                face[i] = in.readUTF();
                art[i] = in.readUTF();
                ability[i] = in.readUTF();
                max[i] = Math.max(1, in.readShort());
                hp[i] = max[i];
                shown[i] = ghost[i] = max[i];
            }
            introAt = t;
            koAt = championAt = 0;
            move = null;
            step = -1;
            pops.clear();
        } else if (kind == 2) {
            move = new Move(in.readByte(), in.readUTF(), in.readUTF(), in.readUTF(), in.readShort(),
                    in.readShort(), in.readShort(), in.readShort(), t);
            landed = false;
            if (skill(move.type())) sound("epic", 1f);
        } else if (kind == 3) {
            loser = in.readByte();
            koAt = t;
            move = null;
            hp[loser] = 0;
            shake(9, 600);
            flash(WHITE);
            sound("legendary", 0.8f);
        } else if (kind == 4) {
            champion = in.readUTF();
            championAt = t;
            sound("winner", 1f);
        }
    }

    private static boolean skill(String type) {
        return !type.equals("HIT") && !type.equals("DODGED") && !type.equals("STUNNED");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int x, int y, float delta) {
        // sengaja kosong: dunia (arena 3D) harus tetap kelihatan
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float delta) {
        if (introAt == 0) return;
        g = graphics;
        now = System.currentTimeMillis();
        float dt = last == 0 ? 0 : Math.min(100, now - last) / 1000f;
        last = now;
        update(dt);

        float scale = Math.min(width / 640f, height / 360f);
        g.pose().pushMatrix();
        g.pose().translate((width - 640 * scale) / 2, (height - 360 * scale) / 2);
        g.pose().scale(scale, scale);
        if (now < shakeUntil) {
            g.pose().translate((float) Math.sin(now / 17.0) * shake, (float) Math.cos(now / 23.0) * shake);
        }
        vignette();
        if (move != null) {
            effects(move, now - move.start());
            textured(move, now - move.start());
        }
        bar(0);
        bar(1);
        if (move != null && skill(move.type())) cutIn(move, now - move.start());
        popups();
        if (now - introAt < 4300) intro(now - introAt);
        if (koAt > 0) knockout(now - koAt);
        if (championAt > 0) winner(now - championAt);
        long f = now - flashAt;
        if (f < 220) g.fill(-40, -40, 680, 400, alpha(flashColor, (int) (150 * (1 - f / 220f))));
        g.pose().popMatrix();
    }

    private void update(float dt) {
        if (move != null && !landed && now - move.start() >= move.hitMs()) land(move);
        for (int i = 0; i < 2; i++) {
            shown[i] += (hp[i] - shown[i]) * Math.min(1, dt * 12);
            ghost[i] += (hp[i] - ghost[i]) * Math.min(1, dt * 2.5f);
        }
        long t = now - introAt;
        int s = t < 1500 ? -1 : (int) Math.min(3, (t - 1500) / 700);
        if (s != step) {
            step = s;
            if (s >= 0) sound(s == 3 ? "rare" : "drum", s == 3 ? 1.2f : 0.8f + s * 0.2f);
        }
    }

    private void land(Move m) {
        landed = true;
        hp[0] = m.hpA();
        hp[1] = m.hpB();
        int me = m.actor(), op = 1 - me;
        int x = op == 0 ? LX : RX, mx = me == 0 ? LX : RX;
        switch (m.type()) {
            case "STUNNED" -> pops.add(new Pop("PUSING!", mx, 130, 0xFFFFE14D, 2.5f, now));
            case "DODGED" -> {
                pops.add(new Pop("MISS", x, 150, 0xFFBBBBBB, 2.5f, now));
                sound("throw", 1.4f);
            }
            case "HEAL" -> {
                pops.add(new Pop("+" + m.amount(), mx, 140, 0xFF5CFF7A, 3f, now));
                flash(0xFF5CFF7A);
                sound("detail", 1f);
            }
            case "SHIELD" -> {
                pops.add(new Pop("PERISAI " + m.amount(), mx, 140, 0xFF6FD8FF, 2.2f, now));
                sound("place", 0.6f);
            }
            default -> {
                boolean big = skill(m.type());
                pops.add(new Pop("-" + m.amount() + (big ? "!" : ""), x + (int) (now % 31) - 15, 145, big ? GOLD : 0xFFFF5C5C, big ? 3.5f : 2.2f, now));
                if (m.type().equals("STUN")) pops.add(new Pop("STUN", x, 185, 0xFFFFE14D, 2f, now));
                shake(big ? 7 : 2.5f, big ? 450 : 180);
                if (big) flash(color(m.fx()));
                sound(big ? "secret" : "place", big ? 1.3f : 0.8f);
            }
        }
    }

    // ---- textured effects, one look per ability ----

    /** Draws one effect texture centred on (x, y), turned by angle and squashed by flat. */
    private void art(String element, String kind, float x, float y, int size, float angle, float flat) {
        if (size < 2) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(1, flat);
        g.pose().rotate(angle);
        g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("animedraft", "textures/item/fx/" + element + "_" + kind + ".png"),
                -size / 2, -size / 2, 0, 0, size, size, size, size);
        g.pose().popMatrix();
    }

    private void textured(Move m, long t) {
        if (!skill(m.type()) || t > m.hitMs() + 650) return;
        FxArt.Look look = FxArt.of(m.fx());
        String e = look.element();
        boolean support = m.type().equals("HEAL") || m.type().equals("SHIELD");
        int me = m.actor() == 0 ? LX : RX, foe = m.actor() == 0 ? RX : LX;
        int target = support ? me : foe;
        float spin = t / 260f, p = Math.min(1, t / (float) Math.max(1, m.hitMs()));

        art(e, "circle", me, CY + 55, (int) (170 * Math.min(1, t / 250f)), spin, 0.38f);

        if (t < m.hitMs()) {
            if (support) {
                for (int i = 0; i < 6; i++) {
                    float a = spin * 2 + i * 1.047f;
                    art(e, "orb", me + (float) Math.cos(a) * 60, CY + 50 - p * 110 + (float) Math.sin(a) * 14, 26, a, 1);
                }
                if (m.type().equals("SHIELD")) art(e, "panel", me, CY, (int) (60 + p * 110), 0, 1);
                return;
            }
            float x = me + (foe - me) * p;
            switch (look.shape()) {
                case "bolt", "pillar" -> art(e, "circle", foe, CY - 110, (int) (60 + p * 80), -spin * 2, 0.38f);
                case "meteor" -> art(e, "orb", x, CY - 170 * (1 - p), (int) (40 + p * 90), spin * 3, 1);
                case "slash" -> art(e, "slash", x, CY, 90, spin * 5, 1);
                case "spikes" -> art(e, "ring", foe, CY + 55, (int) (40 + p * 120), spin, 0.38f);
                case "cage" -> art(e, "ring", foe, CY, (int) (240 - p * 120), spin, 1);
                default -> {
                    for (int i = 4; i >= 0; i--) art(e, "orb", x - (foe - me) * i * 0.05f, CY, 70 - i * 11, spin * 4, 1);
                }
            }
            return;
        }

        float k = (t - m.hitMs()) / 650f, fade = 1 - k;
        switch (look.shape()) {
            case "bolt" -> {
                for (int i = -1; i <= 1; i++) art(e, "bolt", target + i * 34, CY - 55, (int) (190 * fade), i * 0.2f, 1);
            }
            case "pillar" -> {
                for (int i = 0; i < 3; i++) art(e, "beam", target, CY - 140 + i * 80, (int) (130 * fade), 0, 1);
            }
            case "slash" -> {
                for (int i = 0; i < 3; i++) art(e, "slash", target, CY - 20 + i * 20, (int) (190 * fade), -0.9f + i * 0.9f, 1);
            }
            case "spikes" -> {
                for (int i = -2; i <= 2; i++) art(e, "spike", target + i * 26, CY + 30, (int) (120 * fade) - Math.abs(i) * 15, i * 0.25f, 1);
            }
            case "cage" -> {
                for (int i = -2; i <= 2; i++) art(e, "beam", target + i * 30, CY, (int) (140 * Math.min(1, fade * 2)), 0, 1);
            }
            case "dome" -> art(e, "panel", target, CY, (int) (150 + k * 60), 0, 1);
            default -> art(e, "orb", target, CY, (int) (170 * fade), spin * 3, 1);
        }
        art(e, "ring", target, CY + 20, (int) (40 + k * 300), 0, 0.55f);
        for (int i = 0; i < 10; i++) {
            float a = i * 0.628f + 0.3f, d = 20 + k * 150;
            art(e, "shard", target + (float) Math.cos(a) * d, CY + (float) Math.sin(a) * d * 0.7f, (int) (34 * fade), a + 1.57f, 1);
        }
        // coloured glow closing in from the screen edges
        for (int i = 0; i < 8; i++) {
            int c = alpha(look.color(), (int) (90 * fade * (1 - i / 8f))), d = i * 7;
            g.fill(d, d, 640 - d, d + 7, c);
            g.fill(d, 353 - d, 640 - d, 360 - d, c);
            g.fill(d, d + 7, d + 7, 353 - d, c);
            g.fill(633 - d, d + 7, 640 - d, 353 - d, c);
        }
    }

    // ---- HUD ----

    private void bar(int i) {
        boolean left = i == 0;
        int x = left ? 12 : 628 - 260, y = 10, col = left ? 0xFFFF4D6D : 0xFF2EC5FF;
        g.fill(x - 3, y - 3, x + 263, y + 43, 0xC0000000);
        g.fill(x - 3, y + 43, x + 263, y + 45, col);
        int faceX = left ? x : x + 220;
        image(face[i], name[i], faceX, y, 40, 40);
        int bx = left ? x + 46 : x, w = 214;
        draw(name[i], left ? bx : bx + w - font.width(name[i]) * 1.3f, y + 1, 1.3f, WHITE);
        g.fill(bx, y + 16, bx + w, y + 30, 0xFF2A2A35);
        int gw = (int) (w * Math.max(0, ghost[i]) / max[i]), sw = (int) (w * Math.max(0, shown[i]) / max[i]);
        int main = shown[i] * 4 < max[i] ? (now / 150 % 2 == 0 ? 0xFFFF2020 : 0xFFFF7040) : shown[i] * 2 < max[i] ? 0xFFFFB02E : 0xFF48E06A;
        if (left) {
            g.fill(bx + w - gw, y + 16, bx + w, y + 30, WHITE);
            g.fill(bx + w - sw, y + 16, bx + w, y + 30, main);
        } else {
            g.fill(bx, y + 16, bx + gw, y + 30, WHITE);
            g.fill(bx, y + 16, bx + sw, y + 30, main);
        }
        for (int k = 1; k < 10; k++) g.fill(bx + w * k / 10, y + 16, bx + w * k / 10 + 1, y + 30, 0x60000000);
        text(Math.max(0, Math.round(shown[i])) + " / " + max[i], bx + w / 2, y + 19, 1f, WHITE);
        draw(ability[i], left ? bx : bx + w - font.width(ability[i]), y + 32, 1f, GOLD);
    }

    /** banner jurus + gambar karakter di slot Abilities */
    private void cutIn(Move m, long t) {
        if (t > m.hitMs() + 500) return;
        boolean left = m.actor() == 0;
        float in = Math.min(1, t / 180f), out = Math.max(0, (t - m.hitMs() - 300) / 200f);
        int off = (int) ((1 - in + out) * 420) * (left ? -1 : 1);
        int c = color(m.fx());
        int x = (left ? 0 : 390) + off;
        g.fill(x, 268, x + 250, 330, 0xD0000000);
        g.fill(x, 266, x + 250, 268, c);
        g.fill(x, 330, x + 250, 332, c);
        int ax = left ? x + 8 : x + 178;
        g.fill(ax - 2, 265, ax + 66, 333, c);
        image(art[m.actor()], m.name(), ax, 267, 64, 64);
        int cx = left ? x + 162 : x + 88;
        fitted(m.name(), cx, 282, 2f, 164, WHITE);
        fitted(name[m.actor()], cx, 308, 1f, 164, c);
    }

    private void popups() {
        pops.removeIf(p -> now - p.start() > 1100);
        for (Pop p : pops) {
            long t = now - p.start();
            float size = p.size() * (t < 120 ? 1.8f - t / 150f : 1f);
            int a = t > 800 ? (int) (255 * (1100 - t) / 300f) : 255;
            text(p.text(), p.x(), (int) (p.y() - t / 25), size, alpha(p.color(), Math.max(8, a)));
        }
    }

    private void intro(long t) {
        if (t < 1500) {
            int off = (int) (Math.max(0, 1 - t / 300f) * 400);
            g.fill(-off, 80, 318 - off, 280, 0xE0901830);
            g.fill(322 + off, 80, 640 + off, 280, 0xE0105A90);
            for (int i = 0; i < 2; i++) {
                int cx = i == 0 ? 160 - off : 480 + off;
                image(face[i], name[i], cx - 44, 96, 88, 88);
                fitted(name[i], cx, 192, 2.5f, 280, WHITE);
                image(art[i], ability[i], cx - 70, 222, 44, 44);
                fitted(ability[i], cx + 35, 240, 1.3f, 150, GOLD);
            }
            text("VS", 320, 150, t < 450 ? 10f - t / 100f : 5.5f, GOLD);
        } else {
            int s = (int) Math.min(3, (t - 1500) / 700);
            long in = (t - 1500) % 700;
            String[] label = {"3", "2", "1", "FIGHT!"};
            text(label[s], 320, 130, 6f + Math.max(0, 150 - in) / 30f, s == 3 ? 0xFFFF4040 : GOLD);
        }
    }

    private void knockout(long t) {
        if (championAt > 0) return;
        g.fill(0, 130, 640, 215, 0xB0000000);
        text("K.O.!", 320, 142, t < 200 ? 12f - t / 33f : 6f, 0xFFFF3030);
        if (t > 500) text(name[1 - loser] + " menang ronde ini", 320, 198, 1.4f, WHITE);
    }

    private void winner(long t) {
        g.fill(0, 0, 640, 360, alpha(BLACK, (int) Math.min(170, t / 3)));
        Random r = new Random(7);
        for (int i = 0; i < 140; i++) {
            int x = r.nextInt(640), speed = 40 + r.nextInt(90);
            int y = (int) ((r.nextInt(400) + t * speed / 1000) % 400) - 20;
            g.fill(x, y, x + 3, y + 6, 0xFF000000 | r.nextInt(0xFFFFFF) | 0x404040);
        }
        for (int i = 0; i < 2; i++) if (champion.equals(name[i])) image(face[i], champion, 270, 100, 100, 100);
        text("JUARA BATTLE", 320, 50, 3f, GOLD);
        fitted(champion, 320, 220, 4f, 600, WHITE);
    }

    private void vignette() {
        if (move == null || !skill(move.type())) return;
        long t = now - move.start();
        int a = (int) (110 * Math.max(0, Math.min(1, Math.min(t / 200f, (move.hitMs() + 500 - t) / 300f))));
        if (a <= 0) return;
        g.fill(-20, -20, 660, 360 + 20, alpha(BLACK, a));
        int c = color(move.fx());
        for (int i = 0; i < 8; i++) {
            int s = i * 7, col = alpha(c, a * (8 - i) / 14);
            g.fill(s, s, 640 - s, s + 7, col);
            g.fill(s, 353 - s, 640 - s, 360 - s, col);
            g.fill(s, s + 7, s + 7, 353 - s, col);
            g.fill(633 - s, s + 7, 640 - s, 353 - s, col);
        }
    }

    // ---- efek tiap jurus ----

    private static int color(String fx) {
        if (!fx.equals("default")) return FxArt.of(fx).color();
        return switch (fx) {
            case "sihir_hitam_cahaya" -> 0xFFB8A0FF;
            case "petir_kuning" -> 0xFFFFE53D;
            case "petir_es", "air_es" -> 0xFF5FC8FF;
            case "sky_authority" -> 0xFFD9B8FF;
            case "henti_waktu" -> 0xFFFFD060;
            case "flameguard", "primordial" -> 0xFFFF7A1A;
            case "serap_sihir", "chaos", "sihir_hitam" -> 0xFFE0102E;
            case "cahaya_pemurni" -> 0xFFFFF6B0;
            case "sulur_gelap", "gravitasi" -> 0xFF9A3CE0;
            case "aura_master", "panggilan_kematian" -> 0xFF3CF0D8;
            default -> 0xFFFF9A3C;
        };
    }

    private void effects(Move m, long t) {
        int me = m.actor() == 0 ? LX : RX, op = m.actor() == 0 ? RX : LX;
        float p = t / (float) Math.max(1, m.hitMs());           // 0..1 sebelum kena
        float after = (t - m.hitMs()) / 450f;                   // 0..1 sesudah kena
        if (m.type().equals("HIT")) {
            if (after >= 0 && after < 0.6f) {
                for (int i = -1; i <= 1; i++) line(op - 30, CY - 30 + i * 14, op - 30 + after * 110, CY + 20 + i * 14, alpha(WHITE, (int) (255 * (1 - after))), 3);
            }
            return;
        }
        if (m.type().equals("STUNNED")) {
            for (int i = 0; i < 5; i++) {
                double a = t / 150.0 + i * 1.26;
                text("*", me + (int) (Math.cos(a) * 34), 140 + (int) (Math.sin(a) * 10), 2f, 0xFFFFE14D);
            }
            return;
        }
        if (!skill(m.type())) return;
        int c = color(m.fx());
        if (p <= 1) charge(me, p, c);
        switch (m.fx()) {
            case "sihir_hitam_cahaya" -> {
                if (p > 0.45f && p < 1.2f) {
                    float q = Math.min(1, (p - 0.45f) / 0.55f);
                    beam(me, CY - 22, me + (op - me) * q, CY, 0xFF1A0626, 14);
                    beam(me, CY + 22, me + (op - me) * q, CY, 0xFFFFF4C0, 10);
                }
            }
            case "petir_kuning", "petir_es" -> {
                if (p > 0.3f && after < 0.6f) {
                    Random r = new Random(t / 60);
                    for (int b = -1; b <= 1; b++) {
                        float x = op + b * 40, y = -10;
                        while (y < CY + 40) {
                            float nx = x + r.nextInt(41) - 20, ny = y + 28;
                            line(x, y, nx, ny, alpha(c, 130), 7);
                            line(x, y, nx, ny, WHITE, 2);
                            x = nx;
                            y = ny;
                        }
                    }
                }
            }
            case "sky_authority" -> {
                if (p > 0.4f && after < 1) {
                    int w = (int) (70 * Math.min(1, (p - 0.4f) * 2) * (1 - Math.max(0, after)));
                    g.fill(op - w, -20, op + w, CY + 60, alpha(c, 90));
                    g.fill(op - w / 2, -20, op + w / 2, CY + 60, alpha(WHITE, 160));
                    for (int i = 0; i < 4; i++) ellipse(op, (int) ((t / 3 + i * 70) % 280), w + 20, 8, c, 2);
                }
            }
            case "air_es" -> {
                if (p <= 1) {
                    for (int i = 0; i < 40; i++) {
                        float q = p * 1.4f - i * 0.01f;
                        if (q < 0 || q > 1) continue;
                        dot(me + (op - me) * q, CY + (float) Math.sin(q * 12 + i) * 22, 7, 0xC05FC8FF);
                    }
                } else if (after < 1.4f) {
                    g.fill(op - 44, CY - 60, op + 44, CY + 60, 0x706FD8FF);
                    for (int i = 0; i < 7; i++) line(op - 44 + i * 15, CY + 60, op - 34 + i * 12, CY - 80 + (i % 3) * 18, 0xE0E8FBFF, 3);
                }
            }
            case "henti_waktu" -> {
                if (after < 1) {
                    ellipse(op, CY, 75, 75, c, 4);
                    for (int i = 0; i < 12; i++) {
                        double a = i * Math.PI / 6;
                        line(op + (float) Math.cos(a) * 60, CY + (float) Math.sin(a) * 60, op + (float) Math.cos(a) * 72, CY + (float) Math.sin(a) * 72, WHITE, 3);
                    }
                    double hand = p <= 1 ? p * p * 25 : 25;   // jarum berhenti saat kena
                    line(op, CY, op + (float) Math.sin(hand) * 55, CY - (float) Math.cos(hand) * 55, WHITE, 4);
                    line(op, CY, op + (float) Math.sin(hand / 12) * 35, CY - (float) Math.cos(hand / 12) * 35, c, 5);
                    if (after > 0) g.fill(-20, -20, 660, 380, 0x40808090);
                }
            }
            case "flameguard" -> {
                for (int i = 0; i < 60; i++) {
                    float life = ((t + i * 47) % 700) / 700f;
                    double a = i * 2.4;
                    dot(me + (float) Math.cos(a) * 45 * (1 - life * 0.4f), CY + 60 - life * 130, (int) (10 * (1 - life)) + 2,
                            alpha(life < 0.35f ? 0xFFFFE060 : life < 0.65f ? 0xFFFF8A1A : 0xFFD0301A, 200));
                }
                if (after >= 0) ellipse(me, CY, 55, 75, 0xFFFFB040, 4);
            }
            case "serap_sihir" -> {
                for (int i = 0; i < 36; i++) {
                    float q = ((t + i * 31) % 600) / 600f;
                    if (after < 1) dot(op + (me - op) * q, CY + (float) Math.sin(i + q * 6) * 40 * (1 - q), 5, alpha(c, 220));
                }
                if (after >= 0 && after < 1) ellipse(me, CY, (int) (20 + after * 60), (int) (20 + after * 60), 0xFF5CFF7A, 4);
            }
            case "cahaya_pemurni" -> {
                g.fill(me - 35, -20, me + 35, CY + 60, alpha(c, 55));
                for (int i = 0; i < 24; i++) {
                    float life = ((t + i * 83) % 900) / 900f;
                    text("+", me + (int) (Math.sin(i * 1.7) * 55), (int) (CY + 60 - life * 150), 1.5f, alpha(i % 2 == 0 ? c : 0xFF7CFF8A, (int) (255 * (1 - life)) + 1));
                }
            }
            case "chaos", "sihir_hitam" -> {
                if (p > 0.3f && p <= 1) {
                    float q = (p - 0.3f) / 0.7f;
                    for (int i = 5; i >= 0; i--) dot(me + (op - me) * Math.max(0, q - i * 0.05f), CY, 34 - i * 5, alpha(c, 200 - i * 28));
                    dot(me + (op - me) * q, CY, 18, 0xFF100006);
                } else if (after >= 0 && after < 1) {
                    burst(op, CY, after, c, 22);
                }
            }
            case "primordial" -> {
                if (p > 0.25f && p <= 1) {
                    float q = (p - 0.25f) / 0.75f;
                    float sx = me + (op - me) * q, sy = -40 + (CY + 40) * q * q;
                    for (int i = 8; i >= 0; i--) dot(sx - (op - me) * i * 0.02f, sy - i * 12, 50 - i * 5, alpha(i < 3 ? 0xFFFFE060 : c, 230 - i * 22));
                } else if (after >= 0 && after < 1) {
                    burst(op, CY, after, c, 32);
                    ellipse(op, CY + 55, (int) (after * 150), (int) (after * 35), 0xFFFFC060, 6);
                }
            }
            case "sulur_gelap" -> {
                if (after < 1) {
                    float grow = Math.min(1, p);
                    for (int v = 0; v < 5; v++) {
                        float px = op - 60 + v * 30, py = CY + 75;
                        for (int i = 1; i <= 14 * grow; i++) {
                            float nx = op - 60 + v * 30 + (float) Math.sin(i * 0.6 + v + t / 180.0) * 16 + (op - (op - 60 + v * 30)) * i / 20f;
                            line(px, py, nx, py - 10, i % 2 == 0 ? 0xF02A0640 : 0xF07A22B8, 7 - i / 3);
                            px = nx;
                            py -= 10;
                        }
                    }
                }
            }
            case "gravitasi" -> {
                if (after < 0.8f) {
                    for (int i = 0; i < 6; i++) {
                        int y = 40 + (int) ((t / 2 + i * 40) % 230);
                        ellipse(op, y, 70 - i * 4, 14, alpha(c, 220), 3);
                    }
                    for (int i = -2; i <= 2; i++) line(op + i * 26, 70, op + i * 26, 110, alpha(WHITE, 150), 2);
                }
            }
            case "aura_master" -> {
                for (int i = 0; i < 3; i++) ellipse(me, CY, 38 + i * 12 + (int) (Math.sin(t / 60.0 + i) * 5), 62 + i * 12, alpha(c, 200 - i * 50), 3);
                if (after >= 0 && after < 1.2f) {
                    Random r = new Random(11);
                    for (int i = 0; i < (int) (after * 8) && i < 8; i++) {
                        int x = op + r.nextInt(80) - 40, y = CY + r.nextInt(100) - 50;
                        line(x - 30, y - 22, x + 30, y + 22, WHITE, 3);
                        line(x - 26, y - 22, x + 34, y + 22, alpha(c, 180), 3);
                    }
                }
            }
            case "panggilan_kematian" -> {
                if (p <= 1) {
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3 + t / 400.0;
                        float d = 130 * (1 - p * p);
                        float x = op + (float) Math.cos(a) * d, y = CY + (float) Math.sin(a) * d;
                        dot(x, y, 18, alpha(c, 210));
                        dot(x - 4, y - 2, 4, BLACK);
                        dot(x + 4, y - 2, 4, BLACK);
                    }
                } else if (after < 1) {
                    for (int i = 0; i < 3; i++) ellipse(op, CY, (int) (after * 120) + i * 16, (int) (after * 120) + i * 16, alpha(c, (int) (230 * (1 - after))), 5);
                }
            }
            default -> {
                if (m.type().equals("HEAL") || m.type().equals("SHIELD")) ellipse(me, CY, 55, 70, m.type().equals("HEAL") ? 0xFF5CFF7A : 0xFF6FD8FF, 4);
                else if (after >= 0 && after < 1) burst(op, CY, after, c, 20);
            }
        }
    }

    private void charge(int x, float p, int color) {
        for (int i = 0; i < 18; i++) {
            double a = i * Math.PI / 9;
            float r = 85 * (1 - ((p * 2 + i * 0.13f) % 1));
            line(x + (float) Math.cos(a) * r, CY + (float) Math.sin(a) * r, x + (float) Math.cos(a) * (r + 10), CY + (float) Math.sin(a) * (r + 10), alpha(color, 190), 2);
        }
    }

    private void burst(int x, int y, float k, int color, int rays) {
        int a = (int) (255 * (1 - k));
        for (int i = 0; i < rays; i++) {
            double an = i * Math.PI * 2 / rays;
            float r0 = 15 + k * 90, r1 = r0 + 30 * (1 - k) + (i % 3) * 8;
            line(x + (float) Math.cos(an) * r0, y + (float) Math.sin(an) * r0, x + (float) Math.cos(an) * r1, y + (float) Math.sin(an) * r1, alpha(i % 2 == 0 ? color : WHITE, a), 4);
        }
        dot(x, y, (int) (60 * (1 - k)), alpha(WHITE, a));
    }

    // ---- alat gambar ----

    private void beam(float x1, float y1, float x2, float y2, int color, int thick) {
        line(x1, y1, x2, y2, alpha(color, 110), thick * 2);
        line(x1, y1, x2, y2, color, thick);
    }

    private void line(float x1, float y1, float x2, float y2, int color, int thick) {
        int size = Math.max(1, thick);
        int steps = (int) (Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)) / Math.max(1, size / 2)) + 1;
        for (int i = 0; i <= steps; i++) {
            int x = Math.round(x1 + (x2 - x1) * i / steps) - size / 2, y = Math.round(y1 + (y2 - y1) * i / steps) - size / 2;
            g.fill(x, y, x + size, y + size, color);
        }
    }

    private void ellipse(int cx, int cy, int rx, int ry, int color, int thick) {
        for (int i = 0; i < 72; i++) {
            double a = i * Math.PI / 36;
            int x = cx + (int) (Math.cos(a) * rx), y = cy + (int) (Math.sin(a) * ry);
            g.fill(x, y, x + thick, y + thick, color);
        }
    }

    /** titik bulat */
    private void dot(float cx, float cy, int size, int color) {
        int r = size / 2;
        for (int y = -r; y <= r; y++) {
            int w = (int) Math.sqrt(r * r - y * y);
            g.fill((int) cx - w, (int) cy + y, (int) cx + w + 1, (int) cy + y + 1, color);
        }
    }

    private void image(String key, String fallback, int x, int y, int w, int h) {
        Identifier id = DraftClient.IMAGES.get(key);
        if (id != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, w, h, w, h);
            return;
        }
        g.fill(x, y, x + w, y + h, 0xFF555566);
        text(fallback.isEmpty() ? "?" : fallback.substring(0, 1), x + w / 2, y + h / 4, Math.max(1, h / 18f), WHITE);
    }

    private void draw(String value, float x, int y, float size, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size, size);
        g.text(font, value, 0, 0, color, true);
        g.pose().popMatrix();
    }

    private void text(String value, int cx, int y, float size, int color) {
        draw(value, cx - font.width(value) * size / 2, y, size, color);
    }

    private void fitted(String value, int cx, int y, float size, int max, int color) {
        text(value, cx, y, Math.min(size, max / (float) Math.max(1, font.width(value))), color);
    }

    private static int alpha(int color, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (color & 0xFFFFFF);
    }

    private void shake(float power, int ms) {
        shake = power;
        shakeUntil = System.currentTimeMillis() + ms;
    }

    private void flash(int color) {
        flashColor = color;
        flashAt = System.currentTimeMillis();
    }

    private void sound(String id, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("animedraft", id)), pitch, 1f));
    }
}
