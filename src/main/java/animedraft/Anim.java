package animedraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Turns differences between two server states into timed animations. Seats are keyed by name. */
class Anim {
    static final long ROLL = 1600, FLY = 500;

    record Fly(String seat, int stat, String image, long start) {}

    final Map<String, Long> rollStart = new HashMap<>();
    final List<Fly> flies = new ArrayList<>();
    long showdownStart;

    void reset() {
        rollStart.clear();
        flies.clear();
        showdownStart = 0;
    }

    void update(State old, State now) {
        long time = System.currentTimeMillis();
        if (old == null || old.game() != now.game()) reset();
        flies.removeIf(f -> time > f.start() + FLY);

        for (State.Seat seat : now.seats()) {
            State.Seat before = find(old, seat.name());
            long free = time;
            if (before != null && old.game() == now.game()) {
                long rolling = rollStart.getOrDefault(seat.name(), 0L) + ROLL;
                for (int i = 0; i < 5; i++) {
                    if (seat.picks()[i] != null && (before.picks()[i] == null || !before.picks()[i].id().equals(seat.picks()[i].id()))) {
                        // a bot picks in the same packet as its new roll, so let the roll finish first
                        boolean newRoll = !before.rolledId().equals(seat.rolledId()) || old.round() != now.round();
                        boolean bot = seat.name().startsWith("Bot");
                        long start = bot && newRoll ? time + ROLL : Math.max(time, rolling);
                        flies.add(new Fly(seat.name(), i, seat.picks()[i].id(), start));
                        if (!bot) free = start + FLY;
                    }
                }
            }
            if (before != null && old.game() == now.game()) {
                String was = benchOf(old, seat.name()), is = benchOf(now, seat.name());
                if (!is.isEmpty() && !is.equals(was)) {
                    boolean bot = seat.name().startsWith("Bot");
                    boolean newRoll = !before.rolledId().equals(seat.rolledId()) || old.round() != now.round();
                    long rolling = rollStart.getOrDefault(seat.name(), 0L) + ROLL;
                    long start = bot && newRoll ? time + ROLL : Math.max(time, rolling);
                    flies.add(new Fly(seat.name(), 5, is, start));
                    if (!bot) free = start + FLY;
                }
            }
            boolean changed = before == null || !before.rolledId().equals(seat.rolledId()) || old.round() != now.round();
            if (now.phase() == State.DRAFT && changed && now.round() != 7) rollStart.put(seat.name(), free);
        }
        if (now.phase() == State.SHOWDOWN && (old == null || old.phase() != State.SHOWDOWN)) {
            showdownStart = time + FLY + 200;
        }
    }

    private static String benchOf(State state, String name) {
        for (int i = 0; i < state.seats().length; i++) {
            if (state.seats()[i].name().equals(name)) return state.extra()[i].benchId();
        }
        return "";
    }

    private static State.Seat find(State state, String name) {
        if (state == null) return null;
        for (State.Seat seat : state.seats()) {
            if (seat.name().equals(name)) return seat;
        }
        return null;
    }

    boolean rolling(String seat) {
        return System.currentTimeMillis() < rollStart.getOrDefault(seat, 0L) + ROLL;
    }

    boolean flying(String seat, int stat) {
        long time = System.currentTimeMillis();
        for (Fly f : flies) {
            if (f.seat().equals(seat) && f.stat() == stat && time < f.start() + FLY) return true;
        }
        return false;
    }
}
