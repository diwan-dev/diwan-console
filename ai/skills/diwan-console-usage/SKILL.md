---
name: diwan-console-usage
description: Defines commands with Diwan Console, reads their typed input and runs them from a command line or from code. Use when writing or changing code with CommandKernel and its builder (add, addAll, handle, call, terminate, atBootstrap, atTerminate, onFailure), StartStep, EndStep, Command, CommandSpec, CommandBody, CommandRun (get, output, errors, shows, call, callSilently, fail), Verbosity, Argument, Option, Values or ValueType, writing a main method or test that runs a command, using quiet and verbose or console:check, adding org.aristonis:diwan-console, or handling DiwanConsoleException subclasses and the diwan.console error codes.
---

# Diwan Console usage

Full rules are in the guides of https://github.com/diwan-dev/diwan-docs under `docs/en/console/`:
`guides/commands.md`, `guides/input.md`, `guides/running.md`, `guides/output.md`,
`guides/built-in-commands.md`, `errors.md`, `reference/error-codes.md`.

## Steps

1. Add `org.aristonis:diwan-console:0.1.0`. On the module path, `requires
   org.aristonis.diwan.console;`.
2. Declare each input as a `static final` constant: an `Argument` (typed by its place) or an
   `Option` (typed by its name). Something required is `Argument.required`.
3. Build the data with `CommandSpec.of("group:action")`, add texts and working examples, then
   `input(...)`.
4. Join it with the body: `Command.of(spec, run -> { ... return 0; })`. Read values with
   `run.get(CONSTANT)`, write with `run.output()` and `run.errors()`, stop with
   `run.fail("fixed text")`.
5. Build one kernel for the application: `CommandKernel.builder(name, version)`, then `add` or
   `addAll`, then `build()`. Keep it.
6. In the entry code, call `handle`, then `terminate` in `finally`, then exit with the status.
7. In a test or in the build pipeline, run `console:check` with `kernel.call` and assert status 0.
   An error gives status 1. A later version can bring new notes, which keep status 0.

## The real API

```java
// org.aristonis.diwan.console
CommandKernel builder(String name, String version)          // returns CommandKernel.Builder
    int handle(List<String> words, PrintWriter output, PrintWriter errors)   // command line
    int handle(List<String> words, PrintWriter output)
    int call(String command, List<String> words, PrintWriter output, PrintWriter errors)
    int call(String command, List<String> words, PrintWriter output)         // from code
    void terminate(List<String> words, int status)
    void bootstrap()      List<String> commandNames()
Builder       add(Command... commands)   addAll(List<Command> commands)
              defaultCommand(String name)                   // without it: list
              withoutBuiltIns()                             // then defaultCommand is needed
              atBootstrap(StartStep step)
              atTerminate(EndStep step)
              onFailure(Consumer<? super Throwable> receiver)
              CommandKernel build()                         // refuses console: names
StartStep     void run() throws Exception
EndStep       void run(List<String> arguments, int status) throws Exception
Command       of(CommandSpec spec, CommandBody body)        // spec()
CommandSpec   of(String name)
    description(String)  help(String)  example(String)  alias(String)  hidden()
    input(Input<?>... inputs)                               // each returns a new CommandSpec
CommandBody   int run(CommandRun run) throws Exception
CommandRun    <T> T get(Input<T> input)
              List<String> tokens()                         // the words after the command name
              PrintWriter output()      PrintWriter errors()
              boolean shows(Verbosity level)
              int call(String command, String... words)
              int callSilently(String command, String... words)   // drops output and errors
              fail(String message)                          // always throws
Verbosity     QUIET, NORMAL, VERBOSE, VERY_VERBOSE, DEBUG

// org.aristonis.diwan.console.input
Argument   required(name, type)          Argument<T>
           value(name, type, default)    Argument<T>
           optional(name, type)          Argument<Optional<T>>
           list(name, type)              Argument<List<T>>
Option     flag(name)                    Option<Boolean>
           value(name, type, default)    Option<T>
           optional(name, type)          Option<Optional<T>>
           list(name, type)              Option<List<T>>
           shortName(char)               new Option; only options have it
           description(String)           on both, returns a new object
Values     text()  integer()  longNumber()  decimal()  decimal(int maxLength)
           choice(E... constants)        DARK_BLUE is typed as dark-blue
           of(String label, ValueType.Reader<? extends T> reader)
```

## Example

A command:

```java
import java.util.List;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.Values;

final class PruneUsers {

    interface UserStore {
        int prune(int days, List<String> tags, boolean dryRun);
    }

    private static final Argument<Integer> DAYS =
            Argument.value("days", Values.integer(), 30).description("Days without a sign-in");
    private static final Option<Boolean> DRY_RUN =
            Option.flag("dry-run").shortName('d').description("Delete nothing");
    private static final Option<List<String>> TAGS =
            Option.list("tag", Values.text()).description("Only users with this tag");

    static Command command(UserStore users) {
        return Command.of(
                CommandSpec.of("users:prune")
                        .description("Delete old users")
                        .example("users:prune 60 --dry-run")
                        .input(DAYS, DRY_RUN, TAGS),
                run -> {
                    int days = run.get(DAYS);
                    if (days < 1) {
                        throw run.fail("days must be at least 1");
                    }
                    int removed = users.prune(days, run.get(TAGS), run.get(DRY_RUN));
                    run.output().println("Removed " + removed);
                    if (run.shows(Verbosity.VERBOSE)) {
                        run.output().println("Older than " + days + " days");
                    }
                    if (removed == 0) {
                        run.errors().println("No user matched");
                    }
                    // Another command, with the same writers and level. Check its status.
                    return run.call("cache:clear");
                });
    }
}
```

