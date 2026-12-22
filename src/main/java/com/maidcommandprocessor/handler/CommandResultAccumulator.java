package com.maidcommandprocessor.handler;

/**
 * Aggregates one or more Minecraft command result callbacks. Forked commands
 * such as {@code execute as @a run ...} can report once per branch, so the
 * overall command succeeds only when every reported branch succeeded.
 */
public final class CommandResultAccumulator {

    private int callbackCount;
    private boolean anyFailure;
    private int lastResult;

    public void record(boolean success, int result) {
        callbackCount++;
        anyFailure |= !success;
        lastResult = result;
    }

    public boolean hasResult() {
        return callbackCount > 0;
    }

    public boolean succeeded() {
        return callbackCount > 0 && !anyFailure;
    }

    public int lastResult() {
        return lastResult;
    }
}
