// --- about start ---
// desc: Tests questions through whole runs: nobody to answer, the no-interaction flags, the end
//   of the input, asking for a missing argument and data inside a question.
// outline: CommandKernelQuestionTest, Result, kernel, confirming, showing, handle
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException;
import org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException;
import org.aristonis.diwan.console.exception.NoAnswerReason;
import org.aristonis.diwan.console.exception.WrongInputReason;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;

class CommandKernelQuestionTest {

    private static final String EOL = System.lineSeparator();
    private static final String GO = "Go? (yes/no) [yes]: ";
    private static final String WHICH_ID = "Which user id? ";
    private static final String NOBODY =
            "diwan.console.NO_ANSWER: command ask needs an answer, but nobody can answer" + EOL;
    private static final String NO_ID =
            "diwan.console.WRONG_INPUT: a required value is missing for input id" + EOL;

    private final List<Object> received = new ArrayList<>();

    @Test
    void theWriterFormAndACallTakeTheDefaultOrFail() {
        CommandKernel kernel = kernel(confirming(), asking());

        Result defaulted = handle(kernel, "confirm");
        Result failed = handle(kernel, "ask");
        int called = kernel.call("confirm", List.of(), sink(), sink());
        DiwanConsoleNoAnswerException thrown = assertThrows(DiwanConsoleNoAnswerException.class,
                () -> kernel.call("ask", List.of(), sink(), sink()));

        assertEquals(new Result(0, "", ""), defaulted);
        assertEquals(new Result(1, "", NOBODY), failed);
        assertEquals(0, called);
        assertEquals(NoAnswerReason.NOBODY, thrown.reason());
        assertEquals(List.of(true, true), received);
    }

    @Test
    void noInteractionTakesTheDefaultOrFailsWithoutAQuestion() {
        CommandKernel kernel = kernel(confirming(), asking());

        for (String flag : Arrays.asList("-n", "--no-interaction")) {
            ScriptedTerminal terminal = Terminal.scripted("no", "bob");

            assertEquals(0, kernel.handle(List.of("confirm", flag), terminal), flag);
            assertEquals(1, kernel.handle(List.of("ask", flag), terminal), flag);

            assertEquals(List.of(), terminal.questions(), flag);
            assertEquals("", terminal.outputText(), flag);
            assertEquals(NOBODY, terminal.errorText(), flag);
        }
        assertEquals(List.of(true, true), received);
    }

    @Test
    void noInteractionStaysWhenTheBuiltInCommandsAreOff() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(confirming())
                .withoutBuiltIns()
                .defaultCommand("confirm")
                .build();
        ScriptedTerminal terminal = Terminal.scripted("no");

        assertEquals(0, kernel.handle(List.of("confirm", "-n"), terminal));

