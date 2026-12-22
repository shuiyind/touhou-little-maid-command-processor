package com.maidcommandprocessor.ai;

import com.github.tartaricacid.touhoulittlemaid.ai.agent.tool.ITool;
import com.github.tartaricacid.touhoulittlemaid.ai.manager.entity.LLMCallback;
import com.github.tartaricacid.touhoulittlemaid.ai.service.function.schema.parameter.ObjectParameter;
import com.github.tartaricacid.touhoulittlemaid.ai.service.function.schema.parameter.Parameter;
import com.github.tartaricacid.touhoulittlemaid.ai.service.function.schema.parameter.StringParameter;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.handler.PermissionModule;
import com.maidcommandprocessor.handler.PermissionModule.PermissionLevel;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Locale;

/**
 * Permission management tool.
 *
 * <p>Rules (also documented in README): ADMIN can grant, set, revoke and
 * inspect any online player. ADVANCED can only revoke a BASIC player back to
 * NONE. Everyone can inspect their own level.
 */
public class PermissionTool implements ITool<PermissionTool.PermissionResult> {

    public static final String TOOL_ID = "manage_permission";
    private static final String TOOL_DESC = "Manage or inspect player permissions for maid command execution. ADMIN can grant, set or revoke permissions; ADVANCED can only revoke BASIC players; any player can check their own permission.";

    public static final String PARAM_ACTION = "action";
    public static final String PARAM_PLAYER = "player";
    public static final String PARAM_LEVEL = "level";
    public static final String PARAM_DESCRIPTION = "description";

