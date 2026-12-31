// --- about start ---
// desc: Tests what the kernel builder refuses, copies and adds up, and how it checks the default
//   command.
// outline: CommandKernelBuilderTest, counting, handle
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.config.ConsoleConfigFile;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.config.MapConfigSource;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.junit.jupiter.api.Test;

class CommandKernelBuilderTest {

    @Test
    void aMissingNameOrVersionIsRefused() {
        assertThrows(NullPointerException.class, () -> CommandKernel.builder(null, "1"));
        assertThrows(NullPointerException.class, () -> CommandKernel.builder("shop", null));
        for (String blank : Arrays.asList("", " ", "\t\n")) {
            assertThrows(
                    IllegalArgumentException.class, () -> CommandKernel.builder(blank, "1"));
            assertThrows(
                    IllegalArgumentException.class, () -> CommandKernel.builder("shop", blank));
        }
    }

    @Test
    void everyMethodOfTheBuilderRefusesNull() {
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1");
        Command command = counting("a", new AtomicInteger());

        assertThrows(NullPointerException.class, () -> builder.add((Command[]) null));
        assertThrows(NullPointerException.class, () -> builder.add(command, null));
        assertThrows(NullPointerException.class, () -> builder.addAll(null));
        assertThrows(
                NullPointerException.class,
                () -> builder.addAll(Arrays.asList(command, null)));
        assertThrows(NullPointerException.class, () -> builder.defaultCommand(null));
        assertThrows(NullPointerException.class, () -> builder.atBootstrap(null));
        assertThrows(NullPointerException.class, () -> builder.atTerminate(null));
        assertThrows(NullPointerException.class, () -> builder.aroundCommand(null));
        assertThrows(NullPointerException.class, () -> builder.onFailure(null));
        ConfigSource config = new MapConfigSource(Collections.emptyMap(), "");
        assertThrows(NullPointerException.class, () -> builder.config(null));
        assertThrows(NullPointerException.class, () -> builder.config(null, config));
        assertThrows(NullPointerException.class,
                () -> builder.config(new ConsoleConfigFile(), null));
        CommandKernel kernel = builder.withoutBuiltIns()
                .add(counting("b", new AtomicInteger()))
                .defaultCommand("b")
                .build();
        assertEquals(List.of("b"), kernel.commandNames());
    }

    @Test
    void everyMethodReturnsTheSameBuilder() {
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1");

        assertSame(builder, builder.add());
        assertSame(builder, builder.addAll(List.of()));
        assertSame(builder, builder.defaultCommand("list"));
        assertSame(builder, builder.atBootstrap(() -> { }));
        assertSame(builder, builder.atTerminate((words, status) -> { }));
        assertSame(builder, builder.aroundCommand((run, command) -> command.run(run)));
        assertSame(builder, builder.onFailure(failure -> { }));
        assertSame(builder, builder.withoutBuiltIns());
        ConfigSource config = new MapConfigSource(Collections.emptyMap(), "");
        assertSame(builder, builder.config(config));
        assertSame(builder, builder.config(new ConsoleConfigFile(), config));
    }

    @Test
    void commandsAndStepsAddUpInTheOrderGiven() {
        List<String> steps = new ArrayList<>();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .withoutBuiltIns()
                .add(counting("c", new AtomicInteger()))
                .addAll(List.of(counting("a", new AtomicInteger())))
                .add(counting("b", new AtomicInteger()))
                .defaultCommand("a")
                .atBootstrap(() -> steps.add("start1"))
                .atBootstrap(() -> steps.add("start2"))
                .atTerminate((words, status) -> steps.add("end1 " + status))
                .atTerminate((words, status) -> steps.add("end2 " + status))
                .build();

        assertEquals(0, handle(kernel, "b"));
        kernel.terminate(List.of("b"), 0);

        assertEquals(List.of("a", "b", "c"), kernel.commandNames());
        assertEquals(List.of("start1", "start2", "end1 0", "end2 0"), steps);
    }

