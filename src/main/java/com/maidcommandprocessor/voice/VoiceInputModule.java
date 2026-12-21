package com.maidcommandprocessor.voice;

import com.maidcommandprocessor.MaidCommandProcessor;

/**
 * Voice input (speech-to-text) framework — <b>not implemented</b>.
 *
 * <p>LittleMaid's STT service (Siliconflow-based) is driven entirely from the
 * client-side maid GUI (the record button) and has no programmatic entry
 * point a server-side addon can reuse. Supporting voice input from this mod
 * would require building a microphone-capture UI plus STT service integration
 * on the client, which is out of current scope. This class therefore documents
 * the extension point and keeps {@link #recognizeSpeech(String)} an explicit
 * no-op instead of pretending providers are available (the previous revision
 * registered fake "Windows/Google/Whisper" providers that always reported
 * themselves as available).
 *
 * <p>Planned direction (future work): client-side microphone capture feeding
 * LittleMaid's STTSite, with recognized text entering the maid chat pipeline.
 */
public class VoiceInputModule {

    private static volatile boolean initialized = false;

    public static void initialize() {
        initialized = true;
        MaidCommandProcessor.LOGGER.info(
                "Voice Input Module initialized (speech-to-text not implemented; extension point only)");
    }

    public static boolean isInitialized() {
        return initialized;
    }

    /**
     * Returns {@code null}: speech recognition is not implemented. See the
     * class javadoc for the planned direction.
     *
     * @param format requested audio format (currently ignored)
     */
    public static String recognizeSpeech(String format) {
        MaidCommandProcessor.LOGGER.debug(
                "Voice input (STT) is not implemented; ignoring recognition request (format={})", format);
        return null;
    }
}