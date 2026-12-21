package com.maidcommandprocessor.feedback;

import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.config.MaidCommandConfig;
import com.maidcommandprocessor.voice.VoiceOutputModule;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unified player feedback for maid command execution.
 * 女仆指令执行的统一玩家反馈系统。
 *
 * <p>Delivery rules:
 * <ul>
 *   <li>Feedback is delivered immediately unless the per-maid feedback cooldown
 *       (config: {@code chat.chatResponseCooldown}) is active.</li>
 *   <li>Feedback blocked by the cooldown is queued (bounded, oldest dropped first)
 *       and drained by {@link #onServerTick(ServerTickEvent.Post)} — at most one pending
 *       message per maid per tick, gated by the same cooldown.</li>
 *   <li>Queued feedback whose target player is offline is dropped.</li>
 *   <li>Queues are cleared when the server stops.</li>
 * </ul>
 */
public class MaidFeedbackSystem {
    
    public enum FeedbackType {
        SUCCESS,
        FAILURE,
        ERROR,
        COOLDOWN,
        NO_PERMISSION,
        CHAT_RESPONSE
    }
    
    public static class FeedbackMessage {
        private final FeedbackType type;
        private final String text;
        private final Component component;
        private final boolean showActionBar;
        private final boolean speak;
        private final UUID targetPlayerId;
        /**
         * The maid this feedback belongs to. Held for the lifetime of the
         * (short, bounded) cooldown-deferred queue so voice output can target
         * the right maid without a level scan; guarded by isAlive() on use.
         */
        private final Entity maidEntity;

        public FeedbackMessage(FeedbackType type, String text, Component component,
                             boolean showActionBar, boolean speak, UUID targetPlayerId,
                             Entity maidEntity) {
            this.type = type;
            this.text = text;
            this.component = component;
            this.showActionBar = showActionBar;
            this.speak = speak;
            this.targetPlayerId = targetPlayerId;
            this.maidEntity = maidEntity;
        }

        public FeedbackType getType() { return type; }
        public String getText() { return text; }
        public Component getComponent() { return component; }
        public boolean shouldShowActionBar() { return showActionBar; }
        public boolean shouldSpeak() { return speak; }
        public UUID getTargetPlayerId() { return targetPlayerId; }
        public Entity getMaidEntity() { return maidEntity; }
    }
    
    /** Maximum pending (cooldown-deferred) messages kept per maid; oldest are dropped. */
    private static final int MAX_PENDING_PER_MAI = 32;
    
    private static final Map<UUID, Deque<FeedbackMessage>> maidFeedbackQueue = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastFeedbackTime = new ConcurrentHashMap<>();
    
    /**
     * Drains cooldown-deferred feedback once per server tick (at tick end).
     */
    @SubscribeEvent
    private static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }
        for (UUID maidId : new ArrayList<>(maidFeedbackQueue.keySet())) {
            processQueuedFeedback(maidId, server);
        }
    }
    
    /**
     * Clears all pending feedback when the server stops, so stale state
     * does not leak across server restarts in the same session.
     *
     * <p>The {@code event} parameter is required by the NeoForge event bus
     * (handlers receive their event by type) but is not needed here, hence
     * the unused-parameter suppression — same pattern as
     * {@code CommandQueueModule#onMaidTick}.
     */
    @SubscribeEvent
    @SuppressWarnings("unused")
    // nosem
    private static void onServerStopped(ServerStoppedEvent event) {
        clearAllFeedbackQueues();
    }
    
    public static void sendFeedback(
            ServerPlayer player,
            Entity maidEntity,
            FeedbackType type,
            String message) {
        
        sendFeedback(player, maidEntity, type, message, false, false);
    }
    
    public static void sendFeedback(
            ServerPlayer player,
            Entity maidEntity,
            FeedbackType type,
            String message,
            boolean showActionBar,
            boolean speak) {
        
        MaidCommandConfig config = MaidCommandProcessor.config;
        UUID maidId = maidEntity.getUUID();
        
        // Check feedback cooldown (configurable, default 500ms)
        long now = System.currentTimeMillis();
        long cooldown = config.getChatResponseCooldown();
        Long lastTime = lastFeedbackTime.get(maidId);
        if (lastTime != null && (now - lastTime) < cooldown) {
            // Too frequent: defer instead of silently dropping
            enqueuePending(maidId, new FeedbackMessage(
                type,
                message,
                Component.translatable(message),
                showActionBar,
                speak && config.enableVoiceOutput.get(),
                player.getUUID(),
                maidEntity
            ));
            return;
        }

        lastFeedbackTime.put(maidId, now);

        deliver(new FeedbackMessage(
            type,
            message,
            Component.translatable(message),
            showActionBar,
            speak && config.enableVoiceOutput.get(),
            player.getUUID(),
            maidEntity
        ), player, config);
    }
    
    /**
     * Sends one feedback message to the player using the configured response
     * templates. Shared by the immediate path and the deferred queue drain.
     */
    private static void deliver(FeedbackMessage feedback, ServerPlayer player, MaidCommandConfig config) {
        String message = feedback.getText();
        
        switch (feedback.getType()) {
            case SUCCESS -> player.sendSystemMessage(
                Component.literal(String.format(config.getSuccessResponse(), message))
            );
            case FAILURE -> player.sendSystemMessage(
                Component.literal(String.format(config.getFailureResponse(), message))
            );
            case ERROR -> player.sendSystemMessage(
                Component.literal(String.format(config.getErrorResponse(), message))
            );
            case COOLDOWN -> player.sendSystemMessage(
                Component.literal(config.getCooldownResponse())
            );
            case NO_PERMISSION -> player.sendSystemMessage(
                Component.literal(config.getNoPermissionResponse())
            );
            case CHAT_RESPONSE -> player.sendSystemMessage(feedback.getComponent());
        }
        
        // Show in the real action bar if requested
        if (feedback.shouldShowActionBar()) {
            player.displayClientMessage(Component.literal(message), true);
        }
        
        // Speak if requested
        if (feedback.shouldSpeak()) {
            speakFeedback(feedback.getMaidEntity(), message);
        }
        
        MaidCommandProcessor.LOGGER.info(
            "Sent {} feedback to {} for maid {}",
            feedback.getType(), player.getName().getString(), player.getUUID()
        );
    }
    
    private static void enqueuePending(UUID maidId, FeedbackMessage feedback) {
        Deque<FeedbackMessage> queue = maidFeedbackQueue.computeIfAbsent(
            maidId, k -> new ArrayDeque<>()
        );
        synchronized (queue) {
            while (queue.size() >= MAX_PENDING_PER_MAI) {
                queue.pollFirst(); // drop oldest to keep the queue bounded
                MaidCommandProcessor.LOGGER.warn(
                    "Feedback queue for maid {} is full, dropping oldest message", maidId
                );
            }
            queue.addLast(feedback);
        }
        MaidCommandProcessor.LOGGER.debug(
            "Feedback for maid {} deferred by cooldown", maidId
        );
    }
    
    public static List<FeedbackMessage> getFeedbackQueue(UUID maidId) {
        Deque<FeedbackMessage> queue = maidFeedbackQueue.get(maidId);
        if (queue == null) {
            return Collections.emptyList();
        }
        synchronized (queue) {
            return List.copyOf(queue);
        }
    }
    
    public static void clearFeedbackQueue(UUID maidId) {
        maidFeedbackQueue.remove(maidId);
        MaidCommandProcessor.LOGGER.info("Cleared feedback queue for maid {}", maidId);
    }
    
    public static void clearAllFeedbackQueues() {
        maidFeedbackQueue.clear();
        lastFeedbackTime.clear();
        MaidCommandProcessor.LOGGER.info("Cleared all feedback queues");
    }
    
    /**
     * Processes at most one pending feedback message for the given maid,
     * gated by the feedback cooldown. Called every server tick.
     */
    public static void processQueuedFeedback(UUID maidId) {
        processQueuedFeedback(maidId, MaidCommandProcessor.server);
    }
    
    private static void processQueuedFeedback(UUID maidId, MinecraftServer server) {
        if (server == null) {
            return;
        }
        
        Deque<FeedbackMessage> queue = maidFeedbackQueue.get(maidId);
        if (queue == null) {
            return;
        }
        
        long now = System.currentTimeMillis();
        long cooldown = MaidCommandProcessor.config.getChatResponseCooldown();
        Long lastTime = lastFeedbackTime.get(maidId);
        if (lastTime != null && (now - lastTime) < cooldown) {
            return; // still cooling down
        }
        
        FeedbackMessage feedback;
        synchronized (queue) {
            if (queue.isEmpty()) {
                return;
            }
            feedback = queue.pollFirst();
            if (queue.isEmpty()) {
                maidFeedbackQueue.remove(maidId, queue);
            }
        }
        
        ServerPlayer player = server.getPlayerList().getPlayer(feedback.getTargetPlayerId());
        if (player == null) {
            MaidCommandProcessor.LOGGER.warn(
                "Dropping feedback for offline player {} (maid {})",
                feedback.getTargetPlayerId(), maidId
            );
            return;
        }
        
        lastFeedbackTime.put(maidId, now);
        deliver(feedback, player, MaidCommandProcessor.config);
    }
    
    /**
     * Routes feedback text to the voice output module, which makes the maid
     * speak it (chat bubble + LittleMaid TTS) when voice output is enabled.
     */
    public static void speakFeedback(Entity maidEntity, String message) {
        MaidCommandProcessor.LOGGER.info("Speaking feedback: {}", message);

        VoiceOutputModule.speak(maidEntity, message);
    }
}