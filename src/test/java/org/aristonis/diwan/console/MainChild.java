// --- about start ---
// desc: The program of the second JVM for the tests of the one line in main: named scenarios,
//   each with its own small kernel.
// outline: MainChild, main, BlockingTerminal
// --- about end ---
package org.aristonis.diwan.console;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.aristonis.diwan.console.config.ConsoleConfigFile;
import org.aristonis.diwan.console.internal.config.MapConfigSource;
import org.aristonis.diwan.console.terminal.Reply;
import org.aristonis.diwan.console.terminal.Terminal;
import org.aristonis.diwan.contracts.config.ConfigValues;

/**
 * The program of the second JVM. The first argument names the scenario. A scenario prints
 * {@value #READY} only once it is in the state its test is about.
 */
public final class MainChild {

    static final String READY = "READY";
    static final String END_STEP_DONE = "end step done";
    static final String HOOK_ENTERED = "hook entered";
    static final String HOOK_CLEANUP = "hook cleanup";
    static final String ARABIC_RESULT = "مرحبا";
    static final String ARABIC_WARNING = "تحذير";

    private static final String[] GO = {"go"};
    private static final Duration GUARD = Duration.ofSeconds(60);
    private static final int ROUND_MILLIS = 10;
    private static final int END_STEP_WORK_MILLIS = 500;
    private static final int NO_STOP_WAIT_SECONDS = 1;
    private static final int NO_ERROR_SEEN_STATUS = 5;

    private MainChild() {
    }

    /**
     * Runs one scenario.
     *
     * @param arguments the name of the scenario
     * @throws InterruptedException if the main thread is interrupted
     */
    public static void main(String[] arguments) throws InterruptedException {
        switch (arguments[0]) {
            case "status":
                exit(run -> 7);
                break;
            case "assertion":
                exit(run -> {
                    throw new AssertionError("broken on purpose");
                });
                break;
            case "assertionWithLiveThread":
                exit(run -> {
                    new Thread(MainChild::blockForEver).start();
                    throw new AssertionError("broken on purpose");
                });
                break;
            case "failingTerminal":
                new Thread(MainChild::blockForEver).start();
                ConsoleMain.exit(kernel(run -> 0), GO, new BlockingTerminal() {
                    @Override
                    public PrintWriter output() {
                        throw new UncheckedIOException(new IOException("gone"));
                    }
                });
                break;
            case "slowEndStep":
                ConsoleMain.exit(builder(run -> 0).atTerminate((words, status) -> {
                    mark(READY);
                    Thread.sleep(END_STEP_WORK_MILLIS);
                    mark(END_STEP_DONE);
                }).build(), GO);
                break;
            case "streams":
                exitWithoutEndStep(run -> {
                    run.output().println("result");
                    run.styled().warn("warning");
                    return 0;
                });
                break;
            case "arabic":
                exitWithoutEndStep(run -> {
                    run.output().println(ARABIC_RESULT);
                    run.styled().warn(ARABIC_WARNING);
                    return 0;
                });
                break;
            case "writers":
                runWithWriters(kernel(run -> {
                    run.styled().warn("warning");
                    return 0;
                }));
                break;
            case "printedLine":
                exitWithoutEndStep(run -> {
                    run.output().println("line");
                    System.in.read();
                    return 0;
                });
                break;
            case "closedReader":
                exitWithoutEndStep(run -> {
                    run.output().println("first");
                    // Waits until the test has closed the reading side.
                    System.in.read();
                    run.output().println("second");
                    return run.output().checkError() ? 0 : NO_ERROR_SEEN_STATUS;
                });
                break;
            case "exit":
                exit(run -> {
                    System.exit(3);
                    return 0;
                });
                break;
            case "exitAfterCheck":
                exit(run -> {
                    run.isStopRequested();
                    System.exit(3);
                    return 0;
                });
                break;
            case "exitAfterStop":
                exit(run -> {
                    run.isStopRequested();
                    mark(READY);
                    awaitStopByAsking(run);
                    System.exit(3);
                    return 0;
                });
                break;
            case "loopWithoutStop":
                exit(run -> {
                    mark(READY);
                    while (true) {
                        Thread.sleep(ROUND_MILLIS);
                    }
                });
                break;
            case "loopWithCheck":
                Runtime.getRuntime().addShutdownHook(new Thread(() -> mark("app hook")));
                exit(run -> {
                    run.isStopRequested();
                    mark(READY);
                    awaitStopByAsking(run);
                    return 0;
                });
                break;
            case "ignoresStop":
                exit(run -> {
                    run.isStopRequested();
                    mark(READY);
                    blockForEver();
                    return 0;
                });
                break;
            case "blockingCleanup":
                exit(run -> {
                    run.onStop(() -> {
                        mark("cleanup");
                        blockForEver();
                    });
                    mark(READY);
                    run.awaitStop(GUARD);
                    return 0;
                });
                break;
            case "aroundWithFinally":
                exitAround((run, command) -> {
                    mark(HOOK_ENTERED);
                    try {
                        return command.run(run);
                    } finally {
                        mark("hook finally");
                    }
                });
                break;
            case "aroundWithCleanup":
                exitAround((run, command) -> {
                    run.onStop(() -> mark(HOOK_CLEANUP));
                    return command.run(run);
                });
                break;
            case "openQuestion":
                ConsoleMain.exit(kernel(run -> {
                    run.onStop(() -> mark("cleanup"));
                    run.ask().confirm("Go on?", false);
                    return 0;
                }), GO, new BlockingTerminal());
                break;
            case "fromCode":
                runFromCodeWhileTheProcessExits(false);
                break;
            case "afterRun":
                runFromCodeWhileTheProcessExits(true);
                break;
            case "ending":
                runWhileTheProcessEnds();
                break;
            default:
                throw new IllegalArgumentException(arguments[0]);
        }
    }

