// --- about start ---
// desc: Tests the stop of a kernel through whole runs: two kernels, later runs, nested commands,
//   a cleanup that fails, an interrupted question and a hook around a command.
// outline: CommandKernelStopTest, await, sink
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.Reply;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class CommandKernelStopTest {

    private static final String EOL = System.lineSeparator();
    private static final String SECRET = "zqxsecret";
    private static final int GUARD_SECONDS = 10;
    private static final Duration GUARD = Duration.ofSeconds(GUARD_SECONDS);
    private static final String INTERRUPTED =
            "diwan.console.NO_ANSWER: the question of command ask was interrupted" + EOL;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final List<Object> events = new CopyOnWriteArrayList<>();

    @AfterEach
    void stopThreads() {
        executor.shutdownNow();
    }

    @Test
    void aStopOfOneKernelLeavesTheCommandOfAnotherWaiting() throws Exception {
        CountDownLatch firstInside = new CountDownLatch(1);
        CountDownLatch secondInside = new CountDownLatch(1);
        CountDownLatch look = new CountDownLatch(1);
        CountDownLatch looked = new CountDownLatch(1);
        Command waits = Command.of(CommandSpec.of("wait"), run -> {
            run.onStop(() -> events.add("first cleanup"));
            firstInside.countDown();
            events.add("first stopped " + run.awaitStop(GUARD));
            return 0;
        });
        Command looks = Command.of(CommandSpec.of("wait"), run -> {
            run.onStop(() -> events.add("second cleanup"));
            secondInside.countDown();
            await(look);
            events.add("second early " + run.isStopRequested());
            looked.countDown();
            events.add("second stopped " + run.awaitStop(GUARD));
            return 0;
        });
        CommandKernel first = CommandKernel.builder("shop", "1").add(waits).build();
        CommandKernel second = CommandKernel.builder("shop", "1").add(looks).build();

        Future<Integer> firstRun =
                executor.submit(() -> first.handle(List.of("wait"), sink(), sink()));
        Future<Integer> secondRun =
                executor.submit(() -> second.handle(List.of("wait"), sink(), sink()));
        await(firstInside);
        await(secondInside);
        first.requestStop();

        assertEquals(0, firstRun.get(GUARD_SECONDS, TimeUnit.SECONDS));
        // Looked at only now: a request marks its runs before it returns.
        look.countDown();
        await(looked);
        assertTrue(events.contains("first cleanup"), events.toString());
        assertTrue(events.contains("first stopped true"), events.toString());
        assertTrue(events.contains("second early false"), events.toString());
        assertEquals(3, events.size(), events.toString());

        second.requestStop();

        assertEquals(0, secondRun.get(GUARD_SECONDS, TimeUnit.SECONDS));
        assertTrue(events.contains("second cleanup"), events.toString());
        assertTrue(events.contains("second stopped true"), events.toString());
        assertEquals(5, events.size(), events.toString());
    }

    @Test
    void aLaterRunSeesTheStopAtOnce() {
        Command command = Command.of(CommandSpec.of("look"), run -> {
            events.add(run.isStopRequested());
            events.add(run.awaitStop(Duration.ofSeconds(Long.MAX_VALUE)));
            run.onStop(() -> events.add("at once"));
            return 0;
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(command).build();

        kernel.requestStop();

        assertEquals(0, kernel.handle(List.of("look"), sink(), sink()));
        assertEquals(0, kernel.call("look", List.of(), sink(), sink()));
        assertEquals(0, kernel.handle(
                List.of("look"), new CommandKernelTerminalTest.FakeTerminal(false)));
        assertEquals(List.of(true, true, "at once", true, true, "at once",
                true, true, "at once"), events);
    }

    @Test
    void aStopDuringACalledCommandReachesBothAndCleansUpOnce() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        Command ended = Command.of(CommandSpec.of("ended"), run -> {
            run.onStop(() -> events.add("ended"));
            return 0;
        });
        Command inner = Command.of(CommandSpec.of("inner"), run -> {
            run.onStop(() -> events.add("inner"));
            inside.countDown();
            return run.awaitStop(GUARD) ? 0 : 1;
        });
        Command outer = Command.of(CommandSpec.of("outer"), run -> {
            run.onStop(() -> events.add("outer"));
            run.call("ended");
            int status = run.call("inner");
            return run.isStopRequested() ? status : 1;
        });
        CommandKernel kernel =
                CommandKernel.builder("shop", "1").add(ended, inner, outer).build();

        Future<Integer> run =
                executor.submit(() -> kernel.handle(List.of("outer"), sink(), sink()));
        await(inside);
        kernel.requestStop();

        assertEquals(0, run.get(GUARD_SECONDS, TimeUnit.SECONDS));
        assertEquals(List.of("inner", "outer"), events);
    }

    @Test
    void aCleanupThatThrowsReachesTheReceiverAndNoLine() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        IllegalStateException broken = new IllegalStateException(SECRET);
        List<Throwable> received = new CopyOnWriteArrayList<>();
        Command command = Command.of(CommandSpec.of("wait"), run -> {
            run.onStop(() -> events.add("older"));
            run.onStop(() -> {
                throw broken;
            });
            inside.countDown();
            return run.awaitStop(GUARD) ? 0 : 1;
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(command)
                .onFailure(received::add)
                .build();
        StringWriter output = new StringWriter();
        StringWriter errors = new StringWriter();

        Future<Integer> run = executor.submit(() -> kernel.handle(
                List.of("wait"), new PrintWriter(output), new PrintWriter(errors)));
        await(inside);
        kernel.requestStop();

        assertEquals(0, run.get(GUARD_SECONDS, TimeUnit.SECONDS));
        assertEquals(List.of(broken), received);
        assertEquals(List.of("older"), events);
        assertEquals("", output.toString());
        assertEquals("", errors.toString());
    }

    @Test
    void anInterruptedQuestionStopsItsRunAndNotTheNextOne() {
        Command command = Command.of(CommandSpec.of("ask"), run -> {
            events.add(run.isStopRequested());
            run.onStop(() -> events.add("cleanup"));
            events.add(run.ask().confirm("Delete?", true));
            return 0;
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(command).build();
        CommandKernelTerminalTest.FakeTerminal terminal =
                new CommandKernelTerminalTest.FakeTerminal(
                        false, Reply.interrupted(), Reply.answer("no"));

        assertEquals(1, kernel.handle(List.of("ask"), terminal));
        assertEquals(INTERRUPTED, terminal.errorText());
        assertEquals(List.of(false, "cleanup"), events);
        assertEquals(0, kernel.handle(List.of("ask"), terminal));

        assertEquals(List.of(false, "cleanup", false, false), events);
        assertEquals(INTERRUPTED, terminal.errorText());
    }

    @Test
    void aStoppedKernelAsksNothingAndTakesNoDefault() {
        Command command = Command.of(CommandSpec.of("ask"), run -> {
            events.add(run.ask().confirm("Delete?", true));
            return 0;
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(command).build();
        CommandKernelTerminalTest.FakeTerminal terminal =
                new CommandKernelTerminalTest.FakeTerminal(false, Reply.answer("yes"));

        kernel.requestStop();

        assertEquals(1, kernel.handle(List.of("ask"), terminal));
        assertEquals(INTERRUPTED, terminal.errorText());
        assertEquals(List.of(), terminal.prompts);
        assertEquals(List.of(), events);
    }

    @Test
    void theCleanupsOfACommandAndItsHookBothRunTheLaterOneFirst() {
        AtomicReference<CommandKernel> self = new AtomicReference<>();
        self.set(CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("go"), run -> {
                    run.onStop(() -> events.add("body"));
                    self.get().requestStop();
                    return 0;
                }))
                .aroundCommand((run, command) -> {
                    run.onStop(() -> events.add("hook"));
                    return command.run(run);
                })
                .build());

        assertEquals(0, self.get().handle(List.of("go"), sink(), sink()));

        assertEquals(List.of("body", "hook"), events);
    }

    @Test
    void aStopRequestedByTheHookAfterTheCommandRunsItsCleanup() {
        AtomicReference<CommandKernel> self = new AtomicReference<>();
        self.set(CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("go"), run -> 0))
                .aroundCommand((run, command) -> {
                    run.onStop(() -> events.add("hook"));
                    int status = command.run(run);
                    events.add("command done");
                    self.get().requestStop();
                    return status;
                })
                .build());

        assertEquals(0, self.get().handle(List.of("go"), sink(), sink()));

        assertEquals(List.of("command done", "hook"), events);
    }

    @Test
    void onlyAHookThatUsesAStopMethodTakesPartInTheStop() {
        for (boolean isRegistering : new boolean[] {false, true}) {
            CommandKernel kernel = CommandKernel.builder("shop", "1")
                    .add(Command.of(CommandSpec.of("go"), run -> 0))
                    .aroundCommand((run, command) -> {
                        if (isRegistering) {
                            run.onStop(() -> events.add("cleanup"));
                        }
                        return command.run(run);
                    })
                    .build();
            RunStop stop = kernel.stop().newRun();
            try {
                assertEquals(0, kernel.handleStoppable(List.of("go"),
                        new CommandKernelTerminalTest.FakeTerminal(false), stop));

                assertEquals(isRegistering, stop.isTakingPart());
            } finally {
                kernel.stop().release(stop);
            }
        }
        assertEquals(List.of(), events);
    }

    private static void await(CountDownLatch latch) throws InterruptedException {
        assertTrue(latch.await(GUARD_SECONDS, TimeUnit.SECONDS));
    }

    private static PrintWriter sink() {
        return new PrintWriter(new StringWriter());
    }
}
