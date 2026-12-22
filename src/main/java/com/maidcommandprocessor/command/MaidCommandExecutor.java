package com.maidcommandprocessor.command;

import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.handler.CommandPolicy;
import com.maidcommandprocessor.handler.CommandExecutorModule;
import com.maidcommandprocessor.handler.PermissionModule;
import com.maidcommandprocessor.handler.PermissionModule.PermissionLevel;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class MaidCommandExecutor {
    
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("maidcmd")
                .then(Commands.literal("exec")
                    .requires(MaidCommandExecutor::canUseExec)
                    .then(Commands.argument("command", StringArgumentType.greedyString())
                        .executes(MaidCommandExecutor::executeCommand)))
                .then(Commands.literal("check")
                    .executes(MaidCommandExecutor::checkPermission))
                .then(Commands.literal("list")
                    .executes(MaidCommandExecutor::listCommands))
        );
    }
    
    private static int executeCommand(CommandContext<CommandSourceStack> context) {
        String command = StringArgumentType.getString(context, "command");
        CommandSourceStack source = context.getSource();
        
        MaidCommandProcessor.LOGGER.info("MaidCommandExecutor: Executing command: {}", command);
        
        try {
            source.getServer().getCommands().performPrefixedCommand(source, command);
            
            source.sendSystemMessage(
                Component.translatable("maid_command_processor.executor.dispatched", command)
            );
            
            return Command.SINGLE_SUCCESS;
        } catch (Exception e) {
            MaidCommandProcessor.LOGGER.error("MaidCommandExecutor error: {}", e.getMessage());
            source.sendSystemMessage(
                Component.translatable("maid_command_processor.executor.error", e.getMessage())
            );
            return 0;
        }
    }
    
    private static int checkPermission(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendSystemMessage(Component.translatable("maid_command_processor.executor.not_player"));
            return 0;
        }
        
        PermissionLevel permission = PermissionModule.getPlayerPermission(player);
        
        source.sendSystemMessage(Component.translatable(
            "maid_command_processor.executor.permission",
            player.getName().getString(),
            permission.getName(),
            permission.getLevel()
        ));
        
        return Command.SINGLE_SUCCESS;
    }
    
    private static int listCommands(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        
        source.sendSystemMessage(Component.translatable("maid_command_processor.executor.basic_commands"));
        
        for (String cmd : CommandPolicy.getBasicCommands()) {
            source.sendSystemMessage(Component.literal("  - " + cmd));
        }
        
        source.sendSystemMessage(Component.translatable("maid_command_processor.executor.advanced_commands"));
        
        for (String cmd : CommandPolicy.getAdvancedCommands()) {
            source.sendSystemMessage(Component.literal("  - " + cmd));
        }
        
        return Command.SINGLE_SUCCESS;
    }

    /**
     * Raw command execution bypasses the maid's tiered policy, so it is
     * reserved for mod ADMINs. Non-player command sources (the dedicated
     * server console or command blocks) must also hold vanilla permission 2+.
     */
    private static boolean canUseExec(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player != null) {
            return PermissionModule.getPlayerPermission(player) == PermissionLevel.ADMIN;
        }
        return source.hasPermission(2);
    }
}
