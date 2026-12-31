// --- about start ---
// desc: Tests the lines and the status that CommandCheck gives for a set of commands.
// outline: CommandCheckTest, spec, command, check, lines, textType, failingType,
//   unlabelledType, sneaky
// --- about end ---
package org.aristonis.diwan.console.internal.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.internal.kernel.CommandRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CommandCheckTest {

    private static final String NO_START = "it does not start with a name of the command";

    private final AtomicInteger runs = new AtomicInteger();
    private final StringWriter written = new StringWriter();

    private static CommandSpec spec(String name) {
        return CommandSpec.of(name).description("Text");
    }

    private Command command(CommandSpec spec) {
        return Command.of(spec, run -> runs.incrementAndGet());
    }

    private int check(Map<String, Command> builtIns, Command... commands) {
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(commands), builtIns);
        PrintWriter output = new PrintWriter(written);
        int status = CommandCheck.print(registry, output);
        output.flush();
        assertEquals(0, runs.get(), "no command body may run");
        return status;
    }

    private int check(Command... commands) {
        return check(Collections.<String, Command>emptyMap(), commands);
    }

    private static String lines(String... lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append(line).append(System.lineSeparator());
        }
        return text.toString();
    }

    private static ValueType<String> textType(ValueType.Reader<String> reader,
            Runnable onWords) {
        return new ValueType<String>() {
            @Override
            public String label() {
                return "text";
            }

            @Override
            public String read(String text) throws Exception {
                return reader.read(text);
            }

            @Override
            public List<String> words() {
                onWords.run();
                return new ArrayList<>();
            }
        };
    }

    // The words are asked for only after a refusal, and only an unchecked failure is caught
    // around that, so a checked one reaches the check.
    private static ValueType<String> failingType(Throwable failure) {
        return textType(text -> {
            throw new IllegalArgumentException("secret " + text);
        }, () -> CommandCheckTest.<RuntimeException, Object>sneaky(failure));
    }

    private static ValueType<String> unlabelledType(Throwable failure) {
        return new ValueType<String>() {
            @Override
            public String label() {
                return CommandCheckTest.<RuntimeException, String>sneaky(failure);
            }

            @Override
            public String read(String text) {
                throw new IllegalArgumentException("secret " + text);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable, T> T sneaky(Throwable failure) throws E {
        throw (E) failure;
    }

    @Test
    void aClashAndAWrongExampleAreErrorsAndGiveStatusOne() {
        Command seed = command(CommandSpec.of("db:seed").description("Fill the database"));
        Command load = command(CommandSpec.of("data:load").description("Load sample data")
                .alias("db:seed"));
        Command prune = command(spec("users:prune")
                .input(Option.value("days", textType(text -> text, () -> { }), "30")
                        .description("Age"))
                .example("users:prune --day=60"));

        int status = check(seed, load, prune);

        assertEquals(1, status);
        assertEquals(lines(
                "ERROR  name \"db:seed\" is claimed by 2 commands:",
                "         db:seed            Fill the database",
                "         data:load (alias)  Load sample data",
                "ERROR  users:prune: example \"users:prune --day=60\" does not work: "
                        + "unknown option at position 1; to give it as an argument, write -- "
                        + "after the options, then the word",
                "2 errors in 3 commands."), written.toString());
    }

    @Test
    void severalClashesComeInTheOrderTheirNamesWereFirstClaimed() {
        Map<String, Command> builtIns = Collections.singletonMap(
                "list", command(CommandSpec.of("list").description("Built in")));
        Command zeta = command(CommandSpec.of("zeta").description("First"));
        Command load = command(CommandSpec.of("data:load").description("Second").alias("zeta"));
        Command alpha = command(CommandSpec.of("alpha").description("Third"));
        Command beta = command(CommandSpec.of("beta").description("Fourth").alias("alpha"));
        Command third = command(CommandSpec.of("third").description("Fifth").alias("zeta"));
        Command list = command(CommandSpec.of("list").description("Own list"));

        int status = check(builtIns, zeta, load, alpha, beta, third, list);

        assertEquals(1, status);
        assertEquals(lines(
                "ERROR  name \"list\" is claimed by 2 commands:",
                "         list  Built in",
                "         list  Own list",
                "ERROR  name \"zeta\" is claimed by 3 commands:",
                "         zeta               First",
                "         data:load (alias)  Second",
                "         third (alias)      Fifth",
                "ERROR  name \"alpha\" is claimed by 2 commands:",
                "         alpha         Third",
                "         beta (alias)  Fourth",
                "3 errors in 6 commands."), written.toString());
    }

    @Test
    void aMissingDescriptionIsOneNoteAndGivesStatusZero() {
        int status = check(command(CommandSpec.of("cache:clear")));

        assertEquals(0, status);
        assertEquals(lines(
                "NOTE   cache:clear: no description",
                "1 note in 1 command."), written.toString());
    }

    @Test
    void cleanCommandsGiveTheCountOfCommands() {
        int status = check(command(spec("cache:clear")), command(spec("cache:warm")));

        assertEquals(0, status);
        assertEquals(lines("No problems in 2 commands."), written.toString());
    }

    @Test
    void problemsComeInTheOrderOfTheCommandsWithTheCaseNotesLast() {
        Command prune = command(CommandSpec.of("users:prune")
                .input(Argument.required("who", textType(text -> text, () -> { })),
                        Option.flag("force"))
                .example("prune"));
        Command upper = command(spec("Migrate"));
        Command lower = command(spec("migrate").alias("MIGRATE"));

        int status = check(prune, upper, lower);

        assertEquals(1, status);
        assertEquals(lines(
                "ERROR  users:prune: example \"prune\" does not work: " + NO_START,
                "NOTE   users:prune: no description",
                "NOTE   users:prune: input who has no description",
                "NOTE   users:prune: input force has no description",
                "NOTE   names MIGRATE, Migrate and migrate differ only in letter case",
                "1 error, 4 notes in 3 commands."), written.toString());
    }

    @Test
    void anExampleMayLeaveOutAnArgumentThatCanBeAskedFor() {
        Command prune = command(spec("users:prune")
                .input(Argument.required("who", textType(text -> text, () -> { }))
                        .description("Name")
                        .askWhenMissing("Who?"))
                .example("users:prune"));

        assertEquals(0, check(prune));
        assertEquals(lines("No problems in 1 command."), written.toString());
    }

    @Test
    void anExampleThatLeavesOutAnotherRequiredArgumentIsStillAnError() {
        Command prune = command(spec("users:prune")
                .input(Argument.required("who", textType(text -> text, () -> { }))
                                .description("Name")
                                .askWhenMissing("Who?"),
                        Argument.required("why", textType(text -> text, () -> { }))
                                .description("Reason"))
                .example("users:prune"));

        assertEquals(1, check(prune));
        assertTrue(written.toString().startsWith(
                "ERROR  users:prune: example \"users:prune\" does not work: "
                        + "a required value is missing for "), written.toString());
        assertTrue(written.toString().contains("who"), written.toString());
        assertTrue(written.toString().contains("why"), written.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "users:prune bob",
        "  prune   bob  ",
        "prune -v bob",
        "prune --help --nope",
        "prune -h",
        "prune --version --nope",
        "prune -V",
        "other \"bob\"",
        "other 'bob'",
    })
    void aWorkingOrQuotedExampleIsNotReported(String example) {
        Command prune = command(spec("users:prune").alias("prune")
                .input(Argument.required("who", textType(text -> text, () -> { }))
                        .description("Name"))
                .example(example));

        assertEquals(0, check(prune));
        assertEquals(lines("No problems in 1 command."), written.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "Prune", "prune\tbob"})
    void anExampleMustStartWithANameOfTheCommand(String example) {
        Command prune = command(spec("prune").example(example));

        assertEquals(1, check(prune, command(spec("other"))));
        assertEquals(lines(
                "ERROR  prune: example \"" + example + "\" does not work: " + NO_START,
                "1 error in 2 commands."), written.toString());
    }

    @Test
    void aBuiltInIsCheckedUnderTheNamesTheRegistryKnows() {
        Command help = command(CommandSpec.of("help").example("--help"));
        Map<String, Command> builtIns = new LinkedHashMap<>();
        builtIns.put("help", help);
        builtIns.put("--help", help);

        assertEquals(0, check(builtIns));
        assertEquals(lines(
                "NOTE   help: no description",
                "1 note in 0 commands."), written.toString());
    }

    @Test
    void aContestedNameStillStartsAnExample() {
        Command first = command(spec("db:seed").example("db:seed"));
        Command second = command(CommandSpec.of("data:load").alias("db:seed"));

        check(first, second);

        assertEquals(lines(
                "ERROR  name \"db:seed\" is claimed by 2 commands:",
                "         db:seed            Text",
                "         data:load (alias)",
                "NOTE   data:load: no description",
                "1 error, 1 note in 2 commands."), written.toString());
    }

    @Test
    void lineBreaksInTextsOfTheDeveloperBecomeSpaces() {
        Command first = command(CommandSpec.of("a").description("One\r\ntwo\nthree\u2028four"));
        Command second = command(spec("b").alias("a").example("b\nx"));

        check(first, second);

        assertEquals(lines(
                "ERROR  name \"a\" is claimed by 2 commands:",
                "         a          One two three four",
                "         b (alias)  Text",
                "ERROR  b: example \"b x\" does not work: " + NO_START,
                "2 errors in 2 commands."), written.toString());
    }

    @Test
    void everyKindOfLineBreakInAClashOrAnExampleBecomesOneSpace() {
        Command first = command(CommandSpec.of("a")
                .description("One\u2028two\u2029three\u0085four\u000Bfive\fsix\rseven"));
        Command second = command(spec("b").alias("a").example("b\u2028x"));

        check(first, second);

        assertEquals(lines(
                "ERROR  name \"a\" is claimed by 2 commands:",
                "         a          One two three four five six seven",
                "         b (alias)  Text",
                "ERROR  b: example \"b x\" does not work: " + NO_START,
                "2 errors in 2 commands."), written.toString());
    }

    @Test
    void aRefusedValueIsReportedWithoutTheTextOfTheFailure() {
        Command prune = command(spec("prune")
                .input(Argument.required("who", textType(text -> {
                    throw new IllegalArgumentException("secret " + text);
                }, () -> { })).description("Name"))
                .example("prune bob"));

        check(prune);

        assertEquals(lines(
                "ERROR  prune: example \"prune bob\" does not work: "
                        + "input who does not accept the value at position 1; expected: text",
                "1 error in 1 command."), written.toString());
    }

    @Test
    void anUndeclaredFailureOfAValueTypeIsNamedWithoutItsMessage() {
        Command prune = command(spec("prune")
                .input(Argument.required("who", failingType(new Exception("secret")))
                        .description("Name"))
                .example("prune bob"));

        assertEquals(1, check(prune));
        assertEquals(lines(
                "ERROR  prune: example \"prune bob\" does not work: a value type failed",
                "1 error in 1 command."), written.toString());
    }

    @Test
    void anInterruptOfAValueTypeSetsTheFlagAgain() {
        Command prune = command(spec("prune")
                .input(Argument.required("who", failingType(new InterruptedException()))
                        .description("Name"))
                .example("prune bob"));

        int status = check(prune);
        boolean interrupted = Thread.interrupted();

        assertEquals(1, status);
        assertTrue(interrupted);
    }

    @Test
    void anErrorOfAValueTypePasses() {
        AssertionError error = new AssertionError("broken");
        Command prune = command(spec("prune")
                .input(Argument.required("who", failingType(error)).description("Name"))
                .example("prune bob"));

        assertSame(error, assertThrows(AssertionError.class, () -> check(prune)));
    }

    @Test
    void aLabelThatFailsIsLeftOutWithoutTheTextOfTheFailure() {
        Command prune = command(spec("prune")
                .input(Argument.required(
                                "who", unlabelledType(new IllegalStateException("secret")))
                        .description("Name"))
                .example("prune bob"));

        assertEquals(1, check(prune));
        assertEquals(lines(
                "ERROR  prune: example \"prune bob\" does not work: "
                        + "input who does not accept the value at position 1",
                "1 error in 1 command."), written.toString());
    }

    @Test
    void anErrorOfALabelPasses() {
        AssertionError error = new AssertionError("broken");
        Command prune = command(spec("prune")
                .input(Argument.required("who", unlabelledType(error)).description("Name"))
                .example("prune bob"));

        assertSame(error, assertThrows(AssertionError.class, () -> check(prune)));
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void letterCaseIsComparedWithoutTheDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            check(command(spec("INFO")), command(spec("info")));

            assertEquals(lines(
                    "NOTE   names INFO and info differ only in letter case",
                    "1 note in 2 commands."), written.toString());
        } finally {
            Locale.setDefault(previous);
        }
    }
}
