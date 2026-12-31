// --- about start ---
// desc: Tests how a hook may call its command: once, on its own thread, with its own run and
//   before it returns.
// outline: AroundStepsTest, assertMisuse, runOfAnotherCommand, callOnAnotherThread, kernel
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.console.AroundStep;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandBody;
import org.aristonis.diwan.console.CommandKernel;
import org.aristonis.diwan.console.CommandRun;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.exception.DiwanConsoleHookMisuseException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.LeakChecks;
import org.junit.jupiter.api.Test;

class AroundStepsTest {

    private static final String SECRET = "zqxsecret";
    private static final int GUARD_SECONDS = 10;
    private static final String MESSAGE = "diwan.console.HOOK_MISUSE: a hook may run command go"
            + " at most once, on its own thread, with the run it got and before it returns";

    private final AtomicInteger bodies = new AtomicInteger();
    private final AtomicReference<Throwable> refused = new AtomicReference<>();

    @Test
    void aSecondCallIsRefused() {
        CommandKernel kernel = kernel((run, command) -> {
            command.run(run);
            refused.set(assertThrows(
                    DiwanConsoleHookMisuseException.class, () -> command.run(run)));
            return 0;
        });

        assertEquals(0, handle(kernel, "g"));

        assertEquals(1, bodies.get());
        assertMisuse();
    }

    @Test
    void aRetryAfterTheCommandFailedIsRefused() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("go"), run -> {
                    bodies.incrementAndGet();
                    throw new IllegalStateException();
                }))
                .aroundCommand((run, command) -> {
                    try {
                        return command.run(run);
                    } catch (IllegalStateException failed) {
                        refused.set(assertThrows(
                                DiwanConsoleHookMisuseException.class, () -> command.run(run)));
                        return 0;
                    }
                })
                .build();

        assertEquals(0, handle(kernel, "go"));

        assertEquals(1, bodies.get());
        assertMisuse();
    }

    @Test
    void aCallFromAnotherThreadIsRefused() {
        CommandKernel kernel = kernel((run, command) -> {
            callOnAnotherThread(command, run);
            return 0;
        });

        assertEquals(0, handle(kernel, "go"));

        assertEquals(0, bodies.get());
        assertMisuse();
    }

    @Test
    void aCallWithTheRunOfAnotherCommandIsRefused() {
        CommandRun other = runOfAnotherCommand();
        CommandKernel kernel = kernel((run, command) -> {
            refused.set(assertThrows(
                    DiwanConsoleHookMisuseException.class, () -> command.run(other)));
            return 0;
        });

        assertEquals(0, handle(kernel, "g"));

        assertEquals(0, bodies.get());
        assertMisuse();
    }

    @Test
    void aCallAfterTheHookReturnedOrFailedIsRefused() {
        for (boolean isFailing : new boolean[] {false, true}) {
            AtomicReference<CommandBody> kept = new AtomicReference<>();
            AtomicReference<CommandRun> keptRun = new AtomicReference<>();
            CommandKernel kernel = kernel((run, command) -> {
                kept.set(command);
                keptRun.set(run);
                if (isFailing) {
                    throw new IllegalStateException();
                }
                return 0;
            });

            assertEquals(isFailing ? 1 : 0, handle(kernel, "go"));
            refused.set(assertThrows(DiwanConsoleHookMisuseException.class,
                    () -> kept.get().run(keptRun.get())));

            assertEquals(0, bodies.get());
            assertMisuse();
        }
    }

    @Test
    void aCallRefusedForItsThreadOrRunDoesNotCount() {
        CommandRun other = runOfAnotherCommand();
        CommandKernel kernel = kernel((run, command) -> {
            callOnAnotherThread(command, run);
            assertThrows(DiwanConsoleHookMisuseException.class, () -> command.run(other));
            return command.run(run);
        });

        assertEquals(0, handle(kernel, "go"));

        assertEquals(1, bodies.get());
    }

    @Test
    void twoHooksEachCallOnce() {
        AroundStep passing = (run, command) -> command.run(run);
        CommandKernel kernel = kernel(passing, passing);

        assertEquals(0, handle(kernel, "go"));

        assertEquals(1, bodies.get());
    }

    @Test
    void twoRunsAtOnceThroughOneHookBothRun() throws Exception {
        CountDownLatch bothInside = new CountDownLatch(2);
        List<Boolean> met = new CopyOnWriteArrayList<>();
        CommandKernel kernel = kernel((run, command) -> {
            bothInside.countDown();
            met.add(bothInside.await(GUARD_SECONDS, TimeUnit.SECONDS));
            return command.run(run);
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = executor.submit(() -> handle(kernel, "go"));
            Future<Integer> second = executor.submit(() -> handle(kernel, "go"));

            assertEquals(0, first.get(GUARD_SECONDS, TimeUnit.SECONDS));
            assertEquals(0, second.get(GUARD_SECONDS, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }

        assertEquals(Arrays.asList(true, true), met);
        assertEquals(2, bodies.get());
    }

    @Test
    void anInterruptTheHookThrowsStaysSet() {
        CommandKernel kernel = kernel((run, command) -> {
            throw new InterruptedException();
        });

        try {
            assertEquals(1, handle(kernel, "go"));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            // So that no later test inherits the flag.
            Thread.interrupted();
        }
    }

    @Test
    void theMisuseErrorHoldsNoTypedWord() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(Command.of(
                        CommandSpec.of("go").input(Argument.required("token", Values.text())),
                        run -> 0))
                .aroundCommand((run, command) -> {
                    command.run(run);
                    refused.set(assertThrows(
                            DiwanConsoleHookMisuseException.class, () -> command.run(run)));
                    return 0;
                })
                .build();

        assertEquals(0, handle(kernel, "go", SECRET));

        assertMisuse();
        LeakChecks.assertHoldsNowhere(refused.get(), SECRET);
    }

    private void assertMisuse() {
        DiwanConsoleHookMisuseException error =
                (DiwanConsoleHookMisuseException) refused.get();
        assertEquals(DiwanConsoleErrorCode.HOOK_MISUSE, error.errorCode());
        assertEquals("go", error.command());
        assertEquals(MESSAGE, error.getMessage());
        assertEquals(Map.of("command", "go"), error.context());
    }

    private static CommandRun runOfAnotherCommand() {
        AtomicReference<CommandRun> kept = new AtomicReference<>();
        CommandKernel other = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("other"), run -> {
                    kept.set(run);
                    return 0;
                }))
                .build();
        other.call("other", List.of(), sink());
        return kept.get();
    }

    private void callOnAnotherThread(CommandBody command, CommandRun run)
            throws InterruptedException {
        Thread thread = new Thread(() -> {
            try {
                command.run(run);
            } catch (Exception failure) {
                refused.set(failure);
            }
        });
        thread.start();
        thread.join(TimeUnit.SECONDS.toMillis(GUARD_SECONDS));
        assertFalse(thread.isAlive());
    }

    private CommandKernel kernel(AroundStep... steps) {
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("go").alias("g"), run -> {
                    bodies.incrementAndGet();
                    return 0;
                }));
        for (AroundStep step : steps) {
            builder.aroundCommand(step);
        }
        return builder.build();
    }

    private static int handle(CommandKernel kernel, String... words) {
        return kernel.handle(Arrays.asList(words), sink(), sink());
    }

    private static PrintWriter sink() {
        return new PrintWriter(new StringWriter());
    }
}
