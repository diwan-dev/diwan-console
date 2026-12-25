# Unreleased changes

> **Work in progress.** This file lists what has changed since the last release, for features that are
> still being built. An entry here can still change or be removed before the release. At the release,
> the entries move into [CHANGELOG.md](CHANGELOG.md) under the new version and this file is emptied.
> Released versions are listed only in [CHANGELOG.md](CHANGELOG.md).

The entries use the [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) sections.

## Added

- Commands as data plus a body: `Command.of(CommandSpec, CommandBody)`; `CommandSpec` holds the name, description, help, examples, aliases, hidden mark and inputs, and everything but the body can be read without running it.
- Strict names: a command name or alias is `group:action` with an optional group and at most one colon.
- Typed inputs: `Argument.required`, `value`, `optional` and `list`, and `Option.flag`, `value`, `optional` and `list` with `shortName`; they are constants you pass to `CommandRun.get`, not a signature text, so the compiler knows each type.
- Value types: `Values.text`, `integer`, `longNumber`, `decimal`, `choice` and `of` for your own type. Numbers take only ASCII digits and an optional minus, without the leading plus or other scripts' digits the JDK parsers accept, so they read the same everywhere.
- Fixed rules for typed words: `--name=value` and `--name value`, `--` ends the options, a value that starts with a dash needs the equals form, a short name can be a digit, and joined short options are refused.
- Reserved option names, so that a command cannot take a name the library keeps.
- `CommandRun.get`, `CommandRun.tokens` and `CommandRun.fail`; a returned status outside 0 to 255 counts as 1.
- Errors of the `diwan.console` namespace: `WRONG_INPUT`, `BAD_DEFINITION` and `COMMAND_FAILED`, under `DiwanConsoleException`; a wrong-input error never shows a typed word, a value or a default.
