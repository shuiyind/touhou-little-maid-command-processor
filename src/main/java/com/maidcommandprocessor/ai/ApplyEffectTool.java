package com.maidcommandprocessor.ai;

import com.github.tartaricacid.touhoulittlemaid.ai.agent.tool.ITool;
import com.github.tartaricacid.touhoulittlemaid.ai.manager.entity.LLMCallback;
import com.github.tartaricacid.touhoulittlemaid.ai.service.function.schema.parameter.BoolParameter;
import com.github.tartaricacid.touhoulittlemaid.ai.service.function.schema.parameter.IntegerParameter;
import com.github.tartaricacid.touhoulittlemaid.ai.service.function.schema.parameter.ObjectParameter;
import com.github.tartaricacid.touhoulittlemaid.ai.service.function.schema.parameter.Parameter;
import com.github.tartaricacid.touhoulittlemaid.ai.service.function.schema.parameter.StringParameter;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.handler.CommandExecutorModule;
import com.maidcommandprocessor.handler.CommandExecutorModule.CommandExecutionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public class ApplyEffectTool implements ITool<ApplyEffectTool.ApplyEffectResult> {
    
    public static final String TOOL_ID = "apply_effect";
    private static final String TOOL_DESC = "Apply status effects (buffs/debuffs) to players or entities. Supports adding speed, strength, slowness, weakness, and other Minecraft effects.";
    
    public static final String PARAM_TARGET = "target";
    public static final String PARAM_EFFECT_TYPE = "effect_type";
    public static final String PARAM_DURATION = "duration";
    public static final String PARAM_AMPLIFIER = "amplifier";
    public static final String PARAM_SHOW_PARTICLES = "show_particles";
    public static final String PARAM_DESCRIPTION = "description";
    
    private static final Codec<ApplyEffectResult> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf(PARAM_TARGET).forGetter(ApplyEffectResult::target),
        Codec.STRING.fieldOf(PARAM_EFFECT_TYPE).forGetter(ApplyEffectResult::effectType),
        Codec.INT.optionalFieldOf(PARAM_DURATION, 60).forGetter(ApplyEffectResult::duration),
        Codec.INT.optionalFieldOf(PARAM_AMPLIFIER, 0).forGetter(ApplyEffectResult::amplifier),
        Codec.BOOL.optionalFieldOf(PARAM_SHOW_PARTICLES, true).forGetter(ApplyEffectResult::showParticles),
        Codec.STRING.optionalFieldOf(PARAM_DESCRIPTION, "").forGetter(ApplyEffectResult::description)
    ).apply(instance, ApplyEffectResult::new));
    
    public record ApplyEffectResult(String target, String effectType, int duration, int amplifier, boolean showParticles, String description) {}
    
    @Override
    public String id() {
        return TOOL_ID;
    }
    
    @Override
    public String summary(EntityMaid maid) {
        return TOOL_DESC;
    }
    
    @Override
    public Parameter parameters(ObjectParameter unused, EntityMaid maid) {
        ObjectParameter param = ObjectParameter.create()
            .setTitle("Apply Status Effect")
            .setDescription("Apply buffs or debuffs to players or entities");
        
        StringParameter targetParam = StringParameter.create()
            .setTitle("Target")
            .setDescription("Target entity: @p (self), @e[type=entity_type] (specific entity), or player name");
        
        param.addProperties(PARAM_TARGET, targetParam, true);
        
        StringParameter effectTypeParam = StringParameter.create()
            .setTitle("Effect Type")
            .setDescription("Effect type: speed, strength, slowness, weakness, regeneration, absorption, night_vision, etc.");
        
        param.addProperties(PARAM_EFFECT_TYPE, effectTypeParam, true);
        
        IntegerParameter durationParam = IntegerParameter.create()
            .setTitle("Duration (real-time seconds)")
            .setDescription("How long the effect lasts in REAL TIME seconds (default: 60 seconds). E.g., 60=1分钟, 3600=1小时, 86400=24小时")
            .setMinimum(1)
            .setMaximum(EffectCommandBuilder.MAX_DURATION_SECONDS);
        
        param.addProperties(PARAM_DURATION, durationParam, false);
        
        IntegerParameter amplifierParam = IntegerParameter.create()
            .setTitle("Amplifier (0-255)")
            .setDescription("Effect strength: 0=I, 1=II, 2=III, etc. (default: 0)")
            .setMinimum(0)
            .setMaximum(255);
        
        param.addProperties(PARAM_AMPLIFIER, amplifierParam, false);
        
        Parameter particlesParam = BoolParameter.create()
            .setTitle("Show Particles")
            .setDescription("Whether to show particle effects (default: true)");
        
        param.addProperties(PARAM_SHOW_PARTICLES, particlesParam, false);
        
        StringParameter descParam = StringParameter.create()
            .setTitle("Description")
            .setDescription("Brief description of why this effect is being applied");
        
        param.addProperties(PARAM_DESCRIPTION, descParam, false);
        
        return param;
    }
    
    @Override
    public Codec<ApplyEffectResult> codec() {
        return CODEC;
    }
    
    @Override
    public LLMCallback onCall(String toolId, ApplyEffectResult result, LLMCallback callback) {
        if (callback.getMaid() == null) {
            return callback.addToolResult("Error: Maid is not valid", toolId);
        }
        
        EntityMaid maid = callback.getMaid();
        LivingEntity ownerEntity = maid.getOwner();
        
        if (!(ownerEntity instanceof ServerPlayer owner)) {
            return callback.addToolResult("Error: Owner is not a valid player", toolId);
        }
        
        MaidCommandProcessor.LOGGER.info("ApplyEffectTool called with target: {}, effect_type: {}, duration: {}, amplifier: {}", 
            result.target(), result.effectType(), result.duration(), result.amplifier());
        
        try {
            // 构建效果命令
            String command = EffectCommandBuilder.build(
                    result.target(), result.effectType(), result.duration(), result.amplifier(), result.showParticles()
            );
            
            MaidCommandProcessor.LOGGER.info("Applying effect: {} to {} with command: {}", 
                result.effectType(), result.target(), command);
            
            // 执行命令
            CommandExecutionResult execution = CommandExecutorModule.executeCommand(
                owner.createCommandSourceStack(),
                command,
                owner,
                maid
            );
            
            if (execution.succeeded()) {
                String response = String.format(
                    "Successfully applied '%s' effect to %s for %d seconds (amplifier: %d)\n%s",
                    result.effectType(),
                    result.target(),
                    result.duration(),
                    result.amplifier(),
                    result.description()
                );
                MaidCommandProcessor.LOGGER.info(response);
                return callback.addToolResult(response, toolId);
            } else {
                String response = String.format(
                    "Failed to apply '%s' effect to %s: %s",
                    result.effectType(),
                    result.target(),
                    execution.message()
                );
                MaidCommandProcessor.LOGGER.warn(response);
                return callback.addToolResult(response, toolId);
            }
        } catch (IllegalArgumentException e) {
            return callback.addToolResult("Invalid effect parameters: " + e.getMessage(), toolId);
        } catch (Exception e) {
            String errorMsg = "Error applying effect: " + e.getMessage();
            MaidCommandProcessor.LOGGER.error(errorMsg, e);
            return callback.addToolResult(errorMsg, toolId);
        }
    }

    @Override
    public Component invocationSummaryComponent(ApplyEffectResult result) {
        return Component.literal("Applying effect: " + result.effectType());
    }
}