The kernel and the entry code:

```java
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandKernel;
import org.aristonis.diwan.console.CommandSpec;

public final class Shop {

    static CommandKernel kernel() {
        Command clear = Command.of(
                CommandSpec.of("cache:clear").description("Clears the cache"),
                run -> 0);
        return CommandKernel.builder("shop", "2.4.0")
                .add(PruneUsers.command((days, tags, dryRun) -> 0), clear)
                .onFailure(failure -> failure.printStackTrace())
                .build();
    }

    public static void main(String[] args) {
        CommandKernel kernel = kernel();
        List<String> words = Arrays.asList(args);
        // true flushes at each println: else text waits for the end and is lost on Ctrl+C
        PrintWriter output = new PrintWriter(System.out, true);
        PrintWriter errors = new PrintWriter(System.err, true);
        int status = 1;
        try {
            status = kernel.handle(words, output, errors);
        } finally {
            kernel.terminate(words, status);
        }
        System.exit(status);
    }
}
```

In a test (`text` then holds what the check reported):

```java
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

StringWriter text = new StringWriter();
int status = Shop.kernel().call("console:check", List.of(), new PrintWriter(text));
// assert that status is 0
```

## Running and output

- `handle` reports a failure as status 1 and one line in `errors`; it does not throw an
  `Exception`. `call` and `run.call` throw instead, and write no line.
- `terminate` follows `handle` only, never `call`.
- `onFailure` is off until set. It receives the cause of a failed command-line run and of a failed
  `atTerminate` step, so the stack trace can be logged. A failed `call` goes to its caller.
- The kernel flushes both writers and never closes them.
- After a command name, `-q` or `--quiet` drops `run.output()` (errors are still written); `-v`,
  `-vv` and `-vvv` raise the level that `run.shows` reads.
- Built in: `list`, `help`, `version`, `console:check`, and `--help`, `-h`, `--version`, `-V`
  after a command name. See `guides/built-in-commands.md`.

## Error codes

All exceptions are unchecked, in the `diwan.console` namespace. Catch the class, not the message.
The context keys and every reason are in `reference/error-codes.md`.

| Code and class | When | What to do |
|---|---|---|
| `WRONG_INPUT`, `DiwanConsoleWrongInputException` | The words do not fit the inputs of the command. | The user gives other words. |
| `BAD_DEFINITION`, `DiwanConsoleBadDefinitionException` | A command, an input or a kernel is defined wrongly, or `run.get` gets an input the command does not hold. | Fix the code; read `reason()` and `name()`. |
| `COMMAND_FAILED`, `DiwanConsoleCommandFailedException` | The body called `run.fail`. | A normal stop chosen by the command. |
| `UNKNOWN_COMMAND`, `DiwanConsoleUnknownCommandException` | No command has the name. | Read `reason()` (`UnknownCommandReason`). Use a name from `commandNames()`, or register the command. |
| `CONTESTED_COMMAND`, `DiwanConsoleContestedCommandException` | Two different commands claim the name. | Read `claimants()`, run `console:check` and rename one. |
| `CALL_TOO_DEEP`, `DiwanConsoleCallTooDeepException` | Commands call each other too deeply. | Remove the loop of calls. |
| `REENTRANT_BOOTSTRAP`, `DiwanConsoleReentrantBootstrapException` | An `atBootstrap` step calls the kernel. | Take that call out of the step. |

Another exception from a command or a start step reaches a `call` caller wrapped in a
`DiwanException`, with the original as its cause.

## Pitfalls

- Write to `run.output()` and `run.errors()`, never to `System.out`: the text would miss the
  writer that the caller reads. Only the entry code wraps `System.out`.
- `run.call` returns a status other than 0 without throwing. Do not ignore it.
- The help and level words are also read from a call from code. Put `"--"` before a value that
  could be `--help`, `-q` or the like.
- An `atBootstrap` step runs once, before the first command. It must not call the kernel, or wait
  for a thread that does. It may throw a checked exception. A step that fails makes the kernel
  fail for good.
- An `atTerminate` step may throw a checked exception too. The later steps still run.
- The name given to `run.call` and `run.callSilently` is a fixed text, never typed input.
- Commands are registered as objects or a list (`add`, `addAll`). There are no annotations and no
  class scan, and no signature text such as `users:prune {days}`.
- Every `example` must be a line that works, with real values and no placeholders.
  `console:check` reads them without running the command.
- The body returns an `int` status from 0 to 255; any other number counts as 1. It keeps no state
  in fields or captured variables.
- `shortName` and `description` return a new object. Discarding the result changes nothing.
- A value that starts with a dash needs the equals form: `--limit=-5`, not `--limit -5` or `-l -5`.
  As an argument, type `--` before it.
- A short option is its own word with its value in the next one: `-l 5`. `-l5`, `-l=5` and joined
  `-dl` are wrong input.
- There is no required option.
- An empty list means nothing was typed, not "all". There is no required list: check `isEmpty()`
  in the body when one is needed.
- A default is shared by every run: make it immutable, never a secret, never `null`.
- Never put typed input or a secret into the message of `run.fail`.
- Names are `group:action` with one colon at most.
- A name or an alias that starts with `console:` is kept for the library: `build()` refuses it.
- Some option names are reserved (`help`, `version`, `env`, `-v`, `-n` and others): see
  `guides/input.md`.
- A value type made with `Values.of` is shared by every run and thread. Keep it stateless and free
  of slow or outside work. Its exception message is dropped from the error.
- A wrong definition throws when the object is made. In a `static final` field it reaches the
  caller as `ExceptionInInitializerError`, with the `DiwanConsoleBadDefinitionException` as cause.
