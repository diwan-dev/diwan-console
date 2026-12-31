---
name: diwan-console-usage
description: Writes and runs commands with Diwan Console. Use when code touches org.aristonis:diwan-console, such as ConsoleMain.exit in main; CommandKernel and its builder (add, addAll, config, handle, call, requestStop, atBootstrap, atTerminate, aroundCommand, onFailure); Command, CommandSpec, CommandRun (get, output, errors, styled, ask, call, fail); Argument (askWhenMissing), Option, Values; status lines and tables (StyledOutput); questions to the user (Prompt text, secret, confirm, choose, chooseMany, value); stopping on Ctrl+C (onStop, Registration.remove, isStopRequested, awaitStop); tests with Terminal.scripted; settings with ConsoleConfigFile; console:check; or DiwanConsoleException classes and diwan.console error codes.
---

# Diwan Console usage

Full rules, messages and causes of errors are in the docs of
https://github.com/diwan-dev/diwan-docs under `docs/en/console/`: `guides/entry-point.md`,
`guides/commands.md`, `guides/input.md`, `guides/running.md`, `guides/output.md`,
`guides/terminal.md`, `guides/questions.md`, `guides/stopping.md`,
`guides/built-in-commands.md`, `reference/configuration.md`, `errors.md`,
`reference/error-codes.md`.

## Steps

1. Add `org.aristonis:diwan-console:0.1.0`. On the module path, `requires
   org.aristonis.diwan.console;`.
2. Declare each input as a `static final` constant: an `Argument` (typed by its place) or an
   `Option` (typed by its name). Something required is `Argument.required`; add
   `askWhenMissing` to ask a person for it.
3. Build the data with `CommandSpec.of("group:action")`, add texts and working examples, then
   `input(...)`.
4. Join it with the body: `Command.of(spec, run -> { ... return 0; })`. Write data with
   `run.output()`, messages for people with `run.styled()`, ask with `run.ask()`, stop with
   `run.fail("fixed text")`.
5. In a command that runs long, use `run.awaitStop`, `run.isStopRequested` or `run.onStop`.
6. Build one kernel: `CommandKernel.builder(name, version)`, `add` or `addAll`, `build()`.
7. In `main`, write one line: `ConsoleMain.exit(kernel, args);`.
8. Test with `Terminal.scripted`, and assert that `console:check` gives status 0.

## The real API

```java
// org.aristonis.diwan.console
ConsoleMain   static void exit(CommandKernel kernel, String[] arguments)      // ends the process
              static void exit(CommandKernel kernel, String[] arguments, Terminal terminal)
CommandKernel static CommandKernel.Builder builder(String name, String version)
    int handle(List<String> words, Terminal terminal)        // the only form with colour, questions
    int handle(List<String> words, PrintWriter output, PrintWriter errors)   // plain, never asks
    int handle(List<String> words, PrintWriter output)
    int call(String command, List<String> words, PrintWriter output, PrintWriter errors)
    int call(String command, List<String> words, PrintWriter output)         // from code
    void terminate(List<String> words, int status)          // follows handle; ConsoleMain does it
    void requestStop()                                      // for good: the kernel is not reused
    void bootstrap()      List<String> commandNames()
    int maxCallDepth()    Duration stopTimeout()    int questionTries()
Builder       add(Command... commands)   addAll(List<Command> commands)
              config(ConfigFile file, ConfigSource env)     // or config(ConfigSource config)
              defaultCommand(String name)                   // without it: list
              withoutBuiltIns()                             // then defaultCommand is needed
              atBootstrap(StartStep step)                   // void run() throws Exception
              atTerminate(EndStep step)          // void run(List<String>, int) throws Exception
              aroundCommand(AroundStep step)     // hooks nest, the first added outside
              onFailure(Consumer<? super Throwable> receiver)
              CommandKernel build()
Command       static of(CommandSpec spec, CommandBody body)
CommandSpec   static of(String name)
    description(String)  help(String)  example(String)  alias(String)  hidden()
    input(Input<?>... inputs)                               // each returns a new CommandSpec
CommandBody   int run(CommandRun run) throws Exception
AroundStep    int run(CommandRun run, CommandBody command) throws Exception
CommandRun    String command()                   // the main name, also for an alias
              <T> T get(Input<T> input)          List<String> tokens()
              PrintWriter output()               PrintWriter errors()
              StyledOutput styled()              Prompt ask()
              boolean shows(Verbosity level)     // QUIET, NORMAL, VERBOSE, VERY_VERBOSE, DEBUG
              int call(String command, String... words)
              int callSilently(String command, String... words)   // drops text, never asks
              boolean isStopRequested()
              boolean awaitStop(Duration timeout) throws InterruptedException
              Registration onStop(Runnable cleanup)
              fail(String message)                          // always throws
Registration  void remove()                                 // takes back that one cleanup
StyledOutput  info(String)  comment(String)  success(String)        // to output
              warn(String)  error(String)                           // to errors
              table(List<String> headers, List<? extends List<?>> rows)
Prompt        String text(String question)        String text(String question, String default)
              char[] secret(String question)      boolean confirm(String question, boolean default)
              <T> T choose(String question, List<T> choices, Function<? super T, String> label)
              <T> T choose(question, choices, label, T defaultValue)
              <T> List<T> chooseMany(question, choices, label)
              <T> T value(String question, ValueType<T> type)

// org.aristonis.diwan.console.terminal
Terminal      static Terminal system()    static ScriptedTerminal scripted(String... answers)
ScriptedTerminal  List<String> questions()   String outputText()   String errorText()

// org.aristonis.diwan.console.config
ConsoleConfigFile   // public constructor; settings under the top key "console"

// org.aristonis.diwan.console.input
Argument   required(name, type)          Argument<T>       askWhenMissing(String question)
           value(name, type, default)    Argument<T>
           optional(name, type)          Argument<Optional<T>>
           list(name, type)              Argument<List<T>>
Option     flag(name)                    Option<Boolean>   shortName(char)
           value(name, type, default)    Option<T>
           optional(name, type)          Option<Optional<T>>
           list(name, type)              Option<List<T>>
           description(String)           on Argument and Option, returns a new object
Values     text()  integer()  longNumber()  decimal()  decimal(int maxLength)
           choice(E... constants)        DARK_BLUE is typed as dark-blue
           of(String label, ValueType.Reader<? extends T> reader)
```

