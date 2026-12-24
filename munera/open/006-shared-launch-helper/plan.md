# Plan — Task 006: shared launch helper

Implement the [design](design.md) in three slices. Follow [steps.md](steps.md)
in order. Slice 1 adds the helper with its test. Slice 2 moves one task to the
helper in each step. Slice 3 verifies the whole and updates the project state.

Each step leaves `bb test` passing, so each step can be one commit. No
dependency, `bb.edn` entry, `run` function, `README.md` text or existing test
changes.

## Artifacts

| Artifact | Change |
|---|---|
| `src/hugoduncan/bb_task_lib/launch.clj` | New. Namespace `hugoduncan.bb-task-lib.launch`, alias `launch` (D1). |
| `test/hugoduncan/bb_task_lib/launch_test.clj` | New. Namespace `hugoduncan.bb-task-lib.launch-test`. |
| `src/hugoduncan/bb_task_lib/vale.clj` | `start-check` removed. `run-check` calls the helper. |
| `src/hugoduncan/bb_task_lib/outdated.clj` | `start-antq` removed. `run-task` calls the helper. |
| `src/hugoduncan/bb_task_lib/lychee.clj` | `start-lychee` and `run-check` removed. `run-task` calls the helper. |
| `mementum/state.md` | Two entries corrected, one added (slice 3). |
| `implementation.md` | Created before slice 1. Receives the results of AC4 and AC5. |

`vale_test.clj`, `outdated_test.clj` and `lychee_test.clj` are not edited
(AC4). No test calls `start-check`, `start-antq`, `start-lychee` or `run-check`
(checked at `6350e21`).

## Decisions of this plan

The design left one choice to the plan: whether a private function stays
between `run-task` and the helper.

- **`vale` keeps `run-check`**, with its present name and arguments. It builds
  the request and the name from `command` and `paths`, which is computation
  that `run-task`, a function of flow control, would otherwise contain. Its
  body becomes the one call of the helper.
- **`lychee` loses `run-check`.** `start-request` already builds the request,
  and the name is a literal. `run-check` would only pass its arguments on.
  `run-task` calls the helper, as in `outdated`.

Neither choice affects a requirement
([design, Use by the tasks](design.md#use-by-the-tasks)).

## 1. Helper (R1, R2, R3)

**1.1 — Add `launch/exit-status` and its test.** No prerequisite. Create both
files. The function follows [design, Interface](design.md#interface) and
[design, Behaviour](design.md#behaviour), with the argument order of D2. Only
the call of the starter is inside the handler (D5). The dereference is outside
it. The namespace needs no `:require`. Its docstring states the launch rule and
names no program.

The test binds `*out*` and `*err*` to separate writers and gives a starter that
records each request it receives. It uses a request that no task builds, to show
that the helper does not read it. The cases and their assertions are those of
[design, Tests](design.md#tests), one for each of AC1, AC2 and AC3. The AC1
stderr is exactly `Could not run <name>: denied\n`, and the AC3 comparison
uses `identical?`.

How the fake started program is built is for the implementation. It must give
`{:exit n}` or throw when dereferenced.

Risk: a test that passes for a wrong helper
(`mementum/memories/bb-task-test-seam.md`). Complete when
`bb test --nses hugoduncan.bb-task-lib.launch-test` passes, and when a
temporary move of the dereference into the handler makes the AC3 case fail.
Revert that change before the commit.

## 2. Use by the tasks (R1, R4)

Prerequisite for each step: 1.1. The steps do not depend on each other. Each
follows [design, Use by the tasks](design.md#use-by-the-tasks) for the request
and the name. Each is complete when the task's own test namespace passes with
no edit to it, and the source file has no `try`, no `Could not run` and no `@`
dereference of a program.

**2.1 — `vale`.** Require the helper. Remove `start-check`. `run-check` builds
the same request and gives the helper the command joined with spaces. The
`Invalid argument` and `No paths to check.` branches of `run-task` do not
change. `clojure.string` stays in use.

**2.2 — `outdated`.** Require the helper. Remove `start-antq`. `run-task`
gives the helper the result of `start-request` and the name `clojure`.
`babashka.process` stays, for `run`.

**2.3 — `lychee`.** Require the helper. Remove `start-lychee` and `run-check`.
`run-task` gives the helper the result of `start-request` and the name
`lychee`.

Risk: a docstring that still says that the function reports a failed start
itself. Correct the docstrings of the changed functions. Do not change the
docstring of a `run` function, which is text that a user reads (R4).

## 3. Verify and record (AC4, AC5)

**3.1 — Verify the whole.** Prerequisite: slice 2. Run `bb test`, `bb
clj-kondo` and `bb cljfmt`. Record in `implementation.md`:

- AC4: the totals of `bb test`, and that
  `git diff 838b205 -- test/hugoduncan/bb_task_lib/{vale,outdated,lychee}_test.clj`
  is empty.
- AC5: the result of an inspection of the four source files. `try`,
  `Could not run` and a dereference of a program occur only in `launch.clj`.
  The three tasks call `launch/exit-status`. `launch.clj` has no
  `System/exit`, no `:require`, and no literal text except `Could not run `
  and `: ` outside its docstrings.

**3.2 — Update `mementum/state.md`.** Prerequisite: 3.1. Change the
`:outdated` entry that says "Start and wait as in `vale.clj`", and the
`:lychee` entry that says that the code is repeated, so that both name the
helper. Add an entry for the helper beside that of the default-path
convention ([design, Notes that do not block](design.md#notes-that-do-not-block)).

## Evidence obligations

`implementation.md` did not exist when this plan was written, and the task has
no `requirements-questions.md` or `design-steps.md`. The task thus has no
recorded evidence obligation. None is due at plan, and none needs a step or a
MET or PLANNED entry. AC4 and AC5 are acceptance criteria. Step 3.1 produces
their evidence.

## Coverage review

| Source | Slice or step |
|---|---|
| R1, D1, D6 | 1.1 adds the one owner. 2.1–2.3 remove the copies. |
| R2, D2, D4, D5; AC1–AC3 | 1.1 |
| R3, D3, D7 | 1.1 for the function. 3.1 for the inspection. |
| R4, AC4 | 2.1–2.3, each with its unchanged test. 3.1 for the full suite. |
| AC5 | 3.1 |
| Scope: a test can supply the starter | 1.1 |
| `bb-process-launch-boundary` | 1.1, with the check that the AC3 case can fail. |
| `bb-task-test-seam` | 1.1. No step calls `run` in a test. |
| `AGENTS.md`, `λtask` | 1.1 and the inspection of 3.1. |
| Design note on `mementum/state.md` | 3.2 |

Not covered, as the design intends:

- The edit of `mementum/memories/bb-process-launch-boundary.md`. It belongs to
  knowledge extraction.
- The design's note that a name with a line break gives a diagnostic of more
  than one line. No check is added (D7).
