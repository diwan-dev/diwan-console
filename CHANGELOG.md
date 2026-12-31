# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

Changes since the last release are in [CHANGELOG_UNRELEASED.md](CHANGELOG_UNRELEASED.md) until they ship.

## [0.1.0] - 2026-12-31

The first release.

### Added

- Commands as data plus a body: `Command.of(CommandSpec, CommandBody)`; `CommandSpec` holds the name, description, help, examples, aliases, hidden mark and inputs, and everything but the body can be read without running it.
- Strict names: a command name or alias is `group:action` with an optional group and at most one colon.
- Typed inputs: `Argument.required`, `value`, `optional` and `list`, and `Option.flag`, `value`, `optional` and `list` with `shortName`; they are constants you pass to `CommandRun.get`, not a signature text, so the compiler knows each type.
- Value types: `Values.text`, `integer`, `longNumber`, `decimal`, `choice` and `of` for your own type. Numbers take only ASCII digits and an optional minus, without the leading plus or other scripts' digits the JDK parsers accept, so they read the same everywhere.
- Fixed rules for typed words: `--name=value` and `--name value`, `--` ends the options, a value that starts with a dash needs the equals form, a short name can be a digit, and joined short options are refused. The messages for an unknown option and for joined short options say how to give such a word as an argument: `--` after the options, then the word.
- Reserved option names, so that a command cannot take a name the library keeps.
- `CommandRun.command` (the main name), `CommandRun.get`, `CommandRun.tokens` and `CommandRun.fail`; a returned status outside 0 to 255 counts as 1.
- Errors of the `diwan.console` namespace: `WRONG_INPUT`, `BAD_DEFINITION` and `COMMAND_FAILED`, under `DiwanConsoleException`; a wrong-input error never shows a typed word, a value or a default.
- `CommandKernel` and its `builder`: runs commands by name from a command line (`handle`) or from code (`call`), lists them (`commandNames`) and follows the `ConsoleKernel` contract of diwan-contracts. `Builder.add` and `addAll` register commands, and `defaultCommand` names the one an empty command line runs (`list` when not set).
- Start and end steps: `Builder.atBootstrap` takes a `StartStep` that runs once before the first command, and `Builder.atTerminate` takes an `EndStep` that runs when the entry code calls `terminate`. Both may throw a checked exception; a failed start step leaves the kernel failed, and a failed end step is reported without stopping the next one.
- `Builder.onFailure` receives the exception of each failed command-line run and end step, never an `Error`; a failure with no other trace is logged under the logger `org.aristonis.diwan.console`.
- A name or alias that two different commands claim is refused only when it is run, so one command never silently replaces another; `CONTESTED_COMMAND` names the claimants.
- Command names and aliases that start with `console:` are kept for the library, so `Builder.build` refuses them, also with the built-ins off.
- `CommandRun.output`, `errors` and `shows`, with the `Verbosity` levels chosen by `-q`, `--quiet`, `-v`, `--verbose`, `-vv` and `-vvv`; later versions can add levels.
- `CommandRun.call` and `callSilently` run another command, up to 16 nested levels by default (`console.max_call_depth`), so a command that calls itself stops with an error.
- Built-in commands `list`, `help`, `version` and `console:check`, and the flags `--help`, `-h`, `--version` and `-V`; `Builder.withoutBuiltIns` turns them off. `console:check` counts only the commands of the application, and a later kind of finding starts as a note, so status 0 stays 0 after an upgrade.
- Help shows a default only when its text can be typed and read back as an equal value.
- Errors `UNKNOWN_COMMAND`, `CONTESTED_COMMAND`, `CALL_TOO_DEEP` and `REENTRANT_BOOTSTRAP`, and the `BadDefinitionReason` values `UNKNOWN_DEFAULT_COMMAND`, `MISSING_DEFAULT_COMMAND` and `DEFAULT_NOT_OFFERED`.
- `UnknownCommandReason` tells an unknown command apart from a flag typed before the command name and from an unknown group of `list`, each with its own message.
- The default of a `Values.choice` input must be one of its constants, so help never shows a value that cannot be typed.
- `ConsoleMain.exit(kernel, args)` as the one line of `main`: it runs the command line at the terminal of the process, runs the end steps and exits with the status; a second form takes a `Terminal` of your own.
- Stop: Ctrl+C ends a command that uses no stop method at once, and waits up to the stop limit for one that uses `CommandRun.isStopRequested`, `awaitStop` or `onStop`. `CommandKernel.requestStop` stops the runs of a kernel from code, those running and every later one. No thread is interrupted, and `kill -9` runs nothing. `onStop` returns a `Registration`, whose `remove()` takes back that one cleanup without running it, so a long-running command can register one for each job.
- `CommandKernel.handle(words, terminal)` with the `Terminal` interface, `Terminal.system()` and `Reply`: the only form with colour and questions. `Terminal.scripted` gives a `ScriptedTerminal` for tests.
- `CommandRun.styled` with `StyledOutput.info`, `comment`, `success`, `warn`, `error` and `table`. The text is printed as it is, not read as markup, and control characters are removed. Colour follows `NO_COLOR`, `FORCE_COLOR`, whether there is a terminal (one answer for both streams), and `TERM` or a sign that Windows terminals set.
- `CommandRun.ask` with `Prompt.text`, `secret`, `confirm`, `choose`, `chooseMany` and `value`. A secret is a `char[]`, so you can clear it, and a piped input does not answer. A default is never taken after an interruption or a failed terminal.
- `Argument.askWhenMissing` asks for a required argument that the command line leaves out, and `Argument.missingQuestion` returns the question.
- The `-n` and `--no-interaction` flags: nothing is asked, so a default is taken or the command fails.
- Settings `console.max_call_depth`, `console.stop_timeout` and `console.question_tries`, read at bootstrap through `Builder.config`, from a `ConsoleConfigFile` and its environment names (`CONSOLE_MAX_CALL_DEPTH`, `CONSOLE_STOP_TIMEOUT`, `CONSOLE_QUESTION_TRIES`) or from a `ConfigSource`. `CommandKernel.maxCallDepth`, `stopTimeout` (a `Duration`) and `questionTries` return them; `DEFAULT_STOP_TIMEOUT` and `DEFAULT_QUESTION_TRIES` are 30 seconds and 3. A bad value fails the bootstrap; no default replaces it.
- Errors `NO_ANSWER` and `INVALID_CONFIG`, as `DiwanConsoleNoAnswerException` with `NoAnswerReason` and `DiwanConsoleConfigException`, and the `BadDefinitionReason` values `BAD_CHOICE_LIST` and `QUESTION_NOT_ALLOWED`.
- Hooks around each command: `CommandKernel.Builder.aroundCommand` takes an `AroundStep` that runs once around the outermost command of a run, the first one added outside, and can change its status or handle its failure; built-in commands and help run without it.
- Error `HOOK_MISUSE`, as `DiwanConsoleHookMisuseException`, for a hook that calls its command a second time, on another thread, with another run or after it returned.
- `ai/` folder with an `AGENTS.md` rules file and the skills `diwan-console-usage` and `diwan-console-report-issue` for coding agents.
