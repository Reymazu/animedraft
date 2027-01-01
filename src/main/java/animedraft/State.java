package animedraft;

import java.io.DataInputStream;
import java.io.IOException;

record State(int phase, int game, int round, int time, int you, int rerolls, Seat[] seats, int mode, Extra[] extra, Dev dev) {
    static final int LOBBY = 0, DRAFT = 1, SHOWDOWN = 2;

    record Pick(String id, String name, int value) {}

    record Seat(String name, String face, String rolledId, String rolledName, boolean picked,
                Pick[] picks, int total, int place, String grade) {}

    record Extra(String[] picks, String rolled, String benchId, String benchName, String benchRarity) {}

    record Dev(boolean admin, int rerolls, boolean rarity, int timer, int benchTimer) {}

    static State read(DataInputStream in) throws IOException {
        int phase = in.readByte(), game = in.readInt(), round = in.readByte(), time = in.readShort();
        int you = in.readByte(), rerolls = in.readByte();
        Seat[] seats = new Seat[in.readByte()];
        for (int i = 0; i < seats.length; i++) {
            String name = in.readUTF(), face = in.readUTF(), rolledId = in.readUTF(), rolledName = in.readUTF();
            boolean picked = in.readBoolean();
            Pick[] picks = new Pick[5];
            for (int j = 0; j < 5; j++) {
                if (in.readBoolean()) picks[j] = new Pick(in.readUTF(), in.readUTF(), in.readByte());
            }
            seats[i] = new Seat(name, face, rolledId, rolledName, picked, picks, in.readShort(), in.readByte(), in.readUTF());
        }
        int mode = in.available() > 0 ? in.readByte() : 0;
        Extra[] extra = new Extra[seats.length];
        for (int i = 0; i < seats.length; i++) {
            String[] picks = {"", "", "", "", ""};
            String rolled = "", id = "", name = "", rarity = "";
            if (in.available() > 0) {
                for (int j = 0; j < 5; j++) picks[j] = in.readUTF();
                rolled = in.readUTF();
                id = in.readUTF();
                name = in.readUTF();
                rarity = in.readUTF();
            }
            extra[i] = new Extra(picks, rolled, id, name, rarity);
        }
        Dev dev = in.available() > 0
                ? new Dev(in.readBoolean(), in.readByte(), in.readBoolean(), in.readShort(), in.readShort())
                : new Dev(false, 1, true, 20, 25);
        return new State(phase, game, round, time, you, rerolls, seats, mode, extra, dev);
    }
}
