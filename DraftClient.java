package animedraft;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

public class DraftClient implements ClientModInitializer {
    static final Map<String, Identifier> IMAGES = new HashMap<>();
    static final List<Identifier> CHARACTERS = new ArrayList<>();
    static final Anim ANIM = new Anim();
    static State state;
    private static int textureCount;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.clientboundPlay().register(DraftPayload.TYPE, DraftPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DraftPayload.TYPE, DraftPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(DraftPayload.TYPE, (payload, context) -> receive(payload.data()));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> {
            IMAGES.clear();
            CHARACTERS.clear();
            state = null;
            ANIM.reset();
        });
    }

    static void send(int... bytes) {
        byte[] data = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) data[i] = (byte) bytes[i];
        ClientPlayNetworking.send(new DraftPayload(data));
    }

    private static void receive(byte[] data) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            int type = in.readByte();
            if (type == 1) {
                String key = in.readUTF();
                byte[] png = new byte[in.readInt()];
                in.readFully(png);
                addImage(key, png);
            } else if (type == 2) {
                State old = state;
                state = State.read(in);
                ANIM.update(old, state);
                if (old == null || old.phase() != state.phase() || old.game() != state.game()) open();
            } else if (type == 3) {
                open();
            } else if (type == 5) {
                battle(in);
            } else if (type == 4) {
                state = null;
                ANIM.reset();
                Minecraft client = Minecraft.getInstance();
                if (client.gui.screen() instanceof DraftScreen) client.gui.setScreen(null);
            }
        } catch (IOException e) {
            System.err.println("[AnimeDraft] " + e);
        }
    }

    private static void battle(DataInputStream in) throws IOException {
        Minecraft client = Minecraft.getInstance();
        in.mark(2);
        int kind = in.readByte();
        in.reset();
        if (kind == 5) {                                  // duel selesai
            if (client.gui.screen() instanceof BattleScreen) client.gui.setScreen(null);
            return;
        }
        if (client.gui.screen() instanceof BattleScreen screen) {
            screen.receive(in);
        } else if (kind == 1) {                           // ESC: muncul lagi di duel berikutnya
            BattleScreen screen = new BattleScreen();
            screen.receive(in);
            client.gui.setScreen(screen);
        }
    }

    private static void addImage(String key, byte[] png) throws IOException {
        NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
        Identifier id = Identifier.fromNamespaceAndPath("animedraft", "img/" + textureCount++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "animedraft", image));
        IMAGES.put(key, id);
        if (key.startsWith("c:")) CHARACTERS.add(id);
    }

    private static void open() {
        Minecraft client = Minecraft.getInstance();
        if (state != null && !(client.gui.screen() instanceof BattleScreen) && !(client.gui.screen() instanceof DraftScreen)) client.gui.setScreen(new DraftScreen());
    }
}
