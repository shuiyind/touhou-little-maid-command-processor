package com.maidcommandprocessor.handler;

import com.maidcommandprocessor.handler.PermissionModule.PermissionLevel;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandPolicyTest {

    private static final List<String> DANGEROUS = List.of(
            "/kill @a", "/op @a", "/gamemode 3", "/gamerule doDayNightCycle false"
    );
    private static final CommandPolicy.Settings SAFE =
            new CommandPolicy.Settings(true, DANGEROUS, 2, true);

    @Test
    void noneLevelCannotRunCommands() {
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.NONE, "weather clear", SAFE));
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.NONE, "give @s diamond", SAFE));
    }

    @Test
    void basicLevelAllowsOnlyBasicRoots() {
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.BASIC, "/weather clear", SAFE));
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.BASIC, "time set day", SAFE));
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.BASIC, "/give @s diamond", SAFE));
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.BASIC, "/gamemode creative", SAFE));
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.BASIC, "/summon cow", SAFE));
    }

    @Test
    void dangerousPatternOverridesBasicPermissionWithoutBlockingOtherUsesOfTheRoot() {
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.BASIC, "/kill @a", SAFE));
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.BASIC, "/kill @e[type=creeper]", SAFE));
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.ADVANCED, "/kill @a", SAFE));
    }

    @Test
    void executeIsAdminOnlyBecauseItCanRunNestedCommands() {
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.ADVANCED, "/execute run op @s", SAFE));
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.ADVANCED, "/effect give @s speed 60 0", SAFE));
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.ADMIN, "/execute run op @s", SAFE));
    }

    @Test
    void adminCanRunOtherwiseUnknownRootsButNeverTheInternalCommand() {
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.ADMIN, "/tlm power", SAFE));
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.ADMIN, "/maidcmd exec weather clear", SAFE));
        assertFalse(CommandPolicy.isAllowed(
                PermissionLevel.ADMIN, "  /MAIDCMD check", new CommandPolicy.Settings(true, List.of(), 2, true)));
    }

    @Test
    void disablingPermissionValidationStillBlocksTheInternalCommand() {
        CommandPolicy.Settings disabled = new CommandPolicy.Settings(false, DANGEROUS, 3, true);
        assertTrue(CommandPolicy.isAllowed(PermissionLevel.NONE, "/op @a", disabled));
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.ADMIN, "/maidcmd exec say hi", disabled));
    }

    @Test
    void legacyMasterSwitchDisablesEverythingEvenForAdminOrDisabledPermissionChecks() {
        CommandPolicy.Settings switchedOff = new CommandPolicy.Settings(false, DANGEROUS, 1, false);
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.ADMIN, "weather clear", switchedOff));
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.NONE, "give @s diamond", switchedOff));
    }

    @Test
    void dangerousMatchingTreatsTheConfiguredTextAsACommandPrefix() {
        assertTrue(CommandPolicy.isDangerous("kille @a", List.of("/kille")));
        assertFalse(CommandPolicy.isDangerous("/kill @e[type=cow]", DANGEROUS));
        assertFalse(CommandPolicy.isDangerous("/gamemode creative", DANGEROUS));
    }

    @Test
    void emptyCommandsAndBadLevelsAreRejected() {
        assertFalse(CommandPolicy.isAllowed(PermissionLevel.ADMIN, "   /   ", SAFE));
        assertFalse(CommandPolicy.isAllowed(null, "weather clear", SAFE));
    }
}
