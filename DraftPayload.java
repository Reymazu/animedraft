package animedraft;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Raw bytes on animedraft:main, matching the Paper plugin. */
public record DraftPayload(byte[] data) implements CustomPacketPayload {
    public static final Type<DraftPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("animedraft", "main"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DraftPayload> CODEC =
            CustomPacketPayload.codec(DraftPayload::write, DraftPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBytes(data);
    }

    private static DraftPayload read(FriendlyByteBuf buf) {
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        return new DraftPayload(bytes);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
