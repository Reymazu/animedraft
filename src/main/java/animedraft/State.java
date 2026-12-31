package animedraft;

import java.io.DataInputStream;
import java.io.IOException;

record State(int phase, int game, int round, int time, int you, int rerolls, Seat[] seats, boolean skill) {
    static final int LOBBY = 0, DRAFT = 1, SHOWDOWN = 2;

    record Pick(String id, String name, int value) {}

    record Seat(String name, String face, String rolledId, String rolledName, boolean picked,
                Pick[] picks, int total, int place, String grade) {}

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
        boolean skill = in.available() > 0 && in.readBoolean();
        return new State(phase, game, round, time, you, rerolls, seats, skill);
    }
}
