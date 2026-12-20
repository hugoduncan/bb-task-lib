# Task 002 — Add a `vale` bb task

## Purpose and context

A project configures its prose check once in `bb.edn`. Running `bb vale`
checks the project's default paths; supplying paths checks just those paths.
Unlike the source task in arch-book, this library assumes no particular
book layout, file types or toolchain.

The consumer supplies a working command that accepts appended paths and
configures Vale through `.vale.ini`. Vale owns file matching, alert levels
and diagnostics. The task selects paths and reports only its own failures.

## Requirements

- **R1 — Paths.** Use `hugoduncan.bb-task-lib.default-paths/resolve-paths`
  (task 003). Positional paths replace defaults and pass through unchanged,
  in order, even if nonexistent. Otherwise use only existing default paths.
  If none remain, print `No paths to check.` with a newline to stdout and
  exit 0 without launching the command.
- **R2 — Validation.** Before resolving paths or launching anything, reject
  the first CLI argument beginning with `-`. Write exactly
  `Invalid argument: <argument>` plus one newline to stderr and exit 2.
- **R3 — Execution.** Append the resolved paths to the configured command
  vector and execute it once without shell-string parsing. For every
  configured command, preserve stdout, stderr and exit status unchanged.
  Add no task output when the command runs.
- **R4 — Launch failure.** If the configured program cannot be started,
  write exactly `Could not run <command>: <reason>` plus one newline to
  stderr, with no stack trace or other output, and exit 1. Join the
  configured command elements (without appended paths) with spaces;
  use the launch error's message as the reason.
- **R5 — Configuration.** Provide `(run)` and `(run opts)` in
  `src/hugoduncan/bb_task_lib/vale.clj`. The optional `:default-paths`
  and `:command` keys independently replace `["."]` and `["vale"]`.
  The command is a nonempty vector of strings.
- **R6 — Registration.** Register `vale` in `bb.edn` with `:doc`,
  `:requires` and `:task` following existing tasks.

## Acceptance criteria

- `bb tasks` lists `vale` with a description. `bb vale` runs `vale .`.
- With defaults `["doc" "missing"]`, only `doc` existing, run `vale doc`.
  With neither existing, verify R1's no-path outcome.
- With those defaults, `bb vale missing 'my notes.md'` passes exactly
  two paths, `missing` and `my notes.md`.
- `bb vale doc --help -x` reports only `--help` per R2 and stops before
  path resolution. `bb vale -x` likewise rejects `-x`.
- With `:command ["bundle" "exec" "vale"]` and no other overrides or
  arguments, run `bundle exec vale .`.
- For default and custom commands, verify distinct stdout and stderr
  contents survive unchanged for statuses 0, 1, 2 and 3, including a
  custom command's own failure. Verify R4 separately with a controlled
  launch error for a multi-element command.

## Scope and verification

Test without installed Vale using fake runners and the project's private
path seam convention (`mementum/memories/bb-task-test-seam.md`); do not
call `run` from unit tests. Installation, CLI option support, wrapper
inspection, config detection, lint policy and testing Vale itself are out
of scope. Use Vale directly for option-only invocations.
