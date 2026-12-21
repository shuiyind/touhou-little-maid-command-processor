package com.maidcommandprocessor;

import com.maidcommandprocessor.ai.MaidToolRegistry;
import com.maidcommandprocessor.config.MaidCommandConfig;
import com.maidcommandprocessor.config.ModRegistryManager;
import com.maidcommandprocessor.handler.CommandExecutorModule;
import com.maidcommandprocessor.handler.PermissionModule;
import com.maidcommandprocessor.feedback.MaidFeedbackSystem;
import com.maidcommandprocessor.integration.LittleMaidIntegration;
import com.maidcommandprocessor.integration.LittleMaidToolRegistry;
import com.maidcommandprocessor.network.VoicePayloadRegistrar;
import com.maidcommandprocessor.registry.CommandRegistry;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

@Mod(MaidCommandProcessor.MOD_ID)
public class MaidCommandProcessor {
    public static final String MOD_ID = "maid_command_processor";
    public static final Logger LOGGER = LogUtils.getLogger();
    
    public static final MaidCommandConfig config = new MaidCommandConfig();
    public static MinecraftServer server;
    
    private static MaidCommandProcessor instance;
    
    public MaidCommandProcessor(IEventBus modEventBus, net.neoforged.fml.ModContainer modContainer) {
        instance = this;
        
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::onConfigLoad);
        modEventBus.addListener(this::onConfigUnload);
        // Voice output payload channel (mod-bus event; registered without the
        // deprecated @EventBusSubscriber bus attribute)
        modEventBus.addListener(VoicePayloadRegistrar::onRegisterPayloadHandlers);
        
        NeoForge.EVENT_BUS.addListener(this::serverAboutToStart);
        NeoForge.EVENT_BUS.register(this);
        
        modContainer.registerConfig(ModConfig.Type.COMMON, config.spec);
        
        // Classes with NeoForge events should be registered to NeoForge.EVENT_BUS
        NeoForge.EVENT_BUS.register(CommandExecutorModule.class);
        NeoForge.EVENT_BUS.register(CommandRegistry.class);
        // MaidFeedbackSystem drains cooldown-deferred feedback on server tick;
        // its queues are cleared on server stop by serverStopped below
        NeoForge.EVENT_BUS.register(MaidFeedbackSystem.class);
        
        // PermissionModule and LittleMaidToolRegistry don't have @SubscribeEvent methods, 
        // so we don't need to register them
        
        LOGGER.info("Maid Command Processor mod loaded successfully");
        LOGGER.info("Module initialization complete");
    }
    
    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            LOGGER.info("Maid Command Processor - Performing common setup");
            CommandExecutorModule.initialize();
            LittleMaidIntegration.checkAndConnect();
            LittleMaidToolRegistry.initialize();
            MaidToolRegistry.registerTools();
            ModRegistryManager.initialize();
        });
    }
    
    @SubscribeEvent
    private void serverAboutToStart(ServerAboutToStartEvent event) {
        server = event.getServer();
        PermissionModule.initialize(server);
        LittleMaidToolRegistry.registerTools();
    }

    @SubscribeEvent
    private void serverStopped(ServerStoppedEvent event) {
        // Symmetric to serverAboutToStart: the event identifies the server
        // that just stopped, so drop the static reference when it matches —
        // no code should observe a dead server instance after shutdown.
        if (server == event.getServer()) {
            server = null;
        }
        // Feedback queues may hold entity/player references; clear them so
        // stale state does not leak across server restarts in one session.
        MaidFeedbackSystem.clearAllFeedbackQueues();
    }

    private void onConfigLoad(ModConfigEvent.Loading event) {
        LOGGER.info("Config loaded for Maid Command Processor");
    }
    
    private void onConfigUnload(ModConfigEvent.Unloading event) {
        LOGGER.info("Config unloaded for Maid Command Processor");
    }
    
    public static MaidCommandProcessor getInstance() {
        return instance;
    }
    
    public MinecraftServer getMinecraftServer() {
        return instance.server;
    }
}
