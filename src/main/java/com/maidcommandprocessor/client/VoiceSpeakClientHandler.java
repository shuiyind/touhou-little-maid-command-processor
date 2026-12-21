package com.maidcommandprocessor.client;

import com.github.tartaricacid.touhoulittlemaid.ai.manager.entity.MaidAIChatManager;
import com.github.tartaricacid.touhoulittlemaid.ai.service.tts.TTSSite;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.network.VoiceSpeakPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;

/**
 * Client-side handling of {@link VoiceSpeakPayload}: makes the target maid
 * speak the text through the TTS site the player configured for that maid in
 * the LittleMaid AI settings GUI. Invoked on the client main thread (the
 * payload registrar dispatches on {@code HandlerThread.MAIN} by default).
 *
 * <p>If the maid has no enabled TTS site, nothing is synthesized; the
 * chat bubble added server-side by {@code VoiceOutputModule} already provides
 * a visible fallback, so this is a graceful no-op rather than an error.
 *
 * <p>This class references client-only Minecraft classes and must only be
 * loaded on the client distribution: the registrar reaches {@link #INSTANCE}
 * only inside a distribution-guarded lambda body, so a dedicated server
 * never loads this class.
 */
public final class VoiceSpeakClientHandler implements IPayloadHandler<VoiceSpeakPayload> {

    public static final VoiceSpeakClientHandler INSTANCE = new VoiceSpeakClientHandler();

    private VoiceSpeakClientHandler() {
    }

    /**
     * {@inheritDoc} — the {@code context} parameter is required by the
     * {@link IPayloadHandler} contract; nothing is needed from it here
     * because this handler already runs on the client main thread.
     */
    @Override
    public void handle(VoiceSpeakPayload payload, IPayloadContext context) {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            Level level = minecraft.level;
            if (level == null) {
                return;
            }
            Entity entity = level.getEntity(payload.entityId());
            // Entity ids can be recycled after an entity is removed; verify
            // identity by UUID before treating the lookup as a match.
            if (entity == null
                    || !payload.maidId().equals(entity.getUUID())
                    || !(entity instanceof EntityMaid maid)) {
                MaidCommandProcessor.LOGGER.debug(
                        "Voice speak payload ignored: maid {} (entity id {}) not found on client",
                        payload.maidId(), payload.entityId());
                return;
            }
            MaidAIChatManager chatManager = maid.getAiChatManager();
            if (chatManager == null) {
                return;
            }
            TTSSite ttsSite = chatManager.getTTSSite();
            if (ttsSite == null || !ttsSite.enabled()) {
                MaidCommandProcessor.LOGGER.debug(
                        "Maid {} has no enabled TTS site; chat bubble fallback only",
                        payload.maidId());
                return;
            }
            String text = payload.text();
            // MaidAIChatManager.tts(site, chatText, textToSpeak, waitingChatBubbleId):
            // the voice model/language come from the maid's own TTS configuration;
            // the maid's callback updates or removes the chat bubble once
            // synthesis and playback finish.
            chatManager.tts(ttsSite, text, text, payload.bubbleId());
        } catch (Throwable t) {
            MaidCommandProcessor.LOGGER.error(
                    "Failed to speak payload for maid {} on client", payload.maidId(), t);
        }
    }
}
