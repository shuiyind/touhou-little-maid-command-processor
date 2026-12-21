package com.maidcommandprocessor.network;

import com.maidcommandprocessor.MaidCommandProcessor;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Clientbound payload asking the receiving client to make a maid speak a text
 * through the TTS site the player configured for that maid (LittleMaid AI
 * settings). See {@link com.maidcommandprocessor.client.VoiceSpeakClientHandler}.
 *
 * @param maidId   UUID of the target maid (identity check on the client)
 * @param entityId numeric entity id of the target maid (O(1) client lookup;
 *                 ids can be recycled after removal, hence the UUID check)
 * @param text     text to speak and display
 * @param bubbleId server-side chat bubble id created for this utterance
 *                 (0 when no bubble could be added); the maid's TTS callback
 *                 updates/removes that bubble when synthesis finishes
 */
public record VoiceSpeakPayload(UUID maidId, int entityId, String text, long bubbleId)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<VoiceSpeakPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(MaidCommandProcessor.MOD_ID, "voice_speak"));

    /** UUID has no built-in stream codec; encode as most/least significant longs. */
    private static final StreamCodec<RegistryFriendlyByteBuf, UUID> UUID_CODEC = StreamCodec.of(
            (buf, uuid) -> {
                buf.writeLong(uuid.getMostSignificantBits());
                buf.writeLong(uuid.getLeastSignificantBits());
            },
            buf -> new UUID(buf.readLong(), buf.readLong()));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoiceSpeakPayload> STREAM_CODEC =
            StreamCodec.composite(
                    UUID_CODEC, VoiceSpeakPayload::maidId,
                    ByteBufCodecs.VAR_INT, VoiceSpeakPayload::entityId,
                    ByteBufCodecs.STRING_UTF8, VoiceSpeakPayload::text,
                    ByteBufCodecs.VAR_LONG, VoiceSpeakPayload::bubbleId,
                    VoiceSpeakPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
