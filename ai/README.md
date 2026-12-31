# Diwan Console for AI agents

This folder holds files a coding agent reads so it writes correct Diwan Console code in your
project. Nothing here runs at build time, and nothing in it is needed at runtime.

| File | What it is |
|---|---|
| `AGENTS.md` | The rules file. Short: what Diwan Console is, the entry points, the must and never rules, and where the docs live. |
| `skills/<name>/SKILL.md` | One task per skill, in the Agent Skills format (YAML frontmatter with `name` and `description`, then steps). |

Skills:

| Skill | Use it when |
|---|---|
| `diwan-console-usage` | Writing `main` with `ConsoleMain`, defining commands and inputs, running them with `CommandKernel`, hooks around each command, status lines and tables, asking the user, stopping on Ctrl+C, testing with `Terminal.scripted`, settings with `ConsoleConfigFile`, and handling the console errors. |
| `diwan-console-report-issue` | Filing a bug against Diwan Console. |

The skill names start with `diwan-console-` so they sit next to the skills of other Diwan packages
in one skills folder.

## Load them

1. Copy the rules into your project's agent file. Paste the body of `AGENTS.md` into your own
   `AGENTS.md` or `CLAUDE.md`, or reference this file from it.
2. Copy the skills you want into the folder your agent reads skills from. For Claude Code that is
   `.claude/skills/` in the project or `~/.claude/skills/` for every project:

```bash
cp -r ai/skills/diwan-console-* .claude/skills/
```

Other agents that support the Agent Skills format read the same folders from their own skills
directory. Each skill is one folder with one `SKILL.md`.

The guides in https://github.com/diwan-dev/diwan-docs (`docs/en/console/`) stay the source of
truth. If a skill and a guide disagree, trust the guide and report the difference.