## Example

A command with a question for a missing argument, a default for scripts, a secret and a table:

```java
import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.Values;

final class RemoveUser {

    interface Users {
        List<List<Object>> filesOf(String email);
        void remove(String email, boolean keepFiles, char[] password);
    }

    private enum FileAction { ARCHIVE, DELETE }

    private static final Argument<String> EMAIL = Argument.required("email", Values.text())
            .description("The user to remove")
            .askWhenMissing("Which user?");
    private static final Option<Boolean> YES =
            Option.flag("yes").shortName('y').description("Remove without asking");

    static Command command(Users users) {
        return Command.of(
                CommandSpec.of("users:remove")
                        .description("Removes a user")
                        .example("users:remove ali@example.com --yes")
                        .input(EMAIL, YES),
                run -> {
                    String email = run.get(EMAIL);
                    run.styled().table(Arrays.asList("File", "Size"), users.filesOf(email));
                    FileAction action = run.ask().choose("What to do with the files?",
                            Arrays.asList(FileAction.values()), FileAction::name,
                            FileAction.ARCHIVE);
                    if (!run.get(YES) && !run.ask().confirm("Remove " + email + "?", false)) {
                        run.styled().warn("Nothing was removed");
                        return 1;
                    }
                    char[] password = run.ask().secret("Admin password:");
                    try {
                        users.remove(email, action == FileAction.ARCHIVE, password);
                    } finally {
                        Arrays.fill(password, '\0');
                    }
                    run.styled().success("Removed " + email);
                    return 0;
                });
    }
}
```

A long-running command and the entry point:

```java
import java.time.Duration;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandKernel;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.ConsoleMain;
import org.aristonis.diwan.console.config.ConsoleConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;

public final class Shop {

    interface Jobs {
        void runNext() throws Exception;
        void close();
    }

    static Command work(Jobs jobs) {
        return Command.of(
                CommandSpec.of("jobs:work").description("Runs the waiting jobs"),
                run -> {
                    run.onStop(jobs::close);
                    while (!run.awaitStop(Duration.ofSeconds(1))) {
                        jobs.runNext();
                    }
                    return 0;
                });
    }

    // env is the ConfigSource of the application that holds its environment.
    static CommandKernel kernel(RemoveUser.Users users, Jobs jobs, ConfigSource env) {
        return CommandKernel.builder("shop", "2.4.0")
                .add(RemoveUser.command(users), work(jobs))
                .config(new ConsoleConfigFile(), env)
                .onFailure(failure -> failure.printStackTrace())
                .build();
    }

    static void start(CommandKernel kernel, String[] args) {
        ConsoleMain.exit(kernel, args); // the one line of main
    }
}
```

A test (`kernel` is built as above, with fakes):

```java
import java.util.Arrays;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;

// Answers in the order asked: email, files, confirm, password.
ScriptedTerminal terminal = Terminal.scripted("ali@example.com", "DELETE", "yes", "secret");
int status = kernel.handle(Arrays.asList("users:remove"), terminal);
// assert: status is 0, terminal.outputText() holds "Removed ali@example.com",
// terminal.questions() has 4 entries

int check = kernel.handle(Arrays.asList("console:check"), Terminal.scripted());
// assert: check is 0
```

