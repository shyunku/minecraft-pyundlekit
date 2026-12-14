package dev.shyunku.pyundlekit.client;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import io.netty.buffer.ByteBuf;
import net.minecraft.resources.Identifier;

/** A JSON message on the "pyundle:main" channel shared with the server plugin. */
public record PyundlePayload(String json) implements CustomPacketPayload {
    public static final int MAX_LENGTH = 1 << 20;
    public static final Type<PyundlePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("pyundle", "main"));
    public static final StreamCodec<ByteBuf, PyundlePayload> CODEC =
        ByteBufCodecs.stringUtf8(MAX_LENGTH).map(PyundlePayload::new, PyundlePayload::json);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
