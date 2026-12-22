package com.maidcommandprocessor.integration;

import com.github.tartaricacid.touhoulittlemaid.ai.agent.tool.ToolRegister;
import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.ai.ApplyEffectTool;
import com.maidcommandprocessor.ai.BatchCommandTool;
import com.maidcommandprocessor.ai.ItemCheckTool;
import com.maidcommandprocessor.ai.MinecraftCommandTool;
import com.maidcommandprocessor.ai.PermissionTool;

/**
 * Official Touhou Little Maid extension entry point.
 *
 * <p>Touhou Little Maid discovers {@link LittleMaidExtension} classes itself
 * and calls {@link #registerAITool(ToolRegister)} before it freezes the tool
 * registry. Do not write into {@code ToolRegister.getAllTools()} directly:
 * after TLM initializes it is an immutable map and direct writes fail.
 */
@LittleMaidExtension
public class LittleMaidAiExtension implements ILittleMaid {

    @Override
    public void registerAITool(ToolRegister register) {
        register.register(new MinecraftCommandTool());
        register.register(new BatchCommandTool());
        register.register(new PermissionTool());
        register.register(new ItemCheckTool());
        register.register(new ApplyEffectTool());
        MaidCommandProcessor.LOGGER.info("Registered 5 maid AI command tools through the Little Maid extension API");
    }
}