Kotlin differs here:

```kotlin
fun main(args: Array<String>) = ConsoleMain.exit(kernel(), args)

val password: CharArray = run.ask().secret("Admin password:")
// after use, in finally:
password.fill('\u0000')

with(run.styled()) {
    error("No user matched") // prints a line; it does not throw like Kotlin's error()
}
```

## Settings

Pass `ConsoleConfigFile` with `config(file, env)`, or your configuration with `config(source)`.
Without either, the defaults apply. Read a value from the kernel (`stopTimeout()`,
`questionTries()`, `maxCallDepth()`); they are read at bootstrap. To change a default, copy
`ConsoleConfigFile` into your config package. Keys and environment names:
`reference/configuration.md`.

## Error codes

All exceptions are unchecked, in the `diwan.console` namespace. Catch the class, not the message.
Causes, context keys and reasons: `reference/error-codes.md`.

| Code and class | When | What to do |
|---|---|---|
| `WRONG_INPUT`, `DiwanConsoleWrongInputException` | The words do not fit the inputs. | The user gives other words. |
| `NO_ANSWER`, `DiwanConsoleNoAnswerException` | A question gets no answer. | Read `reason()` (`NoAnswerReason`). For scripts give a default or an argument. |
| `INVALID_CONFIG`, `DiwanConsoleConfigException` | A setting is out of range, or a config file has another top key. | Fix the value at `key()`. |
| `BAD_DEFINITION`, `DiwanConsoleBadDefinitionException` | A command, input, kernel or choice list is defined wrongly. | Fix the code; read `reason()` and `name()`. |
| `COMMAND_FAILED`, `DiwanConsoleCommandFailedException` | The body called `run.fail`. | A stop chosen by the command. |
| `UNKNOWN_COMMAND`, `DiwanConsoleUnknownCommandException` | No command has the name. | Use a name from `commandNames()`, or register it. |
| `CONTESTED_COMMAND`, `DiwanConsoleContestedCommandException` | Two commands claim the name. | Run `console:check` and rename one. |
| `CALL_TOO_DEEP`, `DiwanConsoleCallTooDeepException` | Commands call each other too deeply. | Remove the loop of calls. |
| `REENTRANT_BOOTSTRAP`, `DiwanConsoleReentrantBootstrapException` | A start step calls the kernel. | Take that call out. |
| `HOOK_MISUSE`, `DiwanConsoleHookMisuseException` | A hook calls its command in a way that is not allowed. | Fix the hook; `command()` names the command. |

## Pitfalls

Stopping (`guides/stopping.md`):

- Never call `System.exit` in a command: return the status. An exit runs no cleanup.
- An `onStop` cleanup may close something, set a flag or write. It never asks, calls a command
  or waits for the command: it can run on another thread.
- In a command that handles many jobs, register a cleanup for each job, check
  `isStopRequested` after `onStop`, and call `remove()` on the `Registration` when the job is
  done.
- A command that uses no stop method is not waited for on Ctrl+C.

Questions (`guides/questions.md`):

- In a pipeline, with `-n`, quiet, `callSilently` or a call from code, nobody answers. A piped
  text is not an answer. Only `confirm`, and `text` and `choose` with a default, still work.
- `secret`, `value`, `chooseMany` and the forms without a default then throw. A command for
  scripts takes such a value from an argument, an option or configuration.
- Give a `confirm` before a destructive step the default `false`, and offer a flag such as
  `--yes`.
- Clear the `char[]` of `secret` after use, and do not turn it into a `String`.
- `askWhenMissing` works on a required argument only.

Output and settings:

- `output()` is for data that another program reads; `styled().warn` and `error` are for people
  and go to `errors()`. Quiet drops `output()`, `info`, `comment`, `success` and tables.
- Never write to `System.out`, and never close a writer of the run.
- Do not repeat a key, an environment name or a default of `ConsoleConfigFile` in your code.

Commands:

- An `aroundCommand` hook runs around the outermost command only: not for `run.call` on the same
  thread or a built-in command (`guides/running.md#around-command`).
- `run.call` returns a status other than 0 without throwing. Check it. Its name is a fixed
  text; put `"--"` before a value that came from input.
- Keep no state of a run in a field or a captured variable.
- Never put typed input or a secret into `run.fail`, and never make a secret a default.
- Names are `group:action` with one colon at most; `console:` is kept for the library.
- There is no required option, no annotation and no class scan. An empty list means nothing
  was typed, not "all".
- A value that starts with a dash needs `--limit=-5`. Short options are separate words.
- Some option names are reserved (`help`, `env`, `-v`, `-n` and others): `guides/input.md`.
