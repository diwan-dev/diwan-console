# Diwan Console

Diwan Console is a port of Laravel's `illuminate/console` to Java. A command is a plain Java object
with typed arguments and options, and one line in `main` runs it. It depends on the JDK and
diwan-contracts.

## Install

Gradle (Kotlin DSL):

```kotlin
implementation("org.aristonis:diwan-console:0.1.0")
```

Maven:

```xml
<dependency>
  <groupId>org.aristonis</groupId>
  <artifactId>diwan-console</artifactId>
  <version>0.1.0</version>
</dependency>
```

## Example

```java
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandKernel;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.ConsoleMain;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.Values;

public final class Shop {

    public static void main(String[] args) {
        Argument<Integer> days = Argument.value("days", Values.integer(), 30);
        Option<Boolean> dryRun = Option.flag("dry-run");

        Command prune = Command.of(
                CommandSpec.of("users:prune").description("Delete old users").input(days, dryRun),
                run -> {
                    if (run.get(days) < 1) {
                        throw run.fail("days must be at least 1");
                    }
                    run.output().println("Users older than " + run.get(days) + " days"
                            + (run.get(dryRun) ? " (dry run)" : ""));
                    return 0;
                });

        ConsoleMain.exit(CommandKernel.builder("shop", "2.4.0").add(prune).build(), args);
    }
}
```

The words `users:prune 60 --dry-run` print `Users older than 60 days (dry run)`.

## What it does

- Inputs: arguments and options with a type, a default, and a check of every typed word.
- Built-in commands: `list`, `help`, `version` and `console:check`, which finds mistakes in the
  registered commands.
- Terminal: colour, status lines, tables and questions, with a scripted terminal for tests.
- Stopping: Ctrl+C ends a command cleanly, and a command can register its own cleanup.
- From code: `CommandKernel` runs a command by name, with start steps, end steps and hooks around
  each command.
- Errors: one exception class for each error code, all under `DiwanConsoleException`.

The guides are in [diwan-docs](https://github.com/diwan-dev/diwan-docs/tree/main/docs/en/console).

## Requirements

- Java 17 or later at run time. The JAR is plain Java 17 bytecode.
- Android 9 (API 28) or later. Android has no command line, so only calls from code apply there.
- Kotlin code can use the types.

## Build

Run the build with the Gradle wrapper. Gradle 9.8.2 runs on JDK 21.

```sh
./gradlew testOn17
```

## AI agents

The [`ai/`](ai/README.md) folder has an `AGENTS.md` rules file and one skill per task (usage,
reporting an issue). Copy them into your project so an agent writes correct Diwan Console code.

## License

MIT. See [LICENSE](LICENSE).
