package com.maidcommandprocessor.handler;

import com.maidcommandprocessor.handler.PermissionModule.PermissionLevel;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Pure command-permission rules used by the AI command path.
 *
 * <p>This class deliberately has no Minecraft runtime dependencies so its
 * behaviour can be covered by ordinary JVM tests.
 */
public final class CommandPolicy {

    private static final Set<String> BASIC_COMMANDS =
            Set.of("weather", "time", "tp", "kill", "give");

    private static final Set<String> ADVANCED_COMMANDS = Set.of(
            "op", "deop", "gamemode", "gamerule", "fill", "replaceitem", "tag", "title", "bossbar",
            "summon", "setblock", "scoreboard", "effect", "clone"
    );

    /**
     * The mod's own administrative command is never available to the AI.
     * {@code execute} is intentionally ADMIN-only because it can dispatch any
     * other command through its {@code run} subcommand.
     */
    private static final String INTERNAL_COMMAND = "maidcmd";

    private CommandPolicy() {
    }

    public record Settings(
            boolean requirePermission,
            List<? extends String> dangerousPatterns,
            int minPermissionForDangerous,
            boolean commandsEnabled
    ) {
        public Settings {
            dangerousPatterns = dangerousPatterns == null ? List.of() : List.copyOf(dangerousPatterns);
        }
    }

    /**
     * Returns whether a player at the given permission level may execute the
     * command through a maid AI tool.
     */
    public static boolean isAllowed(PermissionLevel level, String command, Settings settings) {
        String normalized = normalizeCommand(command);
        if (normalized.isEmpty()) {
            return false;
        }

        String base = baseCommand(normalized);
        // Never let a maid call the administration command, even if the
        // permission switch is disabled. This also prevents recursive usage.
        if (INTERNAL_COMMAND.equals(base)) {
            return false;
        }
        if (!settings.commandsEnabled()) {
            return false;
        }
        if (!settings.requirePermission()) {
            return true;
        }
        if (level == null) {
            return false;
        }
        if (level == PermissionLevel.ADMIN) {
            return true;
        }
        if (isDangerous(normalized, settings.dangerousPatterns())
                && level.getLevel() < settings.minPermissionForDangerous()) {
            return false;
        }

        return switch (level) {
            case NONE -> false;
            case BASIC -> BASIC_COMMANDS.contains(base);
            case ADVANCED -> BASIC_COMMANDS.contains(base) || ADVANCED_COMMANDS.contains(base);
            case ADMIN -> true;
        };
    }

    /**
     * Trims a command and removes leading slashes; Minecraft's dispatcher
     * expects unprefixed input.
     */
    public static String stripLeadingSlash(String command) {
        if (command == null) {
            return "";
        }
        String stripped = command.strip();
        while (stripped.startsWith("/")) {
            stripped = stripped.substring(1).stripLeading();
        }
        return stripped;
    }

    /**
     * Normalizes command text for rule matching only. The command actually
     * passed to Minecraft keeps its original argument formatting.
     */
    public static String normalizeCommand(String command) {
        return stripLeadingSlash(command).replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public static String baseCommand(String command) {
        String normalized = normalizeCommand(command);
        int firstSpace = normalized.indexOf(' ');
        return firstSpace < 0 ? normalized : normalized.substring(0, firstSpace);
    }

    public static boolean isDangerous(String command, List<? extends String> patterns) {
        String normalized = normalizeCommand(command);
        for (String pattern : patterns) {
            String normalizedPattern = normalizeCommand(pattern);
            if (!normalizedPattern.isEmpty() && normalized.startsWith(normalizedPattern)) {
                return true;
            }
        }
        return false;
    }

    public static Set<String> getBasicCommands() {
        return new TreeSet<>(BASIC_COMMANDS);
    }

    public static Set<String> getAdvancedCommands() {
        return new TreeSet<>(ADVANCED_COMMANDS);
    }
}
