package com.maidcommandprocessor.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandResultAccumulatorTest {

    @Test
    void noCallbackIsNeitherSuccessNorFailureResult() {
        CommandResultAccumulator accumulator = new CommandResultAccumulator();
        assertFalse(accumulator.hasResult());
        assertFalse(accumulator.succeeded());
    }

    @Test
    void everyReportedBranchMustSucceed() {
        CommandResultAccumulator accumulator = new CommandResultAccumulator();
        accumulator.record(true, 1);
        accumulator.record(true, -1);
        assertTrue(accumulator.succeeded());
        assertEquals(-1, accumulator.lastResult());

        accumulator.record(false, 0);
        assertTrue(accumulator.hasResult());
        assertFalse(accumulator.succeeded());
    }

    @Test
    void aLaterSuccessCannotMaskAnEarlierFailure() {
        CommandResultAccumulator accumulator = new CommandResultAccumulator();
        accumulator.record(false, 0);
        accumulator.record(true, 1);
        assertFalse(accumulator.succeeded());
    }
}