    private static final Codec<PermissionResult> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf(PARAM_ACTION, "check").forGetter(PermissionResult::action),
            Codec.STRING.optionalFieldOf(PARAM_PLAYER, "").forGetter(PermissionResult::player),
            Codec.STRING.optionalFieldOf(PARAM_LEVEL, "").forGetter(PermissionResult::level),
            Codec.STRING.optionalFieldOf(PARAM_DESCRIPTION, "").forGetter(PermissionResult::description)
    ).apply(instance, PermissionResult::new));

    public record PermissionResult(String action, String player, String level, String description) {}

    @Override
    public String id() {
        return TOOL_ID;
    }

    @Override
    public String summary(EntityMaid maid) {
        return TOOL_DESC;
    }

    @Override
    public Parameter parameters(ObjectParameter parent, EntityMaid maid) {
        ObjectParameter param = ObjectParameter.create()
                .setTitle("Manage Player Permissions")
                .setDescription("Inspect or change permissions for maid command execution.");

        param.addProperties(PARAM_ACTION, StringParameter.create()
                .setTitle("Action")
                .setDescription("One of: check, grant (raise one level), revoke (set to NONE), set (set a specific level)")
                .addEnumValues("check", "grant", "revoke", "set"), true);

        param.addProperties(PARAM_PLAYER, StringParameter.create()
                .setTitle("Player Name")
                .setDescription("Online target player name. Leave empty to target the owner."), false);

        param.addProperties(PARAM_LEVEL, StringParameter.create()
                .setTitle("Permission Level")
                .setDescription("Required for 'set': BASIC, ADVANCED or ADMIN."), false);

        param.addProperties(PARAM_DESCRIPTION, StringParameter.create()
                .setTitle("Description")
                .setDescription("Brief reason for this permission change."), false);

        return param;
    }

    @Override
    public Codec<PermissionResult> codec() {
        return CODEC;
    }

    @Override
    public LLMCallback onCall(String toolId, PermissionResult result, LLMCallback callback) {
        if (callback.getMaid() == null) {
            return callback.addToolResult("Error: Maid is not valid", toolId);
        }

        EntityMaid maid = callback.getMaid();
        LivingEntity ownerEntity = maid.getOwner();
        if (!(ownerEntity instanceof ServerPlayer owner)) {
            return callback.addToolResult("Error: Owner is not a valid player", toolId);
        }

        String action = result.action() == null ? "" : result.action().strip().toLowerCase(Locale.ROOT);
        String description = result.description() == null ? "" : result.description();
        String targetName = result.player() == null || result.player().isBlank()
                ? owner.getName().getString()
                : result.player().strip();

        MinecraftServer server = MaidCommandProcessor.server;
        if (server == null) {
            return callback.addToolResult("Error: Server not available", toolId);
        }
        ServerPlayer target = server.getPlayerList().getPlayerByName(targetName);
        if (target == null) {
            return callback.addToolResult("Player '" + targetName + "' not found or offline", toolId);
        }

        PermissionLevel ownerLevel = PermissionModule.getPlayerPermission(owner);
        MaidCommandProcessor.LOGGER.info(
                "Permission tool: owner={} ({}) action={} target={}",
                owner.getName().getString(), ownerLevel, action, target.getName().getString()
        );

        try {
            return switch (action) {
                case "check" -> {
                    if (target != owner && !PermissionModule.canGrantPermission(owner)) {
                        yield callback.addToolResult(
                                "Permission error: Only ADMIN can inspect another player's permission.", toolId);
                    }
                    yield handleCheck(toolId, target, callback);
                }
                case "grant" -> handleGrant(toolId, owner, target, description, callback);
                case "revoke" -> handleRevoke(toolId, owner, target, description, callback);
                case "set" -> handleSet(toolId, owner, target, result.level(), description, callback);
                default -> callback.addToolResult(
                        "Unknown action: " + action + ". Valid actions: check, grant, revoke, set", toolId);
            };
        } catch (RuntimeException e) {
            String errorMsg = "Error managing permission for '" + targetName + "': " + e.getMessage();
            MaidCommandProcessor.LOGGER.error(errorMsg, e);
            return callback.addToolResult(errorMsg, toolId);
        }
    }

    private LLMCallback handleGrant(
            String toolId,
            ServerPlayer grantor,
            ServerPlayer grantee,
            String description,
            LLMCallback callback) {
        if (!PermissionModule.canGrantPermission(grantor)) {
            return callback.addToolResult(
                    "Permission error: Only SERVER OWNER (ADMIN) can grant permissions.", toolId);
        }

        PermissionLevel currentLevel = PermissionModule.getPlayerPermission(grantee);
        if (currentLevel == PermissionLevel.ADMIN) {
            return callback.addToolResult(
                    "Player '" + grantee.getName().getString() + "' is already at maximum permission level (ADMIN)", toolId);
        }

        PermissionLevel nextLevel = PermissionLevel.values()[currentLevel.getLevel() + 1];
        PermissionModule.setPlayerPermission(grantor, grantee, nextLevel);

        String response = "Successfully granted permission to '" + grantee.getName().getString() + "': "
                + currentLevel.getName() + " → " + nextLevel.getName()
                + (description.isEmpty() ? "" : "\n" + description);
        MaidCommandProcessor.LOGGER.info(response);
        return callback.addToolResult(response, toolId);
    }

    private LLMCallback handleRevoke(
            String toolId,
            ServerPlayer revoker,
            ServerPlayer revokee,
            String description,
            LLMCallback callback) {
        PermissionLevel currentLevel = PermissionModule.getPlayerPermission(revokee);
        String revokeeName = revokee.getName().getString();
        if (currentLevel == PermissionLevel.NONE) {
            return callback.addToolResult("Player '" + revokeeName + "' already has no permission", toolId);
        }

        boolean success = PermissionModule.revokePermission(revoker, revokee);
        if (!success) {
            return callback.addToolResult(
                    "Cannot revoke permission: you cannot revoke yourself; ADMIN can revoke other players; ADVANCED can only revoke BASIC players.", toolId);
        }

        String response = "Successfully revoked permission from '" + revokeeName + "': "
                + currentLevel.getName() + " → NONE"
                + (description.isEmpty() ? "" : "\n" + description);
        MaidCommandProcessor.LOGGER.info(response);
        return callback.addToolResult(response, toolId);
    }

    private LLMCallback handleSet(
            String toolId,
            ServerPlayer operator,
            ServerPlayer target,
            String levelStr,
            String description,
            LLMCallback callback) {
        if (levelStr == null || levelStr.isBlank()) {
            return callback.addToolResult("Please specify a permission level: BASIC, ADVANCED, or ADMIN", toolId);
        }

        PermissionLevel targetLevel;
        try {
            targetLevel = PermissionLevel.valueOf(levelStr.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return callback.addToolResult(
                    "Invalid permission level: '" + levelStr + "'. Valid levels: BASIC, ADVANCED, ADMIN", toolId);
        }
        if (targetLevel == PermissionLevel.NONE) {
            return callback.addToolResult("Use the revoke action to set a player to NONE", toolId);
        }

        String targetName = target.getName().getString();
        PermissionLevel currentLevel = PermissionModule.getPlayerPermission(target);
        boolean success = PermissionModule.setPlayerPermission(operator, target, targetLevel);
        if (!success) {
            String response = "Failed to set permission for '" + targetName + "': operator must be ADMIN and cannot lower their own level.";
            MaidCommandProcessor.LOGGER.warn(response);
            return callback.addToolResult(response, toolId);
        }

        String response = "Successfully set permission for '" + targetName + "': "
                + currentLevel.getName() + " → " + targetLevel.getName()
                + (description.isEmpty() ? "" : "\n" + description);
        MaidCommandProcessor.LOGGER.info(response);
        return callback.addToolResult(response, toolId);
    }

    private LLMCallback handleCheck(String toolId, ServerPlayer target, LLMCallback callback) {
        PermissionLevel level = PermissionModule.getPlayerPermission(target);
        String response = String.format(
                "=== 权限等级 ===\n玩家 '%s' 的当前权限: %s (等级 %d)\n\n权限说明:\n"
                        + "- 无权限 (0): 不能执行女仆指令\n"
                        + "- 初级管理 (1): 天气、时间、传送、击杀、给予\n"
                        + "- 管理员 (2): 初级权限 + 部分管理指令（不含 execute）\n"
                        + "- 服务器之主 (3): 所有已注册指令并管理玩家权限\n",
                target.getName().getString(), level.getName(), level.getLevel()
        );
        MaidCommandProcessor.LOGGER.info(response);
        return callback.addToolResult(response, toolId);
    }

    @Override
    public Component invocationSummaryComponent(PermissionResult result) {
        return Component.literal("Managing permission: " + result.action());
    }
}
