package animedraft;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Everything is drawn on a 640x360 canvas that is scaled to fit the window. */
class DraftScreen extends Screen {
    private static final String[] STATS = {"Strength", "Speed", "Abilities", "IQ", "Durability"};
    private static final String[] CODES = {"STR", "SPD", "ABL", "IQ", "DUR"};
    private static final String[] MODES = {"NORMAL", "SKILL TEST", "ZONK", "BLIND"};
    private static final int WHITE = 0xFFFFFFFF, GOLD = 0xFFFFCD28, GRAY = 0xFF777777, DARK = 0xC0102236;

    private static final int[] PLAYER = {0xFFFF4D6D, 0xFF2EC5FF, 0xFF7CFF6B, 0xFFFFB02E,
            0xFFC56BFF, 0xFF2EF2D0, 0xFFFF7AE0, 0xFFD9F24A};
    // same order as STATS: strength, speed, abilities, IQ, durability
    private static final int[] STAT = {0xFFFF5C5C, 0xFF3FD8FF, 0xFFC77DFF, 0xFFFFD23F, 0xFF5CE08A};

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();
    private GuiGraphicsExtractor g;
    private float scale = 1, offsetX, offsetY;
    private int mouseX, mouseY;
    private long now;
    private int detail = -1;       // seat index shown on the winner page
    private long detailStart;
    private boolean autoDetailDone;
    private int game = -1;
    private boolean showRarity = true;   // set by the server
    private boolean devOpen;
    private int swap = -1;         // bench preview: chosen stat, nothing is sent before READY
    private long benchStart, clickAt;
    private int clickX, clickY;
    private long lastNow;          // previous frame, so a timed sound plays exactly once
    private int lastFrame = -1, lastTime = -1;
    private boolean swapSounded;

