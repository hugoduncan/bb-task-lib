# Task decisions — Task 005

## No subcommands

- Decision: `bb lychee` checks, with no `check` or `fix` subcommand
  (user, 2026-12-24).
- Reason for no `check`: without `fix`, it distinguishes nothing, and it would
  hide a path of that name. `vale` has no subcommand either.

### No `fix`

- Reason: lychee has no option that edits its input files. `--suggest` only
  reports replacements from a web archive, so it does not apply to relative
  links.
- Evidence: the trials below. `--suggest` gave no suggestion for a broken
  relative link, and changed no file.

## Defaults and command line

User, 2026-12-24:

- The default path is `"."`. The default options are `--offline` and
  `--include-fragments`.
- Project options replace the built-in options, as `:default-paths` replaces
  the built-in paths. A project that omits `--offline` thus has its web links
  checked.
- The command line accepts only paths and rejects options, as `vale` does. The
  task thus never combines command-line options with the default options.

## Keep the launch code local

- Decision: repeat the start and wait code of `vale.clj` and `outdated.clj`.
- Alternative: extract a shared helper. Task 004 said to reconsider this when a
  third task needs it. Reconsidered here: it changes the code of two closed
  tasks, so it is a separate concern, for a task of its own.

## Evidence for the scope

lychee 0.24.2, 2026-12-24, on a temporary project:

- `--offline` reports a relative link to a missing file and excludes web links.
- A link to a missing `#heading` is reported only with `--include-fragments`.
- Exit status: 0 with no broken link, 2 with a broken link, 1 for an input path
  that does not exist, and 2 for an option that is not valid. Status 2 thus does
  not always mean a broken link.
- `--offline --offline` and `--offline --offline=false` fail with
  `cannot be used multiple times`.
- `--offline` does not block an input that is a URL: lychee tries to fetch it
  (found by the scope review).
- lychee has no `check` subcommand. It reads the word as an input path.

## Evidence for the requirements

lychee 0.24.2, 2026-12-24, on temporary projects:

- `--offline --include-fragments .` reports a missing file and a missing
  `#heading`, and exits 2. It excludes a web link.
- `--include-fragments .` reads `.` as the input, not as the option's value.
- `--offline` has priority over `offline = false` in `lychee.toml`. Without
  `--offline`, `offline = true` in that file applies.
- For `.`, lychee skips hidden files and files that Git ignores. It checks them
  if they are named as inputs.
