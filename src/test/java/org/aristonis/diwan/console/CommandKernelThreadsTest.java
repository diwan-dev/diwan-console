// --- about start ---
// desc: Tests one kernel used by many threads at once, and that a finished run keeps no
//   reference to the words or the writers of its caller.
// outline: CommandKernelThreadsTest, awaitWaiting, runAndForget
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.junit.jupiter.api.Test;

class CommandKernelThreadsTest {

    private static final int THREADS = 10;
    private static final int TIMEOUT_SECONDS = 10;
    private static final String EOL = System.lineSeparator();

    @Test
    void tenOverlappingRunsEachSeeOnlyTheirOwnText() throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(THREADS);
        Argument<String> word = Argument.required("word", Values.text());
        Command echo = Command.of(CommandSpec.of("echo").input(word), run -> {
            barrier.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            run.output().println("out " + run.get(word));
            run.errors().println("err " + run.get(word));
            return Integer.parseInt(run.get(word));
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(echo).build();
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);

        try {
            List<Future<List<String>>> runs = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                String own = String.valueOf(i);
                runs.add(executor.submit(() -> {
                    StringWriter output = new StringWriter();
                    StringWriter errors = new StringWriter();
                    int status = kernel.handle(List.of("echo", own),
                            new PrintWriter(output), new PrintWriter(errors));
                    return List.of(
                            String.valueOf(status), output.toString(), errors.toString());
                }));
            }

            for (int i = 0; i < THREADS; i++) {
                assertEquals(
                        List.of(String.valueOf(i), "out " + i + EOL, "err " + i + EOL),
                        runs.get(i).get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void theStartStepRunsOnceAndNoCommandStartsBeforeItEnds() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger starts = new AtomicInteger();
        AtomicBoolean ready = new AtomicBoolean();
        AtomicInteger early = new AtomicInteger();
        AtomicInteger runs = new AtomicInteger();
        Command command = Command.of(CommandSpec.of("x"), run -> {
            if (!ready.get()) {
                early.incrementAndGet();
            }
            runs.incrementAndGet();
            return 0;
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(command)
                .atBootstrap(() -> {
                    starts.incrementAndGet();
                    await(release);
                    ready.set(true);
                })
                .build();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            Thread thread = new Thread(() -> kernel.handle(List.of("x"),
                    new PrintWriter(new StringWriter()), new PrintWriter(new StringWriter())));
            thread.setDaemon(true);
            threads.add(thread);
            thread.start();
        }

        // The thread inside the step waits with a time limit, the others without one.
        awaitWaiting(threads, THREADS - 1);
        release.countDown();
        for (Thread thread : threads) {
            thread.join(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS));
        }

        assertEquals(1, starts.get());
        assertEquals(0, early.get());
        assertEquals(THREADS, runs.get());
    }

    @Test
    void theWordsAndBothWritersAreReleasedAfterARun() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("x"), run -> {
                    run.output().println("done");
                    return run.call("version");
                }))
                .build();

        List<WeakReference<Object>> references = runAndForget(kernel);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        while (references.stream().anyMatch(one -> one.get() != null)
                && System.nanoTime() < deadline) {
            System.gc();
            Thread.yield();
        }

        for (WeakReference<Object> reference : references) {
            assertTrue(reference.get() == null, "still held by the kernel");
        }
        assertEquals(0, kernel.handle(List.of("version"),
                new PrintWriter(new StringWriter()), new PrintWriter(new StringWriter())));
    }

    // Its own method, so that no local variable of the test still holds the objects.
    private static List<WeakReference<Object>> runAndForget(CommandKernel kernel) {
        List<String> words = new ArrayList<>(List.of("x"));
        PrintWriter output = new PrintWriter(new StringWriter());
        PrintWriter errors = new PrintWriter(new StringWriter());
        assertEquals(0, kernel.handle(words, output, errors));
        assertEquals(0, kernel.call("x", new ArrayList<>(), output, errors));
        List<WeakReference<Object>> references = new ArrayList<>();
        references.add(new WeakReference<>(words));
        references.add(new WeakReference<>(output));
        references.add(new WeakReference<>(errors));
        return references;
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        } catch (InterruptedException interrupted) {
            throw new IllegalStateException(interrupted);
        }
    }

    private static void awaitWaiting(List<Thread> threads, int count) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        while (threads.stream().filter(t -> t.getState() == Thread.State.WAITING).count()
                < count) {
            assertTrue(System.nanoTime() < deadline, "the other callers never waited");
            Thread.yield();
        }
    }
}
