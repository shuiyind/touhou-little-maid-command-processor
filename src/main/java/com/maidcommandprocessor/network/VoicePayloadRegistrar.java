package com.maidcommandprocessor.network;

import com.maidcommandprocessor.MaidCommandProcessor;
import com.maidcommandprocessor.client.VoiceSpeakClientHandler;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers the {@link VoiceSpeakPayload} channel. The listener is attached
 * to the mod event bus from the {@code MaidCommandProcessor} constructor
 * (RegisterPayloadHandlersEvent is a mod-bus event; the @EventBusSubscriber
 * bus attribute is deprecated for removal in this NeoForge version).
 *
 * <p>Registration happens on both sides (the event fires everywhere): the
 * server needs the channel declaration to send, while only a client can
 * actually handle a clientbound payload. The distribution guard inside the
 * handler keeps the client-only handler class from loading on dedicated
 * servers. {@code PayloadRegistrar} dispatches on the main thread by default,
 * which the client handler requires.
 */
public final class VoicePayloadRegistrar {

    private VoicePayloadRegistrar() {
    }

    public static void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                VoiceSpeakPayload.TYPE,
                VoiceSpeakPayload.STREAM_CODEC,
                (payload, context) -> {
                    if (FMLEnvironment.dist.isClient()) {
                        VoiceSpeakClientHandler.handle(payload, context);
                    }
                });
    }
}