    DraftScreen() {
        super(Component.literal("Draft Char"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int x, int y, float delta) {
        for (int row = 0; row < height; row += 3) {
            graphics.fill(0, row, width, row + 3, mix(0xF01B0B45, 0xF0062C4F, row / (float) height));
        }
        long time = System.currentTimeMillis();
        for (int i = 0; i < 70; i++) {
            int px = Math.floorMod(i * 137 + (int) (time / (60 + i % 5 * 20)), Math.max(1, width));
            int py = height - Math.floorMod(i * 89 + (int) (time / (25 + i % 7 * 6)), Math.max(1, height));
            int size = 1 + i % 3 / 2;
            graphics.fill(px, py, px + size, py + size, alpha(PLAYER[i % PLAYER.length], 120));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float delta) {
        State s = DraftClient.state;
        if (s == null) return;
        g = graphics;
        now = System.currentTimeMillis();
        scale = Math.min(width / 640f, height / 360f);
        offsetX = (width - 640 * scale) / 2;
        offsetY = (height - 360 * scale) / 2;
        mouseX = (int) ((x - offsetX) / scale);
        mouseY = (int) ((y - offsetY) / scale);
        if (game != s.game()) {
            game = s.game();
            detail = -1;
            autoDetailDone = false;
        }
        if (s.phase() != State.DRAFT || s.round() != 7) {
            swap = -1;
            benchStart = 0;
        } else if (benchStart == 0) {
            benchStart = now;
        }
        showRarity = s.dev().rarity();
        hits.clear();
        if (lastNow == 0) lastNow = now;
        sounds(s);
        lastNow = now;

        g.pose().pushMatrix();
        g.pose().translate(offsetX, offsetY);
        g.pose().scale(scale, scale);
        if (s.phase() == State.SHOWDOWN && now >= DraftClient.ANIM.showdownStart) {
            if (!autoDetailDone && now - DraftClient.ANIM.showdownStart > 6000) {
                autoDetailDone = true;
                for (int i = 0; i < s.seats().length; i++) {
                    if (s.seats()[i].place() == 1) showDetail(i);
                }
            }
            if (detail >= 0 && detail < s.seats().length) winner(s.seats()[detail]);
            else showdown(s);
        } else {
            table(s);
        }
        if (s.dev().admin()) button("DEV", 8, 26, 40, 14, 0xFF7A3FB0, () -> devOpen = !devOpen);
        if (benchStart > 0 && now - benchStart < 1400) {
            float in = Math.min(1, (now - benchStart) / 250f);
            int w = (int) (640 * in);
            gradient(320 - w / 2, 140, w, 60, 0xF0FF3D81, 0xF07A2BFF);
            text("SWAP TIME!", 320, 154, 4f * in, GOLD);
        }
        if (devOpen && s.dev().admin()) devPanel(s);
        long ripple = now - clickAt;
        if (ripple < 300) {
            int r = (int) (ripple / 10) + 2;
            outline(clickX - r, clickY - r, r * 2, r * 2, alpha(GOLD, (int) (255 - ripple * 0.8)), 2);
        }
        g.pose().popMatrix();
    }

    // ---- draft table ----

    private void table(State s) {
        String title = s.phase() == State.LOBBY ? "DRAFT CHAR" : s.round() == 7 ? "BENCH SWAP" : "RONDE " + Math.max(1, s.round()) + "/6";
        gradient(218, 3, 204, 24, 0xFFFF3D81, 0xFF7A2BFF);
        g.fill(218, 27, 422, 29, GOLD);
        text(title, 320, 8, 2f, WHITE);
        if (s.mode() > 0) text(MODES[s.mode()], 60, 10, 1f, GOLD);
        if (s.phase() == State.DRAFT) text(String.valueOf(s.time()), 320, 32, 2.3f, s.time() <= 5 ? 0xFFFF5555 : s.time() <= 10 ? GOLD : 0xFF7CFF6B);

        int count = Math.max(1, s.seats().length);
        for (int i = 0; i < s.seats().length; i++) column(s, i, columnX(i, count));
        for (int i = 1; i < count && count <= 4; i++) {
            float beat = 3f + (float) Math.sin(now / 180.0) * 0.25f;
            text("VS", 640 * i / count + 2, 114, beat, 0xFFFF3D81);
            text("VS", 640 * i / count, 112, beat, GOLD);
        }
        flies(s, count);

        State.Seat me = s.you() >= 0 && s.you() < s.seats().length ? s.seats()[s.you()] : null;
        if (s.phase() == State.LOBBY) {
            if (s.dev().admin()) {
                button("MULAI", 250, 318, 140, 26, 0xFF0A8A0A, () -> DraftClient.send(3));
                modeButton(s, 250, 290, 140, 22);
            } else {
                text("Nunggu admin mulai game...", 320, 322, 1.5f, GOLD);
            }
        } else if (s.phase() == State.DRAFT && me != null && s.round() == 7) {
            bench(s, me);
        } else if (s.phase() == State.DRAFT && me != null) {
            boolean rolling = DraftClient.ANIM.rolling(me.name());
            String line = rolling ? "ROLLING..." : me.picked() ? "Nunggu pemain lain..." : "KAMU DAPET " + me.rolledName().toUpperCase(Locale.ROOT);
            text(line, 320, 298, 1.5f, WHITE);
            boolean can = !rolling && !me.picked() && s.rerolls() > 0;
            button("REROLL (" + s.rerolls() + ")", 260, 320, 120, 26, can ? 0xFF0A8A0A : 0xFF555555,
                    can ? () -> DraftClient.send(2) : null);
        }
        button("LEAVE", 582, 8, 50, 16, 0xFFB01505, () -> {
            DraftClient.send(4);
            onClose();
        });
    }

    private void bench(State s, State.Seat me) {
        boolean rolling = DraftClient.ANIM.rolling(me.name());
        State.Extra mine = s.extra()[s.you()];
        String line = me.picked() ? "SIAP! Nunggu pemain lain..." : rolling ? "ROLLING..."
                : swap < 0 ? "BENCH: " + mine.benchName() + "  -  klik stat buat tukar"
                : mine.benchName() + " masuk " + STATS[swap] + ", " + me.picks()[swap].name() + " ke bench";
        fitted(line, 320, 300, 600, swap < 0 ? WHITE : GOLD);
        if (me.picked() || rolling) return;
        int glow = (int) (pulse() * 4);
        g.fill(330 - glow, 320 - glow, 450 + glow, 346 + glow, alpha(0xFF7CFF6B, 90));
        button(swap < 0 ? "READY (ga tukar)" : "READY (tukar)", 330, 320, 120, 26, 0xFF0A8A0A,
                () -> DraftClient.send(6, swap < 0 ? 5 : swap));
    }

    private static int columnX(int index, int count) {
        return 640 * (index * 2 + 1) / (count * 2);
    }

    private void column(State s, int index, int cx) {
        State.Seat seat = s.seats()[index];
        boolean mine = index == s.you();
        int accent = PLAYER[index % PLAYER.length];
        int half = Math.min(62, 320 / Math.max(1, s.seats().length) - 2);
        panel(cx - half, 46, half * 2, 242, accent);
        g.fill(cx - 12, 48, cx + 12, 72, accent);
        image(seat.face(), seat.name(), cx - 10, 50, 20, 20);
        fitted(seat.name(), cx, 74, 640 / Math.max(1, s.seats().length) - 4, mine ? GOLD : WHITE);

        card(s, seat, cx);
        for (int j = 0; j < 5; j++) {
            int y = 170 + j * 19;
            int x = cx + 16;
            textRight(STATS[j], x - 5, y + 5, STAT[j]);
            State.Pick pick = seat.picks()[j];
            boolean open = mine && s.phase() == State.DRAFT && pick == null && !seat.picked()
                    && !DraftClient.ANIM.rolling(seat.name());
            boolean swappable = mine && s.phase() == State.DRAFT && s.round() == 7 && !seat.picked()
                    && !DraftClient.ANIM.rolling(seat.name());
            int border = (open || swappable) && over(x, y, 18, 18) ? WHITE : STAT[j];
            g.fill(x - 1, y - 1, x + 19, y + 19, border);
            gradient(x, y, 18, 18, mix(STAT[j], 0xFF000000, open ? 0.3f : 0.7f), 0xFF14142E);
            if (pick != null && !DraftClient.ANIM.flying(seat.name(), j)) {
                boolean preview = swappable && swap == j;
                State.Extra extra = s.extra()[index];
                if (preview) image(extra.benchId(), extra.benchName(), x, y, 18, 18);
                else image(pick.id(), pick.name(), x, y, 18, 18);
                rarity(preview ? extra.benchRarity() : extra.picks()[j], x, y, 18, 18);
                if (preview) {
                    outline(x - 3, y - 3, 24, 24, mix(GOLD, WHITE, pulse()), 2);
                    text("<>", x + 30 + (int) (pulse() * 3), y + 5, 1f, GOLD);
                }
                if (swappable) {
                    int stat = j;
                    hits.add(new Hit(cx - 50, y, 85, 18, () -> swap = swap == stat ? -1 : stat));
                }
            } else if (open) {
                text("+", x + 9, y + 1, 2f, WHITE);
                int stat = j;
                // the label is clickable too
                hits.add(new Hit(cx - 50, y, 85, 18, () -> DraftClient.send(1, stat)));
            }
        }
        benchSlot(s, seat, index, cx, mine);
    }

    private void benchSlot(State s, State.Seat seat, int index, int cx, boolean mine) {
        int x = cx + 16, y = 170 + 5 * 19;
        State.Extra extra = s.extra()[index];
        boolean filled = !extra.benchId().isEmpty();
        boolean open = mine && !filled && s.phase() == State.DRAFT && s.round() < 7 && !seat.picked()
                && !DraftClient.ANIM.rolling(seat.name());
        textRight("Bench", x - 5, y + 5, GOLD);
        g.fill(x - 1, y - 1, x + 19, y + 19, open && over(x, y, 18, 18) ? WHITE : GOLD);
        gradient(x, y, 18, 18, open ? 0xFF6A5210 : 0xFF2A2410, 0xFF14142E);
        if (filled && !DraftClient.ANIM.flying(seat.name(), 5)) {
            boolean preview = mine && s.round() == 7 && swap >= 0 && !seat.picked() && seat.picks()[swap] != null;
            if (preview) image(seat.picks()[swap].id(), seat.picks()[swap].name(), x, y, 18, 18);
            else image(extra.benchId(), extra.benchName(), x, y, 18, 18);
            rarity(preview ? extra.picks()[swap] : extra.benchRarity(), x, y, 18, 18);
        } else if (open) {
            text("+", x + 9, y + 1, 2f, GOLD);
            hits.add(new Hit(cx - 50, y, 85, 18, () -> DraftClient.send(1, 5)));
        }
    }

    private void card(State s, State.Seat seat, int cx) {
        int x = cx - 38, y = 86, size = 76;
        g.fill(x - 2, y - 2, x + size + 2, y + size + 2, mix(PLAYER[Math.max(0, java.util.Arrays.asList(s.seats()).indexOf(seat)) % PLAYER.length], WHITE, pulse()));
        gradient(x, y, size, size, 0xFF3A2470, 0xFF10203F);
        if (s.phase() != State.DRAFT || seat.rolledId().isEmpty()) {
            text("?", cx, y + 22, 4f, GRAY);
            return;
        }
        long elapsed = now - DraftClient.ANIM.rollStart.getOrDefault(seat.name(), 0L);
        if (elapsed < 0) return;
        if (elapsed < Anim.ROLL && !DraftClient.CHARACTERS.isEmpty()) {
            double t = elapsed / (double) Anim.ROLL;
            double progress = (1 - Math.pow(1 - t, 3)) * 20;   // fast, then slows down
            int frame = (int) progress;
            int slide = (int) ((progress - frame) * size);
            int n = DraftClient.CHARACTERS.size();
            int seed = Math.floorMod(seat.name().hashCode(), n);
            g.enableScissor(x, y, x + size, y + size);
            blit(DraftClient.CHARACTERS.get((seed + frame) % n), x, y + slide, size, size);
            blit(DraftClient.CHARACTERS.get((seed + frame + 1) % n), x, y + slide - size, size, size);
            g.disableScissor();
            return;
        }
        float pop = Math.max(0, 1 - (elapsed - Anim.ROLL) / 250f);
        int grow = (int) (pop * 5);
        image(seat.rolledId(), seat.rolledName(), x - grow, y - grow, size + grow * 2, size + grow * 2);
        if (pop > 0) g.fill(x - grow, y - grow, x + size + grow, y + size + grow, (int) (pop * 160) << 24 | 0xFFFFFF);
        g.fill(x, y + size - 14, x + size, y + size, 0xB0000000);
        fitted(seat.rolledName(), cx, y + size - 11, size - 4, WHITE);
        String rare = s.extra()[java.util.Arrays.asList(s.seats()).indexOf(seat)].rolled();
        rarity(rare, x, y, size, size);
        if (showRarity && !rare.isEmpty()) {
            g.fill(x, y, x + size, y + 10, alpha(rarityColor(rare), 210));
            fitted(rare.toUpperCase(Locale.ROOT), cx, y + 1, size - 4, WHITE);
        }
        if (s.round() == 7) text("BENCH", cx, y + 12, 1f, mix(GOLD, WHITE, pulse()));
    }

    private void flies(State s, int count) {
        for (Anim.Fly fly : DraftClient.ANIM.flies) {
            float t = (now - fly.start()) / (float) Anim.FLY;
            if (t < 0 || t >= 1) continue;
            for (int i = 0; i < s.seats().length; i++) {
                if (!s.seats()[i].name().equals(fly.seat())) continue;
                int cx = columnX(i, count);
                float e = t * t * (3 - 2 * t);
                int size = (int) (76 + (18 - 76) * e);
                int x = (int) (cx - 38 + (cx + 16 - (cx - 38)) * e);
                int y = (int) (86 + (170 + fly.stat() * 19 - 86) * e - Math.sin(t * Math.PI) * 24);
                g.fill(x - 2, y - 2, x + size + 2, y + size + 2, GOLD);
                image(fly.image(), "?", x, y, size, size);
            }
        }
    }

    // ---- showdown ----

    private void showdown(State s) {
        long t = now - DraftClient.ANIM.showdownStart;
        confetti(t);
        text("SHOWDOWN!", 322, 12, 3f, 0xFFFF3D81);
        text("SHOWDOWN!", 320, 10, 3f, GOLD);
        int count = Math.max(1, s.seats().length);
        for (int i = 0; i < s.seats().length; i++) {
            State.Seat seat = s.seats()[i];
            int cx = columnX(i, count);
            int accent = seat.place() == 1 && t > 2900 + (count - 1) * 500L ? mix(GOLD, WHITE, pulse()) : PLAYER[i % PLAYER.length];
            int half = Math.min(70, 320 / count - 2);
            panel(cx - half, 45, half * 2, 258, accent);
            g.fill(cx - 16, 48, cx + 16, 80, accent);
            image(seat.face(), seat.name(), cx - 14, 50, 28, 28);
            fitted(seat.name(), cx, 82, 640 / count - 4, i == s.you() ? GOLD : WHITE);
            int shown = 0;
            for (int j = 0; j < 5; j++) {
                State.Pick pick = seat.picks()[j];
                if (pick == null || t < j * 450L) continue;
                int y = 140 + j * 27, x = cx + 16;
                g.fill(x - 1, y - 1, x + 25, y + 25, STAT[j]);
                image(pick.id(), pick.name(), x, y, 24, 24);
                if (count <= 4) {
                    textRight(STATS[j], x - 5, y + 3, STAT[j]);
                    smallRight(pick.name(), x - 5, y + 15, 0xFFBBBBBB);
                } else {
                    textRight(CODES[j], x - 5, y + 8, STAT[j]);
                }
                rarity(s.extra()[i].picks()[j], x, y, 24, 24);
                text(String.valueOf(pick.value()), x + 20, y + 16, 1f, pick.value() >= 85 ? GOLD : WHITE);
                shown += pick.value();
            }
            text("TOTAL: " + (t > 2600 ? seat.total() : shown), cx, 288, count <= 4 ? 1.5f : 1f, GOLD);
            // 4th place appears first, the winner last
            long appear = 2900 + (count - seat.place()) * 500L;
            if (t >= appear) {
                float bounce = 2.6f + Math.max(0, 1 - (t - appear) / 200f) * 2;
                String[] places = {"1ST", "2ND", "3RD", "4TH", "5TH", "6TH", "7TH", "8TH"};
                int[] colors = {GOLD, 0xFFD6E0EA, 0xFFD08A45, 0xFFA8A8B4, 0xFFA8A8B4, 0xFFA8A8B4, 0xFFA8A8B4, 0xFFA8A8B4};
                int p = Math.clamp(seat.place() - 1, 0, 7);
                text(places[p], cx, 102, bounce, colors[p]);
            }
            int index = i;
            int hitWidth = Math.min(140, 640 / count);
            hits.add(new Hit(cx - hitWidth / 2, 45, hitWidth, 260, () -> showDetail(index)));
        }
        text("Klik pemain buat lihat detail", 320, 305, 1f, 0xFFCCCCCC);
        bottomButtons();
    }

    private void showDetail(int index) {
        sound("detail", 1f, 0.6f);
        detail = index;
        detailStart = now;
        autoDetailDone = true;
    }

    private void winner(State.Seat seat) {
        long t = now - detailStart;
        if (seat.place() == 1) confetti(t);
        gradient(150, 18, 340, 66, 0xC0FF3D81, 0x807A2BFF);
        g.fill(150, 84, 490, 86, GOLD);
        panel(60, 102, 180, 190, 0xFF2EC5FF);
        text(seat.place() == 1 ? "WINNER" : "PERINGKAT " + seat.place(), 320, 24, 2.5f, GOLD);
        text(seat.name(), 320, 48, 4f, WHITE);

        for (int j = 0; j < 5; j++) {
            State.Pick pick = seat.picks()[j];
            if (pick == null) continue;
            int slide = (int) (Math.max(0, 1 - (t - j * 120L) / 300f) * -220);
            int y = 110 + j * 36, x = 170 + slide;
            textRight(STATS[j], x - 6, y + 6, STAT[j]);
            g.fill(x - 2, y - 2, x + 36, y + 36, STAT[j]);
            g.fill(x + 40, y + 12, x + 68, y + 18, 0xFF202040);
            g.fill(x + 40, y + 12, x + 40 + Math.clamp(pick.value(), 0, 100) * 28 / 100, y + 18, STAT[j]);
            smallRight(pick.name(), x - 6, y + 20, 0xFFBBBBBB);
            image(pick.id(), pick.name(), x, y, 34, 34);
            rarity(DraftClient.state.extra()[detail].picks()[j], x, y, 34, 34);
            text(String.valueOf(pick.value()), x + 30, y + 22, 1.5f, WHITE);
        }

        g.fill(254, 114, 386, 246, alpha(GOLD, 60 + (int) (pulse() * 120)));
        g.fill(258, 118, 382, 242, mix(0xFF2EC5FF, 0xFFFF3D81, pulse()));
        gradient(260, 120, 120, 120, 0xFF3A2470, 0xFF073A66);
        image(seat.face(), seat.name(), 270, 130, 100, 100);
        if (t > 900) text(seat.grade(), 374, 208, 6f - Math.max(0, 1 - (t - 900) / 200f) * -4, 0xFF5ADCFF);
        panel(260, 248, 120, 40, GOLD);
        text("AVG SCORE", 320, 253, 1f, WHITE);
        text(String.format(Locale.US, "%.1f", seat.total() / 5.0), 320, 267, 2f, WHITE);

        State.Extra extra = DraftClient.state.extra()[detail];
        if (!extra.benchId().isEmpty()) {
            int bob = (int) (pulse() * 2);
            image(extra.benchId(), extra.benchName(), 262, 291 - bob, 22, 22);
            rarity(extra.benchRarity(), 262, 291 - bob, 22, 22);
            fitted("BENCH: " + extra.benchName(), 340, 298, 100, GOLD);
        }

        radar(seat, 510, 198, 72, Math.min(1, t / 800f));
        button("KEMBALI", 400, 318, 90, 24, 0xFF3060A0, () -> detail = -1);
        flipButton(DraftClient.state);
        bottomButtons();
    }

    // the winner flips through the enemies, everyone else flips between the winner and themselves.
    // On the result page the seats are sorted by rank, so index 0 is the winner.
    private void flipButton(State s) {
        int me = s.you(), count = s.seats().length;
        if (me < 0 || me >= count || count < 2) return;
        button("FLIP", 500, 318, 80, 24, 0xFF7A3FB0,
                () -> showDetail(me == 0 ? (detail + 1) % count : detail == me ? 0 : me));
    }

    private void radar(State.Seat seat, int cx, int cy, int radius, float grow) {
        int[] order = {2, 3, 4, 0, 1};   // ABL at the top, then clockwise IQ, DUR, STR, SPD
        g.fill(cx - radius - 30, cy - radius - 24, cx + radius + 30, cy + radius + 12, 0x80000000);
        float[] ox = new float[5], oy = new float[5], vx = new float[5], vy = new float[5];
        for (int i = 0; i < 5; i++) {
            double angle = Math.toRadians(-90 + i * 72);
            State.Pick pick = seat.picks()[order[i]];
            float value = pick == null ? 0 : Math.clamp(pick.value() / 100f, 0f, 1f) * grow;
            ox[i] = cx + (float) Math.cos(angle) * radius;
            oy[i] = cy + (float) Math.sin(angle) * radius;
            vx[i] = cx + (float) Math.cos(angle) * radius * value;
            vy[i] = cy + (float) Math.sin(angle) * radius * value;
            text(CODES[order[i]], (int) (cx + Math.cos(angle) * (radius + 14)), (int) (cy + Math.sin(angle) * (radius + 12)) - 4, 1f, STAT[order[i]]);
        }
        polygon(vx, vy, 0xA0FF3D81);
        for (int i = 0; i < 5; i++) {
            line(cx, cy, ox[i], oy[i], 0x60FFFFFF);
            line(ox[i], oy[i], ox[(i + 1) % 5], oy[(i + 1) % 5], 0x60FFFFFF);
            line(vx[i], vy[i], vx[(i + 1) % 5], vy[(i + 1) % 5], GOLD);
        }
    }

    // drawn over everything; clearing the hits keeps the screen underneath from being clicked
    private void devPanel(State s) {
        hits.clear();
        g.fill(0, 0, 640, 360, 0xB0000000);
        panel(180, 40, 280, 282, 0xFFC56BFF);
        text("DEVELOPER", 320, 48, 2f, GOLD);
        State.Dev dev = s.dev();
        boolean lobby = s.phase() != State.DRAFT;
        stepper("Reroll", String.valueOf(dev.rerolls()), 76, 0, 1);
        stepper("Timer spin", dev.timer() + " dtk", 102, 3, 4);
        stepper("Timer swap", dev.benchTimer() + " dtk", 128, 5, 6);
        button("RARITY: " + (dev.rarity() ? "ON" : "OFF"), 200, 156, 240, 20,
                dev.rarity() ? 0xFF7A3FB0 : 0xFF555555, () -> DraftClient.send(8, 2));
        button("MODE: " + MODES[s.mode()], 200, 182, 240, 20, lobby ? 0xFF3060A0 : 0xFF555555,
                lobby ? () -> DraftClient.send(8, 11) : null);
        button("TAMBAH BOT", 200, 208, 116, 20, lobby ? 0xFF3060A0 : 0xFF555555, lobby ? () -> DraftClient.send(8, 7) : null);
        button("HAPUS BOT", 324, 208, 116, 20, lobby ? 0xFF3060A0 : 0xFF555555, lobby ? () -> DraftClient.send(8, 9) : null);
        if (lobby) button("START GAME", 200, 240, 240, 26, 0xFF0A8A0A, () -> {
            devOpen = false;
            DraftClient.send(8, 10);
        });
        else button("STOP GAME", 200, 240, 240, 26, 0xFFB01505, () -> DraftClient.send(8, 8));
        text("Reroll berlaku di game berikutnya", 320, 274, 1f, 0xFFCCCCCC);
        button("TUTUP", 270, 292, 100, 20, 0xFF555555, () -> devOpen = false);
    }

    private void stepper(String label, String value, int y, int minus, int plus) {
        textRight(label, 290, y + 6, WHITE);
        button("-", 302, y, 24, 20, 0xFFB01505, () -> DraftClient.send(8, minus));
        text(value, 366, y + 6, 1f, GOLD);
        button("+", 406, y, 24, 20, 0xFF0A8A0A, () -> DraftClient.send(8, plus));
    }

    private void modeButton(State s, int x, int y, int w, int h) {
        button("MODE: " + MODES[s.mode()], x, y, w, h, 0xFF3060A0, () -> DraftClient.send(5));
    }

    private void bottomButtons() {
        if (DraftClient.state.dev().admin()) {
            modeButton(DraftClient.state, 60, 318, 120, 24);
            button("REMATCH", 190, 318, 110, 24, 0xFFE08A10, () -> DraftClient.send(3));
        }
        button("LEAVE", 310, 318, 80, 24, 0xFFB01505, () -> {
            DraftClient.send(4);
            onClose();
        });
    }

    // ---- drawing helpers ----

    private static int mix(int a, int b, float t) {
        t = Math.clamp(t, 0f, 1f);
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = a >>> shift & 255, to = b >>> shift & 255;
            out |= (int) (from + (to - from) * t) << shift;
        }
        return out;
    }

    private static int alpha(int color, int a) {
        return color & 0x00FFFFFF | a << 24;
    }

    private float pulse() {
        return (float) (Math.sin(now / 250.0) + 1) / 2;
    }

    private void gradient(int x, int y, int w, int h, int top, int bottom) {
        for (int row = 0; row < h; row += 2) {
            g.fill(x, y + row, x + w, y + Math.min(h, row + 2), mix(top, bottom, row / (float) h));
        }
    }

    private void panel(int x, int y, int w, int h, int accent) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, alpha(accent, 170));
        gradient(x, y, w, h, mix(accent, 0xFF12122C, 0.65f), 0xE60B0B1E);
        g.fill(x, y, x + w, y + 2, accent);
    }

