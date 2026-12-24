# Task decisions — Task 005

## No `fix` command

- Decision: supply `check` only.
- Reason: lychee has no option that edits its input files. `--suggest` only
  reports replacements from a web archive, so it does not apply to relative
  links.
- Evidence: the trials below. `--suggest` gave no suggestion for a broken
  relative link, and changed no file.

## Evidence for the scope

lychee 0.24.2, 2026-12-24, on a temporary project:

- `--offline` reports a relative link to a missing file and excludes web links.
- A link to a missing `#heading` is reported only with `--include-fragments`.
- Exit status: 0 with no broken link, 2 with a broken link, 1 for an input path
  that does not exist, and 2 for an option that is not valid. Status 2 thus does
  not always mean a broken link.
- `--offline --offline` and `--offline --offline=false` fail with
  `cannot be used multiple times`.
- lychee has no `check` subcommand. It reads the word as an input path.
