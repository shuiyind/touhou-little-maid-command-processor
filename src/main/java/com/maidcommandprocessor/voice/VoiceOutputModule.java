package com.maidcommandprocessor.voice;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.network.VoiceSpeakPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Voice output for maid command feedback.
 *
 * <p>Speech synthesis itself is a client-side capability: for each utterance
 * the server first adds a chat bubble (visible to every client tracking the
 * maid, and the fallback when no TTS is configured), then sends a
 * {@link VoiceSpeakPayload} to those clients. Each client synthesizes the
 * speech through the TTS site the player configured for that maid in the
 * LittleMaid AI settings GUI — see
 * {@link com.maidcommandprocessor.client.VoiceSpeakClientHandler}.
 *
 * <p>Disabled by default (config: {@code voice.enableVoiceOutput}). The voice
 * model and language follow the maid's own TTS configuration, not this mod's
 * config.
 */
public class VoiceOutputModule {

    private static volatile boolean initialized = false;

    public static void initialize() {
        initialized = true;
        MaidCommandProcessor.LOGGER.info(
                "Voice Output Module initialized (speech delegated to LittleMaid TTS via client payloads)");
    }

    public static boolean isInitialized() {
        return initialized;
    }

    /**
     * Makes the given maid speak the text: adds a chat bubble and asks every
     * client tracking the maid to synthesize the speech through the maid's
     * configured TTS site. Safe to call from any thread; entity data changes
     * and packet dispatch are handed to the server thread when needed.
     *
     * @param maidEntity the maid that should speak (must be an {@link EntityMaid})
     * @param text       plain text to speak and display; ignored when null/blank
     */
    public static void speak(Entity maidEntity, String text) {
        if (!MaidCommandProcessor.config.enableVoiceOutput.get()) {
            return;
        }
        if (text == null || text.isBlank()) {
            return;
        }
        MinecraftServer server = MaidCommandProcessor.server;
        if (server == null) {
            return;
        }
        if (!(maidEntity instanceof EntityMaid maid) || !maid.isAlive()) {
            MaidCommandProcessor.LOGGER.debug("Voice output skipped: maid entity unavailable");
            return;
        }
        if (server.getRunningThread() != Thread.currentThread()) {
            server.submit(() -> speakInternal(maid, text));
        } else {
            speakInternal(maid, text);
        }
    }

    /** Must run on the server thread (entity data + packet dispatch). */
    private static void speakInternal(EntityMaid maid, String text) {
        long bubbleId = 0L;
        try {
            bubbleId = maid.getChatBubbleManager().addTextChatBubble(text);
        } catch (Throwable t) {
            MaidCommandProcessor.LOGGER.warn(
                    "Failed to add chat bubble for maid {}: {}", maid.getUUID(), t.toString());
        }
        PacketDistributor.sendToPlayersTrackingEntity(
                maid, new VoiceSpeakPayload(maid.getUUID(), maid.getId(), text, bubbleId));
        MaidCommandProcessor.LOGGER.debug(
                "Voice output: maid {} speaking ({} chars, bubbleId={})",
                maid.getUUID(), text.length(), bubbleId);
    }
}