    private void confetti(long t) {
        for (int i = 0; i < 90; i++) {
            int x = Math.floorMod(i * 71 + (int) (Math.sin(t / 400.0 + i) * 12), 640);
            int y = Math.floorMod(i * 53 + (int) (t / (8 + i % 6 * 2)), 360);
            g.fill(x, y, x + 2 + i % 2, y + 4, alpha(PLAYER[i % PLAYER.length], 200));
        }
    }

    private void outline(int x, int y, int w, int h, int color, int t) {
        g.fill(x, y, x + w, y + t, color);
        g.fill(x, y + h - t, x + w, y + h, color);
        g.fill(x, y + t, x + t, y + h - t, color);
        g.fill(x + w - t, y + t, x + w, y + h - t, color);
    }

    private int rarityColor(String rare) {
        return switch (rare.toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> 0xFF4CD964;
            case "RARE" -> 0xFF2E8BFF;
            case "EPIC" -> 0xFFB04CFF;
            case "LEGENDARY", "MYTHIC" -> 0xFFFFB800;
            case "SECRET" -> PLAYER[(int) (now / 120 % PLAYER.length)];
            default -> 0xFFB8C0CC;
        };
    }

    /** Animated frame per rarity: the higher the tier, the more moving parts. */
    private void rarity(String rare, int x, int y, int w, int h) {
        if (!showRarity || rare.isEmpty()) return;
        String tier = rare.toUpperCase(Locale.ROOT);
        int color = rarityColor(tier), thick = w > 40 ? 3 : 1;
        outline(x - thick, y - thick, w + thick * 2, h + thick * 2, color, thick);
        int sparks = switch (tier) {
            case "RARE" -> 1;
            case "EPIC" -> 3;
            case "LEGENDARY", "MYTHIC" -> 6;
            case "SECRET" -> 10;
            default -> 0;
        };
        for (int i = 0; i < sparks; i++) {
            int around = 2 * (w + h);
            int at = (int) ((now / 12 + (long) i * around / sparks) % around);
            int px = at < w ? x + at : at < w + h ? x + w : at < 2 * w + h ? x + 2 * w + h - at : x;
            int py = at < w ? y : at < w + h ? y + at - w : at < 2 * w + h ? y + h : y + around - at;
            int size = thick + (int) (pulse() * 2);
            g.fill(px - size / 2, py - size / 2, px + size / 2 + 1, py + size / 2 + 1,
                    tier.equals("SECRET") ? PLAYER[i % PLAYER.length] : WHITE);
        }
        if (sparks >= 6) outline(x - thick - 3, y - thick - 3, w + thick * 2 + 6, h + thick * 2 + 6, alpha(color, 60 + (int) (pulse() * 120)), 2);
    }