    private static CommandKernel.Builder builder(CommandBody body) {
        // The settings come from the environment variables the test gave to this process.
        Map<String, String> variables = System.getenv().entrySet().stream()
                .filter(entry -> entry.getKey().startsWith("CONSOLE_"))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("go"), body))
                .config(new ConsoleConfigFile(),
                        new MapConfigSource(ConfigValues.copyTree(variables), ""));
    }

    private static CommandKernel kernel(CommandBody body) {
        return builder(body).atTerminate((words, status) -> mark("end " + status)).build();
    }

    private static void exit(CommandBody body) {
        ConsoleMain.exit(kernel(body), GO);
    }

    // The command takes no part in a stop, so only the hook can change what kill does.
    private static void exitAround(AroundStep step) {
        ConsoleMain.exit(builder(run -> {
            mark(READY);
            blockForEver();
            return 0;
        }).aroundCommand(step).atTerminate((words, status) -> mark("end " + status)).build(), GO);
    }

    // For the scenarios whose test reads all of standard output.
    private static void exitWithoutEndStep(CommandBody body) {
        ConsoleMain.exit(builder(body).build(), GO);
    }

    private static void runWithWriters(CommandKernel kernel) {
        kernel.handle(List.of(GO), writer(System.out), writer(System.err));
    }

    private static PrintWriter writer(OutputStream stream) {
        return new PrintWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8), true);
    }

    // Another thread ends the process, so a hook would take the command thread for one to stop.
    private static void runFromCodeWhileTheProcessExits(boolean isAfterEntryRun) {
        CountDownLatch stopped = new CountDownLatch(1);
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("quick"), run -> 0))
                .add(Command.of(CommandSpec.of("go"), run -> {
                    run.onStop(stopped::countDown);
                    new Thread(() -> System.exit(0)).start();
                    run.awaitStop(GUARD);
                    // Stays in the command, so that only the exit can end the process.
                    blockForEver();
                    return 0;
                }))
                .build();
        Runtime.getRuntime().addShutdownHook(new Thread(
                () -> mark("stopped " + await(stopped, NO_STOP_WAIT_SECONDS))));
        if (isAfterEntryRun) {
            mark("status " + ConsoleMain.run(kernel, List.of("quick"), Terminal.system()));
        }
        runWithWriters(kernel);
    }

    // A shutdown hook is where the JVM refuses a further hook.
    private static void runWhileTheProcessEnds() {
        CommandKernel kernel = builder(run -> {
            mark("ran");
            return 0;
        })
                .atBootstrap(() -> mark("start"))
                .atTerminate((words, status) -> mark("end " + status))
                .build();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            mark("status " + ConsoleMain.run(kernel, List.of(GO), Terminal.system()));
            markRefusal("terminal", () -> ConsoleMain.run(kernel, List.of(GO), null));
            markRefusal("word", () -> ConsoleMain.run(
                    kernel, Arrays.asList("go", null), Terminal.system()));
        }));
    }

    private static void markRefusal(String what, Runnable call) {
        try {
            call.run();
            mark("accepted " + what);
        } catch (NullPointerException refused) {
            mark("refused " + what);
        }
    }

    private static void awaitStopByAsking(CommandRun run) throws InterruptedException {
        while (!run.isStopRequested()) {
            Thread.sleep(ROUND_MILLIS);
        }
    }

    // Flushed, because a process that is halted loses what is still buffered.
    private static void mark(String text) {
        System.out.println(text);
        System.out.flush();
    }

    private static boolean await(CountDownLatch latch, int seconds) {
        try {
            return latch.await(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static void blockForEver() {
        try {
            new CountDownLatch(1).await();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    // A terminal whose read never returns, as a person who types nothing.
    private static class BlockingTerminal implements Terminal {

        private final PrintWriter output = writer(System.out);
        private final PrintWriter errors = writer(System.err);

        @Override
        public PrintWriter output() {
            return output;
        }

        @Override
        public PrintWriter errors() {
            return errors;
        }

        @Override
        public boolean isColorOutput() {
            return false;
        }

        @Override
        public boolean isColorErrors() {
            return false;
        }

        @Override
        public boolean isInteractive() {
            return true;
        }

        @Override
        public Reply<String> readLine(String prompt) {
            mark(READY);
            blockForEver();
            return Reply.end();
        }

        @Override
        public Reply<char[]> readHidden(String prompt) {
            return Reply.end();
        }
    }
}
