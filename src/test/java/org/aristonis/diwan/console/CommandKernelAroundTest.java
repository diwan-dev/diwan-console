// --- about start ---
// desc: Tests the hooks around each command through whole runs: their order, which runs they
//   enclose, what they see and decide, failures and statuses.
// outline: CommandKernelAroundTest, Work, refusedFields, tracing, counting,
//   printing, committing, command, handle
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.console.exception.DiwanConsoleHookMisuseException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.aristonis.diwan.contracts.validation.FieldErrors;
import org.aristonis.diwan.contracts.validation.Failures;
import org.aristonis.diwan.contracts.validation.ValidationError;
import org.aristonis.diwan.contracts.validation.ValidationErrors;
import org.aristonis.diwan.contracts.validation.ValidationRule;
import org.aristonis.diwan.contracts.validation.exception.DiwanContractsValidationFailedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CommandKernelAroundTest {

    private static final String EOL = System.lineSeparator();
    private static final int GUARD_SECONDS = 10;

    private final List<String> events = new ArrayList<>();
    private final AtomicInteger hooked = new AtomicInteger();
    private final AtomicInteger bodies = new AtomicInteger();
    private final List<Throwable> received = new ArrayList<>();
    private final StringWriter output = new StringWriter();
    private final StringWriter errors = new StringWriter();

    private final AroundStep counting = (run, command) -> {
        hooked.incrementAndGet();
        return command.run(run);
    };

    @Test
    void theFirstHookAddedIsTheOuterOneInEveryKindOfRun() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(command("go", run -> {
                    events.add("body");
                    return 0;
                }))
                .defaultCommand("go")
                .aroundCommand(tracing("A"))
                .aroundCommand(tracing("B"))
                .build();
        List<String> expected = Arrays.asList("A in", "B in", "body", "B out", "A out");

        assertEquals(0, handle(kernel, "go"));
        assertEquals(expected, events);

        events.clear();
        assertEquals(0, handle(kernel));
        assertEquals(expected, events);

        events.clear();
        assertEquals(0, kernel.call("go", List.of(), sink()));
        assertEquals(expected, events);
    }

    @Test
    void theHookAndTheCommandReadTheMainNameAlsoForAnAlias() {
        List<String> names = new ArrayList<>();
        Command inner = command("inner", run -> {
            names.add(run.command());
            return 0;
        });
        Command outer = Command.of(CommandSpec.of("outer").alias("o"), run -> {
            names.add(run.command());
            return run.call("inner");
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(outer, inner)
                .aroundCommand((run, command) -> {
                    names.add("hook " + run.command());
                    return command.run(run);
                })
                .build();

        assertEquals(0, handle(kernel, "o"));

        assertEquals(Arrays.asList("hook outer", "outer", "inner"), names);
    }

    @Test
    void aCommandCalledOnTheSameThreadIsNotHooked() {
        AtomicReference<CommandKernel> self = new AtomicReference<>();
        Command outer = command("outer", run -> {
            run.call("inner");
            self.get().call("inner", List.of(), sink());
            return self.get().handle(List.of("inner"), sink(), sink());
        });
        self.set(CommandKernel.builder("shop", "1")
                .add(outer, command("inner", this::body))
                .aroundCommand(counting)
                .build());

        assertEquals(0, handle(self.get(), "outer"));

        assertEquals(3, bodies.get());
        assertEquals(1, hooked.get());
    }

    @Test
    void theHookSeesTheFailureOfAnInnerCommandAsCallGivesIt() {
        IllegalStateException failure = new IllegalStateException();
        List<Throwable> seen = new ArrayList<>();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(command("outer", run -> {
                    try {
                        return run.call("fails");
                    } catch (DiwanException given) {
                        seen.add(given);
                        throw given;
                    }
                }), command("fails", run -> {
                    throw failure;
                }))
                .aroundCommand((run, command) -> {
                    hooked.incrementAndGet();
                    try {
                        return command.run(run);
                    } catch (Exception thrown) {
                        seen.add(thrown);
                        throw thrown;
                    }
                })
                .build();

        assertEquals(1, handle(kernel, "outer"));

        assertEquals(1, hooked.get());
        assertEquals(2, seen.size());
        assertSame(seen.get(0), seen.get(1));
        assertSame(failure, seen.get(1).getCause());
    }

    @Test
    void aCommandTheHookCallsBeforeItsOwnIsNotHooked() {
        AtomicReference<CommandKernel> self = new AtomicReference<>();
        self.set(CommandKernel.builder("shop", "1")
                .add(command("go", run -> {
                    events.add("go body");
                    return 0;
                }), command("other", run -> {
                    events.add("other body");
                    return 0;
                }))
                .aroundCommand((run, command) -> {
                    events.add("hook of " + run);
                    self.get().call("other", List.of(), sink());
                    return command.run(run);
                })
                .build());

        assertEquals(0, handle(self.get(), "go"));

        assertEquals(Arrays.asList("hook of command run go", "other body", "go body"), events);
    }

    @Test
    void anotherThreadAnEndStepAndASecondKernelAreHookedByTheirOwnKernel() throws Exception {
        AtomicReference<CommandKernel> self = new AtomicReference<>();
        CommandKernel second = CommandKernel.builder("shop", "1")
                .add(command("other", this::body))
                .aroundCommand(named("second"))
                .build();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Command go = command("go", run -> {
                executor.submit(() -> self.get().call("other", List.of(), sink()))
                        .get(GUARD_SECONDS, TimeUnit.SECONDS);
                return second.call("other", List.of(), sink());
            });
            self.set(CommandKernel.builder("shop", "1")
                    .add(go, command("other", this::body))
                    .aroundCommand(named("first"))
                    .atTerminate((words, status) ->
                            self.get().call("other", List.of(), sink()))
                    .build());

            assertEquals(0, handle(self.get(), "go"));
            self.get().terminate(List.of("go"), 0);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(Arrays.asList("first command run go", "first command run other",
                "second command run other", "first command run other"), events);
        assertEquals(3, bodies.get());
    }

    @Test
    void noHookRunsForABuiltInAScreenOrARunWithoutACommand() {
        Command needs = Command.of(
                CommandSpec.of("needs").input(Argument.required("id", Values.text())), this::body);
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(command("go", this::body), needs)
                .aroundCommand(counting)
                .build();

        for (String name : Arrays.asList("list", "help", "version", "console:check")) {
            assertEquals(0, handle(kernel, name), name);
        }
        assertEquals(0, handle(kernel, "go", "--help"));
        assertEquals(0, handle(kernel, "go", "--version"));
        assertEquals(1, handle(kernel, "nope"));
        assertEquals(1, handle(kernel, "go", "--nope"));
        assertEquals(1, handle(kernel, "needs"));

        assertEquals(0, hooked.get());
        assertEquals(0, bodies.get());
        assertEquals(0, handle(kernel, "go"));
        assertEquals(1, hooked.get());
        assertEquals(1, bodies.get());
    }

    @Test
    void noHookRunsWhenAStartStepFails() {
        CommandKernel failed = CommandKernel.builder("shop", "1")
                .add(command("go", this::body))
                .atBootstrap(() -> {
                    throw new IllegalStateException();
                })
                .aroundCommand(counting)
                .build();
        CommandKernel healthy = CommandKernel.builder("shop", "1")
                .add(command("go", this::body))
                .aroundCommand(counting)
                .build();

        assertEquals(1, handle(failed, "go"));
        assertEquals(0, hooked.get());
        assertEquals(0, bodies.get());

        assertEquals(0, handle(healthy, "go"));
        assertEquals(1, hooked.get());
    }

    @Test
    void anOwnCommandNamedListIsHookedWithoutBuiltIns() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .withoutBuiltIns()
                .add(command("list", this::body))
                .defaultCommand("list")
                .aroundCommand(counting)
                .build();

        assertEquals(0, handle(kernel));

        assertEquals(1, hooked.get());
        assertEquals(1, bodies.get());
    }

    @Test
    void everyHookGetsTheSameExceptionAndRethrownItIsReportedOnce() {
        for (Exception failure : Arrays.asList(new IOException(), new IllegalStateException())) {
            List<Throwable> seen = new ArrayList<>();
            AroundStep watching = (run, command) -> {
                try {
                    return command.run(run);
                } catch (Exception thrown) {
                    seen.add(thrown);
                    throw thrown;
                }
            };
            CommandKernel kernel = failingWith(command("go", run -> {
                bodies.incrementAndGet();
                throw failure;
            }), watching, watching);
            received.clear();
            errors.getBuffer().setLength(0);

            assertEquals(1, handle(kernel, "go"));

            assertEquals(2, seen.size());
            assertSame(failure, seen.get(0));
            assertSame(failure, seen.get(1));
            assertEquals(failure.getClass().getName() + EOL, errors.toString());
            assertEquals(List.of(failure), received);
        }
        assertEquals(2, bodies.get());
    }

    @Test
    void aFailureTheHookCatchesIsNeitherPrintedNorReported() {
        CommandKernel kernel = failingWith(command("go", run -> {
            bodies.incrementAndGet();
            throw new IllegalStateException();
        }), (run, command) -> {
            try {
                return command.run(run);
            } catch (IllegalStateException caught) {
                return 1;
            }
        });

        assertEquals(1, handle(kernel, "go"));
        assertEquals(1, kernel.call("go", List.of(), sink()));

        assertEquals("", errors.toString());
        assertTrue(received.isEmpty(), received.toString());
        assertEquals(2, bodies.get());
    }

    @Test
    void aHookThatLeavesTheCommandOutDecidesTheStatus() {
        CommandKernel kernel = failingWith(command("go", this::body), (run, command) -> 3);

        assertEquals(3, handle(kernel, "go"));
        assertEquals(3, kernel.call("go", List.of(), sink()));

        assertEquals(0, bodies.get());
    }

    @Test
    void aFailureOfAHookBeforeOrAfterTheCommandIsReportedLikeOneOfACommand() {
        for (boolean isAfter : new boolean[] {false, true}) {
            IllegalStateException failure = new IllegalStateException();
            CommandKernel kernel = failingWith(command("go", this::body), (run, command) -> {
                if (isAfter) {
                    command.run(run);
                }
                throw failure;
            });
            received.clear();
            errors.getBuffer().setLength(0);
            bodies.set(0);

            assertEquals(1, handle(kernel, "go"));

            assertEquals(IllegalStateException.class.getName() + EOL, errors.toString());
            assertEquals(List.of(failure), received);
            assertEquals(isAfter ? 1 : 0, bodies.get());

            DiwanException wrapped = assertThrows(
                    DiwanException.class, () -> kernel.call("go", List.of(), sink()));

            assertSame(failure, wrapped.getCause());
            assertEquals(IllegalStateException.class.getName(),
                    wrapped.context().get("causeType"));
        }
    }

    @Test
    void aCodedFailureOfAHookReachesTheCallerUnchanged() {
        DiwanConsoleHookMisuseException failure = new DiwanConsoleHookMisuseException("mine");
        CommandKernel kernel = failingWith(command("go", this::body), (run, command) -> {
            throw failure;
        });

        assertSame(failure, assertThrows(
                DiwanException.class, () -> kernel.call("go", List.of(), sink())));
        assertEquals(0, bodies.get());
    }

    @Test
    void theNextRunOfTheThreadIsHookedAfterAHookFailed() {
        for (Throwable failure : Arrays.asList(
                new IllegalStateException(), new AssertionError("hook"))) {
            hooked.set(0);
            bodies.set(0);
            CommandKernel kernel = failingWith(command("go", this::body), (run, command) -> {
                if (hooked.incrementAndGet() == 1) {
                    if (failure instanceof Error error) {
                        throw error;
                    }
                    throw (Exception) failure;
                }
                return command.run(run);
            });

            if (failure instanceof Error) {
                assertSame(failure,
                        assertThrows(AssertionError.class, () -> handle(kernel, "go")));
            } else {
                assertEquals(1, handle(kernel, "go"));
            }
            assertEquals(0, handle(kernel, "go"));

            assertEquals(2, hooked.get());
            assertEquals(1, bodies.get());
        }
    }

    @Test
    void anErrorOfTheCommandOrTheHookPassesAfterTheFinallyOfTheHook() {
        for (boolean isFromHook : new boolean[] {false, true}) {
            AssertionError error = new AssertionError("broken");
            AtomicReference<CommandRun> kept = new AtomicReference<>();
            events.clear();
            CommandKernel kernel = failingWith(command("go", run -> {
                if (!isFromHook) {
                    throw error;
                }
                return 0;
            }), (run, command) -> {
                kept.set(run);
                try {
                    command.run(run);
                    if (isFromHook) {
                        throw error;
                    }
                    return 0;
                } finally {
                    events.add("finally");
                }
            });

            assertSame(error,
                    assertThrows(AssertionError.class, () -> handle(kernel, "go")));
            kernel.requestStop();

            assertEquals(List.of("finally"), events);
            assertFalse(kept.get().isStopRequested());
        }
        assertTrue(received.isEmpty(), received.toString());
    }

    @ParameterizedTest
    @ValueSource(ints = {256, -1})
    void aStatusOutOfRangeIsOneForTheNextOneOutside(int status) {
        List<Integer> seenByOuter = new ArrayList<>();
        List<Integer> seenByInner = new ArrayList<>();
        AroundStep outer = (run, command) -> {
            seenByOuter.add(command.run(run));
            return 0;
        };

        CommandKernel fromBody = failingWith(command("go", run -> status), outer,
                (run, command) -> {
                    seenByInner.add(command.run(run));
                    return 0;
                });
        assertEquals(0, handle(fromBody, "go"));
        assertEquals(List.of(1), seenByInner);

        seenByOuter.clear();
        CommandKernel fromInner = failingWith(command("go", this::body), outer,
                (run, command) -> status);
        assertEquals(0, handle(fromInner, "go"));
        assertEquals(List.of(1), seenByOuter);

        CommandKernel fromOuter =
                failingWith(command("go", this::body), (run, command) -> status);
        assertEquals(1, handle(fromOuter, "go"));
        assertEquals(1, fromOuter.call("go", List.of(), sink()));
    }

    @Test
    void refusedInputLeavesTheUnitOfAnInnerHookAndIsPrintedByAnOuterOne() {
        DiwanContractsValidationFailedException refused =
                new DiwanContractsValidationFailedException(refusedFields("email", "age"));
        Work work = new Work();
        CommandKernel kernel = failingWith(command("go", run -> {
            bodies.incrementAndGet();
            throw refused;
        }), printing(), committing(work));

        assertEquals(1, handle(kernel, "go"));

        assertEquals(1, bodies.get());
        assertSame(refused, work.seen);
        assertEquals(1, work.closes);
        assertFalse(work.isCommitted);
        assertEquals("The input was refused:" + EOL
                + "email: refused" + EOL
                + "age: refused" + EOL, errors.toString());
        assertEquals("", output.toString());
        assertTrue(received.isEmpty(), received.toString());
    }

    @Test
    void acceptedInputIsCommittedAndTheUnitClosedOnce() {
        Work work = new Work();
        CommandKernel kernel =
                failingWith(command("go", this::body), printing(), committing(work));

        assertEquals(0, handle(kernel, "go"));

        assertEquals(1, bodies.get());
        assertTrue(work.isCommitted);
        assertEquals(1, work.closes);
        assertEquals("", errors.toString());
    }

    @Test
    void aKernelDoesNotGetAHookAddedToItsBuilderAfterBuild() {
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                .add(command("go", this::body))
                .aroundCommand(tracing("A"));
        CommandKernel kernel = builder.build();
        builder.aroundCommand(tracing("B"));

        assertEquals(0, handle(kernel, "go"));

        assertEquals(Arrays.asList("A in", "A out"), events);
        assertEquals(1, bodies.get());
    }

    @Test
    void aMissingHookIsRefused() {
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1");

        NullPointerException thrown =
                assertThrows(NullPointerException.class, () -> builder.aroundCommand(null));

        assertEquals("step", thrown.getMessage());
    }

    private static final class Work implements AutoCloseable {

        private Throwable seen;
        private boolean isCommitted;
        private int closes;

        <T> T call(Callable<T> body) throws Exception {
            try {
                return body.call();
            } catch (Exception failure) {
                seen = failure;
                throw failure;
            }
        }

        void commit() {
            isCommitted = true;
        }

        @Override
        public void close() {
            closes++;
        }
    }

    // Only toMap is read: the exception keeps a copy of its own.
    private static ValidationErrors refusedFields(String... fields) {
        Map<String, List<ValidationError>> byField = new LinkedHashMap<>();
        for (String field : fields) {
            byField.put(field, List.of(refusal(field)));
        }
        return new ValidationErrors() {
            @Override
            public FieldErrors field(String name) {
                throw new UnsupportedOperationException();
            }

            @Override
            public boolean has(String name) {
                return byField.containsKey(name);
            }

            @Override
            public Set<String> fields() {
                return byField.keySet();
            }

            @Override
            public List<ValidationError> all() {
                throw new UnsupportedOperationException();
            }

            @Override
            public boolean isEmpty() {
                return byField.isEmpty();
            }

            @Override
            public int count() {
                return byField.size();
            }

            @Override
            public Map<String, List<ValidationError>> toMap() {
                return Collections.unmodifiableMap(byField);
            }
        };
    }

    private static ValidationError refusal(String field) {
        ValidationRule rule = new ValidationRule() {
            @Override
            public void validate(String attribute, Object value, Failures fail) {
                throw new UnsupportedOperationException();
            }

            @Override
            public String ruleName() {
                return "required";
            }
        };
        return new ValidationError() {
            @Override
            public String field() {
                return field;
            }

            @Override
            public Object input() {
                return null;
            }

            @Override
            public String message() {
                return "refused";
            }

            @Override
            public ValidationRule rule() {
                return rule;
            }
        };
    }

    private int body(CommandRun run) {
        bodies.incrementAndGet();
        return 0;
    }

    private AroundStep tracing(String name) {
        return (run, command) -> {
            events.add(name + " in");
            try {
                return command.run(run);
            } finally {
                events.add(name + " out");
            }
        };
    }

    private AroundStep named(String kernel) {
        return (run, command) -> {
            events.add(kernel + " " + run);
            return command.run(run);
        };
    }

    /** The hook of the guide that prints the fields of a refused input. */
    private static AroundStep printing() {
        return (run, command) -> {
            try {
                return command.run(run);
            } catch (DiwanContractsValidationFailedException invalid) {
                run.styled().error("The input was refused:");
                for (ValidationError error : invalid.errors().all()) {
                    run.styled().error(error.field() + ": " + error.message());
                }
                return 1;
            }
        };
    }

    /** The hook of the guide that opens what the command works with. */
    private static AroundStep committing(Work opened) {
        return (run, command) -> {
            try (Work work = opened) {
                int status = work.call(() -> command.run(run));
                if (status == 0) {
                    work.commit();
                }
                return status;
            }
        };
    }

    private static Command command(String name, CommandBody body) {
        return Command.of(CommandSpec.of(name), body);
    }

    private CommandKernel failingWith(Command command, AroundStep... steps) {
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                .add(command)
                .onFailure(received::add);
        for (AroundStep step : steps) {
            builder.aroundCommand(step);
        }
        return builder.build();
    }

    private int handle(CommandKernel kernel, String... words) {
        return kernel.handle(
                Arrays.asList(words), new PrintWriter(output), new PrintWriter(errors));
    }

    private static PrintWriter sink() {
        return new PrintWriter(new StringWriter());
    }
}
