---
name: diwan-console-report-issue
description: Prepares and files a bug report against Diwan Console. Use when a Diwan Console call fails or behaves differently from the docs or the Javadoc, or the user asks to report an issue.
---

# Report a Diwan Console issue

## Security problems

If the problem is a vulnerability, do not file a public issue and never run `gh issue create`.
Tell the user to report it privately, as `SECURITY.md` in the diwan-console repository says, and
stop.

## Steps

1. Reduce the failure to the smallest command definition that still fails.
2. Collect the Diwan Console version, the Java version or Android API level, and the words given to
   the command.
3. Copy the full exception with its cause chain, if there is one.
4. Remove secrets and personal data, write the report to a file, show it to the user, and file it
   only after they approve.

## Example

```bash
gh issue create --repo diwan-dev/diwan-console \
  --title "A short title of the problem" \
  --body-file issue.md
```

## Pitfalls

- The words given to a command can hold passwords or tokens. Replace them with placeholders.
- Check the docs first. `--limit -5`, `-l5` and `-dl` being wrong input, and reserved option names
  being refused, are on purpose.
- Docs: `docs/en/console/` in https://github.com/diwan-dev/diwan-docs
