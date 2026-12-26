# Diwan Console

Diwan Console is the command library of the Diwan family: commands with typed arguments and
options, defined as plain Java objects.

A `CommandKernel` runs them by name, from the command line or from code, and brings the commands
`list`, `help`, `version` and `console:check`. `ConsoleMain.exit(kernel, args);` is the one line
in `main`, with colour, tables, questions and a clean stop on Ctrl+C.

Not released yet; work in progress.

## License

MIT, see [LICENSE](LICENSE).
