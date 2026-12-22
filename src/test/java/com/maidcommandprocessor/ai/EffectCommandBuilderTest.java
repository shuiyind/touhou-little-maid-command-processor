package com.maidcommandprocessor.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EffectCommandBuilderTest {

    @Test
    void passesSecondsDirectlyAndInvertsShowParticlesForHideParticles() {
        assertEquals("/effect give @s minecraft:speed 60 2 true",
                EffectCommandBuilder.build("@s", "speed", 60, 2, false));
        assertEquals("/effect give @s minecraft:speed 60 2 false",
                EffectCommandBuilder.build("@s", "speed", 60, 2, true));
    }

    @Test
    void keepsNamedTargetAndModdedEffectNamespace() {
        assertEquals("/effect give Alice apotheosis:flight 10 0 false",
                EffectCommandBuilder.build("Alice", "apotheosis:flight", 10, 0, true));
    }

    @Test
    void acceptsMinecraftDurationBoundaryAndRejectsUnsupportedValues() {
        assertEquals("/effect give @s minecraft:speed 1000000 0 false",
                EffectCommandBuilder.build("@s", "speed", 1_000_000, 0, true));
        assertThrows(IllegalArgumentException.class,
                () -> EffectCommandBuilder.build("@s", "speed", 1_000_001, 0, true));
        assertThrows(IllegalArgumentException.class,
                () -> EffectCommandBuilder.build(" ", "speed", 10, 0, true));
        assertThrows(IllegalArgumentException.class,
                () -> EffectCommandBuilder.build("@s", "speed", 10, 256, true));
    }
}
