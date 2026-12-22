package com.maidcommandprocessor.ai;

/**
 * Pure command builder for the apply-effect tool. Kept separate from the tool
 * class so its target handling and parameter validation are testable without
 * a Minecraft game runtime.
 */
public final class EffectCommandBuilder {

    /** Upper bound of the {@code seconds} argument in Minecraft 1.21.1. */
    public static final int MAX_DURATION_SECONDS = 1_000_000;
    public static final int MAX_AMPLIFIER = 255;

    private EffectCommandBuilder() {
    }

    public static String build(
            String target,
            String effectType,
            int durationSeconds,
            int amplifier,
            boolean showParticles) {

        if (target == null || target.isBlank()) {
            throw new IllegalArgumentException("target cannot be empty");
        }
        if (effectType == null || effectType.isBlank()) {
            throw new IllegalArgumentException("effect type cannot be empty");
        }
        if (durationSeconds < 1 || durationSeconds > MAX_DURATION_SECONDS) {
            throw new IllegalArgumentException(
                    "duration must be between 1 and " + MAX_DURATION_SECONDS + " seconds");
        }
        if (amplifier < 0 || amplifier > MAX_AMPLIFIER) {
            throw new IllegalArgumentException("amplifier must be between 0 and " + MAX_AMPLIFIER);
        }

        String targetText = target.strip();
        String effectId = effectType.strip();
        if (!effectId.contains(":")) {
            effectId = "minecraft:" + effectId;
        }
        // 1.21.1 takes seconds directly and names the last argument
        // "hideParticles", which is the inverse of our show_particles input.
        return "/effect give " + targetText + " " + effectId + " " + durationSeconds + " " + amplifier
                + (showParticles ? " false" : " true");
    }
}