    @Test
    void theLastDefaultCommandAndReceiverWin() {
        AtomicInteger first = new AtomicInteger();
        AtomicInteger second = new AtomicInteger();
        List<String> received = new ArrayList<>();
        Command failing = Command.of(CommandSpec.of("boom"), run -> {
            throw new IllegalStateException();
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(counting("a", first), counting("b", second), failing)
                .defaultCommand("a")
                .defaultCommand("b")
                .onFailure(failure -> received.add("first"))
                .onFailure(failure -> received.add("second"))
                .build();

        assertEquals(0, handle(kernel));
        assertEquals(1, handle(kernel, "boom"));

        assertEquals(0, first.get());
        assertEquals(1, second.get());
        assertEquals(List.of("second"), received);
    }

    @Test
    void aLaterChangeOfAListOrTheBuilderDoesNotReachABuiltKernel() {
        AtomicInteger first = new AtomicInteger();
        AtomicInteger late = new AtomicInteger();
        AtomicInteger lateStarts = new AtomicInteger();
        AtomicInteger lateEnds = new AtomicInteger();
        List<Throwable> lateReceived = new ArrayList<>();
        Command other = counting("z", late);
        List<Command> listed = new ArrayList<>(List.of(counting("a", first)));
        Command boom = Command.of(CommandSpec.of("boom"), run -> {
            throw new IllegalStateException();
        });
        Command[] array = {boom};
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                .withoutBuiltIns()
                .addAll(listed)
                .add(array)
                .defaultCommand("a");
        listed.set(0, other);
        listed.add(other);
        array[0] = other;
        CommandKernel kernel = builder.build();
        builder.add(other)
                .atBootstrap(lateStarts::incrementAndGet)
                .atTerminate((words, status) -> lateEnds.incrementAndGet())
                .onFailure(lateReceived::add)
                .defaultCommand("z");

        assertEquals(List.of("a", "boom"), kernel.commandNames());
        assertEquals(0, handle(kernel));
        kernel.terminate(List.of(), 0);
        assertEquals(1, handle(kernel, "boom"));

        assertEquals(1, first.get());
        assertEquals(0, late.get());
        assertEquals(0, lateStarts.get());
        assertEquals(0, lateEnds.get());
        assertEquals(List.of(), lateReceived);
    }

    @Test
    void anEndStepCannotChangeTheWordsThatTheNextStepSees() {
        List<Throwable> received = new ArrayList<>();
        List<List<String>> seen = new ArrayList<>();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(counting("a", new AtomicInteger()))
                .atTerminate((words, status) -> addTo(words))
                .atTerminate((words, status) -> seen.add(new ArrayList<>(words)))
                .onFailure(received::add)
                .build();

        assertEquals(0, handle(kernel, "a"));
        kernel.terminate(List.of("a"), 0);

        assertEquals(List.of(List.of("a")), seen);
        assertEquals(1, received.size());
        assertEquals(UnsupportedOperationException.class, received.get(0).getClass());
    }

    @Test
    void oneBuilderBuildsTwoKernelsThatStartOnTheirOwn() {
        AtomicInteger starts = new AtomicInteger();
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                .atBootstrap(starts::incrementAndGet);

        builder.build().bootstrap();
        builder.build().bootstrap();

        assertEquals(2, starts.get());
    }

    @Test
    void aWordAfterTheStartStepsChangedTheListIsNotSeen() {
        List<String> typed = new ArrayList<>(List.of("a", "x"));
        List<List<String>> seen = new ArrayList<>();
        Command command = Command.of(
                CommandSpec.of("a").input(Argument.list("words", Values.text())),
                run -> {
                    seen.add(run.tokens());
                    return 0;
                });
        StartStep change = () -> {
            typed.set(0, "other");
            typed.add("--help");
        };
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                .add(command)
                .atBootstrap(change);

        assertEquals(0, builder.build().handle(typed, sink(), sink()));
        typed.clear();
        typed.addAll(List.of("x"));
        assertEquals(0, builder.build().call("a", typed, sink()));

        assertEquals(List.of(List.of("x"), List.of("x")), seen);
    }

    @Test
    void anEmptyListStaysEmptyWhenAStartStepAddsAWord() {
        List<String> typed = new ArrayList<>();
        AtomicInteger runs = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(counting("a", runs))
                .defaultCommand("a")
                .atBootstrap(() -> typed.add("unknown"))
                .build();

        assertEquals(0, kernel.handle(typed, sink(), sink()));

        assertEquals(1, runs.get());
    }

    @Test
    void aKernelWithoutBuiltInsNeedsADefaultCommand() {
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                .add(counting("a", new AtomicInteger()))
                .withoutBuiltIns();

        DiwanConsoleBadDefinitionException thrown =
                assertThrows(DiwanConsoleBadDefinitionException.class, builder::build);

        assertEquals("", thrown.name());
        assertEquals(BadDefinitionReason.MISSING_DEFAULT_COMMAND, thrown.reason());
    }

    @Test
    void aDefaultNameThatNoCommandHasIsRefused() {
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1").defaultCommand("nope");

        DiwanConsoleBadDefinitionException thrown =
                assertThrows(DiwanConsoleBadDefinitionException.class, builder::build);

        assertEquals("nope", thrown.name());
        assertEquals(BadDefinitionReason.UNKNOWN_DEFAULT_COMMAND, thrown.reason());
    }

    @Test
    void aContestedDefaultBuildsAndFailsWhenItRuns() {
        AtomicInteger runs = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(counting("a", runs), counting("a", runs))
                .defaultCommand("a")
                .build();
        StringWriter errors = new StringWriter();

        int status = kernel.handle(List.of(), sink(), new PrintWriter(errors));

        assertEquals(1, status);
        assertEquals(0, runs.get());
        assertEquals(1, errors.toString().lines().count());
    }

    private static void addTo(List<String> words) {
        words.add("z");
    }

    private static Command counting(String name, AtomicInteger runs) {
        return Command.of(CommandSpec.of(name), run -> {
            runs.incrementAndGet();
            return 0;
        });
    }

    private static int handle(CommandKernel kernel, String... words) {
        return kernel.handle(Arrays.asList(words), sink(), sink());
    }

    private static PrintWriter sink() {
        return new PrintWriter(new StringWriter());
    }
}
