# Task 006 — Extract a shared launch helper

`vale`, `outdated` and `lychee` each have a copy of the same code. It starts a
program, separates a failed start from every result of a started program, waits,
and returns the status. A correction to this rule must be made three times, and
each new pass-through task adds a copy. Task 004 deferred the extraction until a
third task needed it, and task 005 left it for a task of its own.

The consumers are the three tasks now, and the maintainers of this library.

## Minimum outcome

- One helper in the library owns the launch rule. `vale`, `outdated` and
  `lychee` use it, and their copies are removed.
- Nothing changes for a user of the three tasks: arguments, streams, exit
  statuses, messages and options stay the same.

## Invariants

- Only a failed start gives a diagnostic, `Could not run <name>: <reason>` on
  stderr, and status 1. The result of a started program passes through, and an
  exception during the wait propagates.
- The name in the diagnostic stays the choice of each task. `vale` names its
  complete configured command, without the paths. `outdated` and `lychee` name
  only the program.
- The helper does not exit the process. Each task's `run` does.
- A test can supply the starter in place of a real process.
- The existing tests of the three tasks pass without changes. They do not call
  the duplicated functions.

## Obligations

| Source | Applies here |
|---|---|
| `mementum/memories/bb-process-launch-boundary.md` | The rule that the helper owns. |
| Task 002, R3 and R4; task 004, R4 and R7; task 005, R6 and R7 | The behaviour to preserve. |
| `mementum/memories/bb-task-test-seam.md` | How to test the helper and the tasks. |
| `AGENTS.md`, `λtask` | The helper has no knowledge of a specific project. |

Task 003 is the precedent for a shared helper: `default_paths.clj` has one
responsibility and its own test.

## Exclusions

- `cljfmt`, `clj-kondo`, `file-lengths`, `ref-report` and `gordian`. They start
  programs in other ways, and to move them changes what a user sees when the
  start fails. That needs its own decision.
- Validation of arguments, selection of paths and construction of the
  arguments. They differ between the tasks. `vale` and `lychee` both reject
  options, but that is a separate concern.
- New behaviour, such as a retry, a timeout or a shutdown hook.
- Shared code for the tests' fake programs.
