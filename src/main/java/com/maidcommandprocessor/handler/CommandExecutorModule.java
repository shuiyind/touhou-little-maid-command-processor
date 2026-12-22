package com.maidcommandprocessor.handler;

import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.config.MaidCommandConfig;
import com.maidcommandprocessor.feedback.MaidFeedbackSystem;
import com.maidcommandprocessor.feedback.MaidFeedbackSystem.FeedbackType;
import com.maidcommandprocessor.handler.PermissionModule.PermissionLevel;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Executes commands on behalf of a maid owner and reports what actually
 * happened.
 *
 * <p>{@link Commands#performPrefixedCommand(CommandSourceStack, String)}
 * returns {@code void} and catches command errors internally. Calling it and
 * assuming success is therefore incorrect. This class parses/validates first,
 * chains a {@link CommandResultCallback} into the source, and only reports
 * success when Minecraft's callback reports success.
 */
public class CommandExecutorModule {

    private static final Map<UUID, Long> commandCooldowns = new ConcurrentHashMap<>();
    private static final Map<String, Long> recentCommands = new ConcurrentHashMap<>();
    private static final long COMMAND_DEDUP_WINDOW_MS = 3000;
    private static final long DEFAULT_COMMAND_COOLDOWN_MS = 1000;

    public enum Status {
        SUCCESS,
        FAILURE,
        ERROR
    }

    public record CommandExecutionResult(Status status, int result, String message) {
        public boolean succeeded() {
            return status == Status.SUCCESS;
        }

        static CommandExecutionResult success(int result) {
            return new CommandExecutionResult(Status.SUCCESS, result, "");
        }

        static CommandExecutionResult failure(String message) {
            return new CommandExecutionResult(Status.FAILURE, 0, message);
        }

        static CommandExecutionResult error(String message) {
            return new CommandExecutionResult(Status.ERROR, 0, message);
        }
    }

    private static final class ResultCapture implements CommandResultCallback {
        private final CommandResultAccumulator accumulator = new CommandResultAccumulator();

        @Override
        public void onResult(boolean success, int result) {
            accumulator.record(success, result);
        }
    }

    public static void initialize() {
        MaidCommandProcessor.LOGGER.info("CommandExecutorModule initialized");
    }

    /**
     * Executes one command after checking the maid permission policy and rate
     * limits. All player-facing feedback is emitted from here.
     */
    public static CommandExecutionResult executeCommand(
            CommandSourceStack sourceStack,
            String command,
            ServerPlayer maidOwner,
            Entity maidEntity) {

        String rawCommand = CommandPolicy.stripLeadingSlash(command);
        if (rawCommand.isEmpty()) {
            return CommandExecutionResult.failure("Command is empty");
        }

        MaidCommandConfig config = MaidCommandProcessor.config;
        PermissionLevel permissionLevel = PermissionModule.getPlayerPermission(maidOwner);
        CommandPolicy.Settings policy = new CommandPolicy.Settings(
                config.requirePermission(),
                config.getDangerousCommands(),
                config.getMinPermissionForDangerous(),
                config.allowVanillaCommands()
        );

        if (!CommandPolicy.isAllowed(permissionLevel, rawCommand, policy)) {
            MaidCommandProcessor.LOGGER.warn(
                    "Player [{}] at permission level {} is not allowed to run [{}]",
                    maidOwner.getName().getString(), permissionLevel, rawCommand
            );
            MaidFeedbackSystem.sendFeedback(maidOwner, maidEntity, FeedbackType.NO_PERMISSION, "");
            return CommandExecutionResult.failure("You do not have permission to run this command");
        }

        long now = System.currentTimeMillis();
        String dedupKey = maidOwner.getStringUUID() + ":" + CommandPolicy.normalizeCommand(rawCommand);
        Long lastExecTime = recentCommands.get(dedupKey);
        if (lastExecTime != null && (now - lastExecTime) < COMMAND_DEDUP_WINDOW_MS) {
            MaidCommandProcessor.LOGGER.info(
                    "Duplicate command detected, skipping: {} (executed {}ms ago)",
                    rawCommand, now - lastExecTime
            );
            MaidFeedbackSystem.sendFeedback(maidOwner, maidEntity, FeedbackType.COOLDOWN, "");
            return CommandExecutionResult.failure("The same command was executed recently");
        }
        recentCommands.entrySet().removeIf(entry -> (now - entry.getValue()) > 10000);

        if (isInCooldown(maidEntity.getUUID())) {
            MaidFeedbackSystem.sendFeedback(maidOwner, maidEntity, FeedbackType.COOLDOWN, "");
            return CommandExecutionResult.failure("The maid is cooling down");
        }

        CommandExecutionResult result = validateAndExecute(sourceStack, rawCommand);
        if (result.status() == Status.ERROR && result.message().startsWith("Invalid command:")) {
            // A syntactically invalid command was never executed, so it should
            // not consume a cooldown or the duplicate-command window.
            sendExecutionFeedback(maidOwner, maidEntity, rawCommand, result);
            return result;
        }

        recentCommands.put(dedupKey, now);
        setCooldown(maidEntity.getUUID());
        sendExecutionFeedback(maidOwner, maidEntity, rawCommand, result);
        return result;
    }

    /**
     * Executes commands without the single-command cooldown. The caller checks
     * rate limits once for the batch. Every command is still permission-checked.
     */
    public static int executeBatchCommands(
            CommandSourceStack sourceStack,
            List<String> commands,
            ServerPlayer maidOwner,
            Entity maidEntity) {

        MaidCommandConfig config = MaidCommandProcessor.config;
        PermissionLevel permissionLevel = PermissionModule.getPlayerPermission(maidOwner);
        CommandPolicy.Settings policy = new CommandPolicy.Settings(
                config.requirePermission(),
                config.getDangerousCommands(),
                config.getMinPermissionForDangerous(),
                config.allowVanillaCommands()
        );

        if (isInCooldown(maidEntity.getUUID())) {
            MaidFeedbackSystem.sendFeedback(maidOwner, maidEntity, FeedbackType.COOLDOWN, "");
            return 0;
        }
        setCooldown(maidEntity.getUUID());

        int successCount = 0;
        for (String input : commands) {
            String rawCommand = CommandPolicy.stripLeadingSlash(input);
            if (rawCommand.isEmpty()) {
                continue;
            }
            if (!CommandPolicy.isAllowed(permissionLevel, rawCommand, policy)) {
                MaidCommandProcessor.LOGGER.warn(
                        "Skipping batch command [{}] for player [{}] at permission level {}",
                        rawCommand, maidOwner.getName().getString(), permissionLevel
                );
                MaidFeedbackSystem.sendFeedback(maidOwner, maidEntity, FeedbackType.NO_PERMISSION, "");
                continue;
            }

            CommandExecutionResult result = validateAndExecute(sourceStack, rawCommand);
            sendExecutionFeedback(maidOwner, maidEntity, rawCommand, result);
            if (result.succeeded()) {
                successCount++;
            }
        }

        MaidCommandProcessor.LOGGER.info(
                "Batch execution complete: {}/{} commands succeeded",
                successCount, commands.size()
        );
        return successCount;
    }

    private static void sendExecutionFeedback(
            ServerPlayer player,
            Entity maid,
            String rawCommand,
            CommandExecutionResult result) {
        switch (result.status()) {
            case SUCCESS -> MaidFeedbackSystem.sendFeedback(
                    player, maid, FeedbackType.SUCCESS, rawCommand, false, true);
            case FAILURE -> MaidFeedbackSystem.sendFeedback(
                    player, maid, FeedbackType.FAILURE, rawCommand + " — " + result.message(), false, true);
            case ERROR -> MaidFeedbackSystem.sendFeedback(
                    player, maid, FeedbackType.ERROR, result.message(), false, true);
        }
    }

    /**
     * Parses, validates and executes one raw command, capturing Minecraft's
     * command result callback. Must run on the server thread.
     */
    private static CommandExecutionResult validateAndExecute(
            CommandSourceStack sourceStack,
            String rawCommand) {

        ResultCapture capture = new ResultCapture();
        // Preserve the source's original callback (for example command stats)
        // while also observing the result ourselves.
        CommandSourceStack observedSource = sourceStack.withCallback(
                CommandResultCallback.chain(sourceStack.callback(), capture)
        );

        ParseResults<CommandSourceStack> parsed;
        try {
            parsed = sourceStack.getServer().getCommands().getDispatcher()
                    .parse(rawCommand, observedSource);
            Commands.validateParseResults(parsed);
            // A partial command such as "give" can consume the whole input and
            // have no parse exception, yet no executable command node exists.
            if (parsed.getContext().getCommand() == null) {
                return CommandExecutionResult.error("Invalid command: incomplete command or unresolved argument");
            }
        } catch (CommandSyntaxException e) {
            String message = e.getRawMessage() != null ? e.getRawMessage().getString() : e.getMessage();
            return CommandExecutionResult.error("Invalid command: " + message);
        } catch (RuntimeException e) {
            String message = describeError(e);
            MaidCommandProcessor.LOGGER.error("Error parsing command [{}]: {}", rawCommand, message, e);
            return CommandExecutionResult.error(message);
        }

        try {
            sourceStack.getServer().getCommands().performCommand(parsed, rawCommand);
        } catch (RuntimeException e) {
            String message = describeError(e);
            MaidCommandProcessor.LOGGER.error("Error executing command [{}]: {}", rawCommand, message, e);
            return CommandExecutionResult.error(message);
        }

        if (!capture.accumulator.hasResult()) {
            MaidCommandProcessor.LOGGER.warn("Command [{}] returned without a result callback (failed or cancelled)", rawCommand);
            return CommandExecutionResult.error(
                    "Minecraft did not report a command result (the command failed or was cancelled)");
        }
        if (!capture.accumulator.succeeded()) {
            MaidCommandProcessor.LOGGER.info("Command [{}] had at least one failed branch", rawCommand);
            return CommandExecutionResult.failure("Minecraft rejected the command or at least one branch could not be executed");
        }
        MaidCommandProcessor.LOGGER.info(
                "Command [{}] succeeded (last result {})", rawCommand, capture.accumulator.lastResult());
        return CommandExecutionResult.success(capture.accumulator.lastResult());
    }

    private static String describeError(Throwable e) {
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }

    private static void setCooldown(UUID maidId) {
        commandCooldowns.put(maidId, System.currentTimeMillis() + DEFAULT_COMMAND_COOLDOWN_MS);
    }

    public static boolean isInCooldown(UUID maidId) {
        Long cooldownEnd = commandCooldowns.get(maidId);
        if (cooldownEnd == null) {
            return false;
        }
        if (System.currentTimeMillis() > cooldownEnd) {
            commandCooldowns.remove(maidId, cooldownEnd);
            return false;
        }
        return true;
    }
}
