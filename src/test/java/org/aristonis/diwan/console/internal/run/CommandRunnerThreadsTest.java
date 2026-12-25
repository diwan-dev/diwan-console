// --- about start ---
// desc: Tests that two runs of one command that overlap keep their own values and share a
//   default.
// outline: CommandRunnerThreadsTest, meet
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReferenceArray;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.junit.jupiter.api.Test;

class CommandRunnerThreadsTest {

    private static final int TIMEOUT_SECONDS = 10;

    @Test
    void overlappingRunsKeepTheirOwnValues() throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        ValueType<Integer> meeting = Values.of("number", text -> {
            meet(barrier);
            return Integer.valueOf(text);
        });
        Argument<Integer> days = Argument.required("days", meeting);
        StringBuilder fallback = new StringBuilder("nightly");
        Option<StringBuilder> label = Option.value(
                "label", Values.of("label", text -> new StringBuilder(text)), fallback);
        AtomicReferenceArray<StringBuilder> labels = new AtomicReferenceArray<>(2);
        Command command = Command.of(CommandSpec.of("report").input(days, label), run -> {
            meet(barrier);
            int number = run.get(days);
            labels.set(number - 1, run.get(label));
            return number;
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first =
                    executor.submit(() -> CommandRunner.run(command, Arrays.asList("1")));
            Future<Integer> second =
                    executor.submit(() -> CommandRunner.run(command, Arrays.asList("2")));

            assertEquals(Integer.valueOf(1), first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertEquals(Integer.valueOf(2), second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertSame(fallback, labels.get(0));
            assertSame(fallback, labels.get(1));
        } finally {
            executor.shutdownNow();
        }
    }

    private static void meet(CyclicBarrier barrier)
            throws InterruptedException, BrokenBarrierException, TimeoutException {
        barrier.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}