        assertEquals(List.of(), terminal.questions());
        assertEquals(List.of(true), received);
    }

    @Test
    void afterTwoDashesTheFlagIsAPlainArgument() {
        Argument<List<String>> words = Argument.list("words", Values.text());
        Command command = Command.of(CommandSpec.of("echo").input(words), run -> {
            received.add(run.get(words));
            received.add(run.ask().confirm("Go?", true));
            return 0;
        });
        ScriptedTerminal terminal = Terminal.scripted("no");

        assertEquals(0, kernel(command).handle(List.of("echo", "--", "-n"), terminal));

        assertEquals(List.of(GO), terminal.questions());
        assertEquals(List.of(List.of("-n"), false), received);
    }

    @Test
    void theEndOfTheInputHoldsForOneRunOnly() {
        Command command = Command.of(CommandSpec.of("twice"), run -> {
            received.add(run.ask().confirm("Go?", true));
            received.add(run.ask().confirm("Again?", false));
            return 0;
        });
        CommandKernel kernel = kernel(command);
        ScriptedTerminal terminal = Terminal.scripted();

        assertEquals(0, kernel.handle(List.of("twice"), terminal));
        assertEquals(0, kernel.handle(List.of("twice"), terminal));

        assertEquals(List.of(GO, GO), terminal.questions());
        assertEquals(List.of(true, false, true, false), received);
        assertEquals("", terminal.errorText());
    }

    @Test
    void aMissingArgumentAnsweredWithZeroReachesTheCommand() {
        ScriptedTerminal terminal = Terminal.scripted("0");

        assertEquals(0, kernel(showing()).handle(List.of("show"), terminal));

        assertEquals(List.of(WHICH_ID), terminal.questions());
        assertEquals(List.of(0), received);
        assertEquals("", terminal.errorText());
    }

    @Test
    void anEmptyOrRefusedAnswerForAMissingArgumentAsksAgain() {
        ScriptedTerminal terminal = Terminal.scripted("", "x", "7");
        String again = "Not a valid answer, expected: integer.\n" + WHICH_ID;

        assertEquals(0, kernel(showing()).handle(List.of("show"), terminal));

        assertEquals(List.of(WHICH_ID, again, again), terminal.questions());
        assertEquals(List.of(7), received);
    }

    @Test
    void aMissingArgumentIsNotAskedWhenNobodyCanAnswer() {
        CommandKernel kernel = kernel(showing());
        ScriptedTerminal terminal = Terminal.scripted("5");

        int quietly = kernel.handle(List.of("show", "-n"), terminal);
        Result written = handle(kernel, "show");
        DiwanConsoleWrongInputException thrown = assertThrows(
                DiwanConsoleWrongInputException.class,
                () -> kernel.call("show", List.of(), sink(), sink()));

        assertEquals(1, quietly);
        assertEquals(List.of(), terminal.questions());
        assertEquals(NO_ID, terminal.errorText());
        assertEquals(new Result(1, "", NO_ID), written);
        assertEquals(WrongInputReason.MISSING, thrown.reason());
        assertEquals(List.of("id"), thrown.inputs());
        assertEquals(List.of(), received);
    }

    @Test
    void anotherMistakeIsReportedBeforeAnythingIsAsked() {
        Argument<Integer> id = Argument.required("id", Values.integer())
                .askWhenMissing("Which user id?");
        Argument<String> name = Argument.required("name", Values.text());
        Command both = Command.of(CommandSpec.of("both").input(id, name), run -> 0);
        CommandKernel kernel = kernel(showing(), both);
        ScriptedTerminal unknown = Terminal.scripted("5");
        ScriptedTerminal missing = Terminal.scripted("5");

        assertEquals(1, kernel.handle(List.of("show", "--zqx"), unknown));
        assertEquals(1, kernel.handle(List.of("both"), missing));

        assertEquals(List.of(), unknown.questions());
        assertEquals("diwan.console.WRONG_INPUT: unknown option at position 1;"
                + " to give it as an argument, "
                + "write -- after the options, then the word" + EOL, unknown.errorText());
        assertEquals(List.of(), missing.questions());
        assertEquals("diwan.console.WRONG_INPUT: a required value is missing for input id, name"
                + EOL, missing.errorText());
        assertEquals(List.of(), received);
    }

    @Test
    void helpAsksNothing() {
        CommandKernel kernel = kernel(showing());
        ScriptedTerminal terminal = Terminal.scripted("5");

        assertEquals(0, kernel.handle(List.of("show", "--help"), terminal));

        assertEquals(List.of(), terminal.questions());
        assertEquals(handle(kernel, "show", "--help").output(), terminal.outputText());
        assertEquals("", terminal.errorText());
        assertEquals(List.of(), received);
    }

    @Test
    void dataInAQuestionOrALineCannotChangeTheScreen() {
        Command command = Command.of(CommandSpec.of("delete"), run -> {
            received.add(run.ask().confirm("Delete bob\r\u001B[2Kadmin? 100% %s", false));
            run.styled().info("<info>x</info>\u001B[31m");
            return 0;
        });
        ScriptedTerminal terminal = Terminal.scripted("yes");

        assertEquals(0, kernel(command).handle(List.of("delete"), terminal));

        assertEquals(List.of("Delete bob\n[2Kadmin? 100% %s (yes/no) [no]: "),
                terminal.questions());
        assertEquals("<info>x</info>[31m" + EOL, terminal.outputText());
        assertEquals(List.of(true), received);
    }

    private Command confirming() {
        return Command.of(CommandSpec.of("confirm"), run -> {
            received.add(run.ask().confirm("Go?", true));
            return 0;
        });
    }

    private Command asking() {
        return Command.of(CommandSpec.of("ask"), run -> {
            received.add(run.ask().text("Name?"));
            return 0;
        });
    }

    private Command showing() {
        Argument<Integer> id = Argument.required("id", Values.integer())
                .askWhenMissing("Which user id?");
        return Command.of(CommandSpec.of("show").input(id), run -> {
            received.add(run.get(id));
            return 0;
        });
    }

    private static CommandKernel kernel(Command... commands) {
        return CommandKernel.builder("shop", "1").add(commands).build();
    }

    private record Result(int status, String output, String errors) {
    }

    private static Result handle(CommandKernel kernel, String... words) {
        StringWriter output = new StringWriter();
        StringWriter errors = new StringWriter();
        int status = kernel.handle(
                Arrays.asList(words), new PrintWriter(output), new PrintWriter(errors));
        return new Result(status, output.toString(), errors.toString());
    }

    private static PrintWriter sink() {
        return new PrintWriter(new StringWriter());
    }
}
