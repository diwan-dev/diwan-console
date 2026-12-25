---
name: diwan-console-usage
description: Defines commands with Diwan Console and reads their typed input. Use when writing or changing code with Command, CommandSpec, CommandBody, CommandRun, Argument, Option, Values or ValueType (required, value, optional, list, flag, shortName, choice, run.get, run.fail), adding org.aristonis:diwan-console, or handling DiwanConsoleWrongInputException, DiwanConsoleBadDefinitionException, DiwanConsoleCommandFailedException and the diwan.console error codes.
---

# Diwan Console usage

This version defines commands and reads their input. Running them from the terminal comes with a
later part of version 0.1.0. There is no kernel and no public way to run a command yet: do not
invent one, a `main` method or terminal output.

Full rules are in the guides of https://github.com/diwan-dev/diwan-docs under `docs/en/console/`:
`guides/commands.md`, `guides/input.md`, `errors.md`, `reference/error-codes.md`.

## Steps

1. Add `org.aristonis:diwan-console:0.1.0`. On the module path, `requires
   org.aristonis.diwan.console;`.
2. Declare each input as a `static final` constant: an `Argument` (typed by its place) or an
   `Option` (typed by its name). Something required is `Argument.required`.
3. Build the data with `CommandSpec.of("group:action")`, add texts, then `input(...)`.
4. Join it with the body: `Command.of(spec, run -> { ... return 0; })`.
5. In the body read each value with `run.get(CONSTANT)`. Stop with `run.fail("fixed text")`.

## The real API

```java
// org.aristonis.diwan.console
Command       of(CommandSpec spec, CommandBody body)        // spec()
CommandSpec   of(String name)
    description(String)  help(String)  example(String)  alias(String)  hidden()
    input(Input<?>... inputs)                               // each returns a new CommandSpec
CommandBody   int run(CommandRun run) throws Exception
CommandRun    <T> T get(Input<T> input)
              List<String> tokens()                         // the words after the command name
              fail(String message)                          // always throws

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

```java
import java.util.List;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.Values;

final class PruneUsers {

    interface UserStore {
        void prune(int days, List<String> tags, boolean dryRun);
    }

    private static final Argument<Integer> DAYS =
            Argument.value("days", Values.integer(), 30).description("Days without a sign-in");
    private static final Option<Boolean> DRY_RUN = Option.flag("dry-run").shortName('d');
    private static final Option<List<String>> TAGS = Option.list("tag", Values.text());

    static Command command(UserStore users) {
        return Command.of(
                CommandSpec.of("users:prune")
                        .description("Delete old users")
                        .input(DAYS, DRY_RUN, TAGS),
                run -> {
                    int days = run.get(DAYS);
                    if (days < 1) {
                        throw run.fail("days must be at least 1");
                    }
                    users.prune(days, run.get(TAGS), run.get(DRY_RUN));
                    return 0;
                });
    }
}
```

## Error codes

All are unchecked, in the `diwan.console` namespace. Catch the class, not the message. The context
keys and every reason are in `reference/error-codes.md`.

| Code and class | When | What to do |
|---|---|---|
| `WRONG_INPUT`, `DiwanConsoleWrongInputException` | The words given to a command do not fit its inputs. | Read `reason()`, `inputs()` and `position()`; the user gives other words. |
| `BAD_DEFINITION`, `DiwanConsoleBadDefinitionException` | A command or an input is defined wrongly, or `run.get` gets an input the command does not hold. | Fix the code; read `reason()` and `name()`. |
| `COMMAND_FAILED`, `DiwanConsoleCommandFailedException` | The body called `run.fail`. | A normal stop chosen by the command; read `command()` and the message. |

## Pitfalls

- Inputs are typed constants. Do not write a signature text such as `users:prune {days}` or
  annotations.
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
- Some option names are reserved (`help`, `version`, `env`, `-v`, `-n` and others): see
  `guides/input.md`.
- A value type made with `Values.of` is shared by every run and thread. Keep it stateless and free
  of slow or outside work. Its exception message is dropped from the error.
- A wrong definition throws when the object is made. In a `static final` field it reaches the
  caller as `ExceptionInInitializerError`, with the `DiwanConsoleBadDefinitionException` as cause.