    // ---- sound (names from sounds.json, written by port.py) ----

    private void sound(String id, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("animedraft", id)), pitch, 1f));   // always full volume
    }

    private boolean crossed(long moment) {
        return lastNow < moment && moment <= now;
    }

    private void sounds(State s) {
        if (benchStart == 0) swapSounded = false;
        else if (!swapSounded) {
            swapSounded = true;
            sound("swap", 1f, 1f);
        }
        if (s.phase() == State.DRAFT && s.you() >= 0 && s.you() < s.seats().length) {
            String me = s.seats()[s.you()].name();
            long start = DraftClient.ANIM.rollStart.getOrDefault(me, 0L);
            long elapsed = now - start;
            if (start > 0 && s.round() < 7) {
                if (elapsed >= 0 && elapsed < Anim.ROLL) {
                    // same curve as the slot animation, so every new picture ticks
                    int frame = (int) ((1 - Math.pow(1 - elapsed / (double) Anim.ROLL, 3)) * 20);
                    if (frame != lastFrame) sound("spin", 0.8f + frame * 0.05f, 0.7f);
                    lastFrame = frame;
                }
                if (crossed(start + Anim.ROLL)) reveal(s.extra()[s.you()].rolled());
            }
            if (s.time() != lastTime && s.time() <= 5 && s.time() > 0 && !s.seats()[s.you()].picked()) {
                sound("timer", s.time() == 1 ? 1.6f : 1f, 0.8f);
            }
            lastTime = s.time();
        }
        for (Anim.Fly fly : DraftClient.ANIM.flies) {
            if (crossed(fly.start())) sound("throw", 1f, 0.5f);
            if (crossed(fly.start() + Anim.FLY)) sound("place", 1f, 1f);
        }
        if (s.phase() == State.SHOWDOWN) {
            long begin = DraftClient.ANIM.showdownStart;
            for (int i = 0; i < 5; i++) {
                if (crossed(begin + i * 450L)) sound("drum", 0.8f + i * 0.1f, 1f);
            }
            for (State.Seat seat : s.seats()) {
                if (!crossed(begin + 2900 + (s.seats().length - seat.place()) * 500L)) continue;
                if (seat.place() == 1) sound("winner", 1f, 1f);
                else sound("rank", 1.6f - seat.place() * 0.1f, 1f);
            }
        }
    }

    /** The rarer the character, the bigger the sound. With rarity hidden everything sounds the same. */
    private void reveal(String rare) {
        switch (showRarity ? rare.toUpperCase(Locale.ROOT) : "") {
            case "RARE" -> sound("rare", 1f, 1f);
            case "EPIC" -> sound("epic", 1f, 1f);
            case "LEGENDARY", "MYTHIC" -> sound("legendary", 1f, 0.6f);
            case "SECRET" -> {
                sound("secret", 1f, 0.6f);
                
            }
            default -> sound("common", 1f, 0.8f);
        }
    }

    private void polygon(float[] x, float[] y, int color) {
        float top = y[0], bottom = y[0];
        for (float v : y) {
            top = Math.min(top, v);
            bottom = Math.max(bottom, v);
        }
        for (int row = (int) top; row < bottom; row++) {
            float left = Float.MAX_VALUE, right = -Float.MAX_VALUE, mid = row + 0.5f;
            for (int i = 0; i < x.length; i++) {
                int k = (i + 1) % x.length;
                if ((y[i] <= mid) == (y[k] <= mid)) continue;
                float at = x[i] + (mid - y[i]) / (y[k] - y[i]) * (x[k] - x[i]);
                left = Math.min(left, at);
                right = Math.max(right, at);
            }
            if (right > left) g.fill((int) left, row, (int) right, row + 1, color);
        }
    }

    private void line(float x1, float y1, float x2, float y2, int color) {
        int steps = (int) Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)) + 1;
        for (int i = 0; i <= steps; i++) {
            int x = Math.round(x1 + (x2 - x1) * i / steps), y = Math.round(y1 + (y2 - y1) * i / steps);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private void blit(Identifier id, int x, int y, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, w, h, w, h);
    }

    private void image(String key, String fallback, int x, int y, int w, int h) {
        Identifier id = DraftClient.IMAGES.get(key);
        if (id != null) {
            blit(id, x, y, w, h);
            return;
        }
        g.fill(x, y, x + w, y + h, GRAY);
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

    private void textRight(String value, int right, int y, int color) {
        draw(value, right - font.width(value), y, 1f, color);
    }

    private void smallRight(String value, int right, int y, int color) {
        draw(value, right - font.width(value) * 0.75f, y, 0.75f, color);
    }

    private void fitted(String value, int cx, int y, int max, int color) {
        text(value, cx, y, Math.min(1f, max / (float) Math.max(1, font.width(value))), color);
    }

    private boolean over(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private void button(String label, int x, int y, int w, int h, int color, Runnable action) {
        boolean hover = action != null && over(x, y, w, h);
        int base = hover ? mix(color, WHITE, 0.25f) : color;
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x80000000);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, hover ? WHITE : mix(color, WHITE, 0.4f));
        gradient(x, y, w, h, mix(base, WHITE, 0.2f), mix(base, 0xFF000000, 0.35f));
        text(label, x + w / 2, y + (h - 8) / 2, 1f, WHITE);
        if (action != null) hits.add(new Hit(x, y, w, h, action));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double x = (event.x() - offsetX) / scale, y = (event.y() - offsetY) / scale;
            // later entries are drawn on top
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (x >= h.x() && x < h.x() + h.w() && y >= h.y() && y < h.y() + h.h()) {
                    hits.clear();
                    sound("click", 1f, 0.4f);
                    clickAt = now;
                    clickX = (int) x;
                    clickY = (int) y;
                    h.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
