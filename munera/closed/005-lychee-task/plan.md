# Plan — Task 005: `lychee`

Implement the [design](design.md) in four slices. Follow [steps.md](steps.md)
in order. Slices 1 and 2 add the design's concepts with their unit checks.
The task stays unregistered until its launch behaviour is tested.

No change to another task's code, to the shared path helper or to the
dependencies is necessary. `babashka.process` is built in.

## Artifacts

| Artifact | Change |
|---|---|
| `src/hugoduncan/bb_task_lib/lychee.clj` | New. Namespace `hugoduncan.bb-task-lib.lychee`, alias `lychee`. |
| `test/hugoduncan/bb_task_lib/lychee_test.clj` | New. Namespace `hugoduncan.bb-task-lib.lychee-test`. |
| `bb.edn` | The `lychee` entry. |
| `README.md` | A section for the task (slice 4). |
| `mementum/state.md` | The task's summary (slice 4). |
| `implementation.md` | Created before slice 1. Receives the results of AC9 and AC10. |

Run `bb test --nses hugoduncan.bb-task-lib.lychee-test` after each step. Tests
use private functions through `@#'lychee/…` and never call `run`. The code
follows the structure of `vale.clj`; do not extract a shared launch helper
(`task-decisions.md`, Keep the launch code local).

## 1. Start request (R2, R3)

**1.1 — Build the request.** Create both files. Add the built-in options as
one constant vector of the namespace, and a private pure function of the opts
and the selected paths that returns the request of
[design, Start request](design.md#start-request-r2-r3).

Checks, on the function itself:

- With no opts and the path `.`, the result is exactly
  `{:cmd ["lychee" "--offline" "--include-fragments" "."] :inherit true}`. It
  has no `:dir` key.
- With `:default-options ["--exclude" "a b"]` and two paths, of which one has
  a space, the vector is `lychee`, those two options and those two paths. It
  has no built-in option (AC4 unit surface).
- With `:default-options []`, the vector is `lychee` and the paths.
- `:default-paths` in the opts does not change the result: this function does
  not read it.

Complete when these pass. An unused-private-var lint warning can remain until
the function has a caller in 2.1.

## 2. Task function (R4–R7)

**2.1 — Select paths, launch and return the status.** Prerequisite: 1.1. Add
the path selection that delegates to `default-paths/resolve-paths` with the
built-in default `["."]`, the launch helper, and a private task function of
the arguments, the opts and a starter. See
[design, Path selection](design.md#path-selection-r4) and
[design, Launch](design.md#launch-r6-r7). The exception handler contains only
the call of the starter.

Checks, with an injected starter that records its requests, and with the
task's `*out*` and `*err*` captured separately:

- No arguments and no opts: one start, the request of 1.1 for `.`, no task
  output, and the child's status. Repeat for the statuses 0, 1, 2 and 3.
- `:default-paths` with one path present and one absent, in a temporary
  directory: the request has the built-in options and only the present path.
- Default paths that are all absent, and `:default-paths []`: stdout is
  `No paths to check.` and a newline, stderr is empty, the status is 0, and
  there is no start.
- Explicit paths that include an absent one and one with a space, with both
  opts set: the request has the project's options and exactly the explicit
  paths, in order.
- A starter that throws `java.io.IOException`: one start, stderr exactly
  `Could not run lychee: <message>` and a newline, stdout empty, status 1
  (AC8 unit surface).
- A child that throws on the wait: the same exception propagates, and stderr
  is empty.

Complete when these pass. The task function has no production caller until
`run` exists, so its unused-private-var warning can remain until 3.1.

**2.2 — Reject options on the command line.** Prerequisite: 2.1. Add the
validation of [design, Argument validation](design.md#argument-validation-r5)
as the first action of the task function.

Checks, on the task function:

- `["doc" "--offline" "-x"]`, `["-x"]`, `["-"]` and `["--"]`: stderr is
  `Invalid argument: <first invalid>` and a newline, stdout is empty, the
  status is 2, and there is no start.
- The same result with `:default-paths` that are all absent (AC6, second
  part).
- The words `check` and `fix` are paths and reach the request.

These checks show that nothing starts. They do not show that validation runs
before path selection, because explicit arguments never give the no-paths
result. Only a count of the calls of the path seam shows the order
(`vale_test.clj`, `invalid-arguments-test`). The design permits that check
and does not require it, so it is left to the implementation.

Complete when these pass and the checks of 2.1 still pass.

## 3. Expose and verify `bb lychee` (R1–R7)

**3.1 — Register.** Prerequisite: 2.2. Add both `run` arities per
[design, Inherited conventions](design.md#inherited-conventions-r1). Only `run`
calls `System/exit`. Its docstring has the content of
[design, Documentation](design.md#documentation). Add the `lychee` entry to
`bb.edn`, with the `:doc` that the design describes. A subprocess test runs
`bb tasks` and checks the meaning of the `lychee` line, not its exact words
(AC1).

Complete when this passes and lint reports no unused private var.

**3.2 — Verify the process boundary.** Prerequisite: 3.1. Add subprocess tests
with a fake `lychee` that is first on the `PATH` of the subprocess. The
[acceptance review](design.md#acceptance-review) gives the surface for each
criterion. The fake must:

- record each invocation such that two invocations differ from one, with its
  working directory and its arguments delimited by NUL, in files apart from
  its output;
- write stdout and stderr bytes that differ and include invalid UTF-8, and
  exit with a status that the test selects.

Cases:

| Criterion | Project | Case |
|---|---|---|
| AC2 | A temporary consumer with `(lychee/run)` | No arguments. One invocation, in the project's directory, with exactly `--offline`, `--include-fragments` and `.`. |
| AC3 | The same | `missing 'my notes.md' check`; `missing` does not exist. The record is the two built-in options and then those three paths. |
| AC4 | Consumers with `{:default-options ["--exclude" "a b"]}` and with `{:default-options []}` | No arguments. The records are `--exclude`, `a b`, `.` and only `.`. |
| AC5 | A consumer with `{:default-paths ["doc" "missing"]}` | With `doc` present: the two built-in options and `doc`. With neither present: stdout `No paths to check.` and a newline, stderr empty, status 0, no record files. |
| AC6 | The AC2 consumer, and the AC5 consumer with neither path present | `doc --offline -x`. stderr is only `Invalid argument: --offline` and a newline, stdout is empty, the status is 2, and there are no record files. |
| AC7 | Any consumer | For each of the statuses 0, 1, 2 and 3, compare stdout and stderr as raw bytes, and the status. |
| AC8 | A temporary project, `PATH` an empty directory | stderr is one line that starts `Could not run lychee: ` and has no stack trace; stdout is empty; the status is 1. |

The consumers for AC2–AC7 get the library by `:local/root`, as
`vale_test.clj` does. The AC8 project uses the arrangement of
`mementum/memories/bb-task-test-seam.md`: a copy of `src`, a relative `:paths`
entry, and Babashka started by its absolute path.

Risks:

- Read the fake's records as bytes. `slurp` damages NUL
  (`mementum/memories/clojure-slurp-nul-mangling.md`).
- A temporary directory can have a symbolic link in its path, so the directory
  that the fake records can differ in spelling from the one that the test
  made. Compare real paths.
- If Babashka fails before the fake starts, the record files do not exist.
  Return nil for them and put the status and stderr in the assertion message.
- The reason in the AC8 diagnostic comes from the operating system. Assert the
  prefix, not the complete line. Step 2.1 asserts the complete line.
- A real `lychee` can be on the developer's `PATH`. The fake must precede it,
  and the AC8 `PATH` must not include it. An empty directory ensures this.

Complete when `bb test` passes without network access and without lychee.

## 4. Manual checks and records (AC9, AC10)

**4.1 — Check with lychee.** Prerequisite: 3.1. Needs a real `lychee` on
`PATH`. On a temporary project that registers `(lychee/run)`, do AC9 and AC10
as `requirements.md` gives them. For the web link, use a local port on which
nothing listens. For AC9, compare a checksum of the document before and after
the run. Keep the document out of hidden and Git-ignored locations, because
lychee skips them for `.`.

Append one entry for each criterion to `implementation.md`: the lychee
version, the command, the status and the observed result. If lychee is not
available, record that as an obstacle and leave the step open. Do not replace
these checks with the fake.

**4.2 — Document.** Prerequisite: 3.1. Add the `README.md` section with the
content of [design, Documentation](design.md#documentation). Do not add
`lychee` to the README's "Path-taking tasks" list: that section states the
default `["src" "test"]`. Update `mementum/state.md`. Finish with `bb test`.

## Evidence obligations

`implementation.md` did not exist when this plan was written, and the task
has no `requirements-questions.md` or `design-steps.md`. The task thus has no
recorded evidence obligation. None is due at plan, and none needs a step or a
MET or PLANNED entry. AC9 and AC10 are acceptance criteria; step 4.1 produces
their evidence.

## Coverage review

This table shows where the plan covers each item, not that the implementation
meets it.

| Item | Slice |
|---|---|
| R1, AC1 | 3.1 |
| R2, AC2, AC3 | 1.1 (vector, no directory), 2.1 (one start), 3.2 |
| R3, AC4 | 1.1, 3.2 |
| R4, AC5 | 2.1, 3.2 |
| R5, AC6 | 2.2, 3.2 |
| R6, AC7 | 2.1 (status, no output), 3.2 (streams) |
| R7, AC8 | 2.1, 3.2 |
| AC9, AC10 | 4.1 |
| No subcommands (`task-decisions.md`) | 2.2 (`check` and `fix` are paths), 3.2 (AC3) |
| Built-in defaults; options replaced, not merged | 1.1, 2.1 |
| Command line of paths only | 2.2 |
| Launch code stays local; start and wait; status 1 | 2.1 |
| No `:command` opt; `lychee` on `PATH` | 1.1 (literal first element), 3.2 (fake on `PATH`) |
| Docstring and README content | 3.1, 4.2 |
| `project-decisions.md` | None to implement. |

The plan does not cover these parts of the design with a check. They need no
code, because the design adds no mechanism for them:

- The signal row of the failure table: the status passes through.
- The two in-domain cases of the opts (a default path that starts with `-`, a
  default option without its value) and a `nil` opt value: the task does not
  inspect them.
- Inheritance of stdin: `:inherit true` gives it, and no criterion observes
  it.

## Decisions of this plan

- The namespace alias is `lychee`.
- Argument validation is its own step (2.2) after the launch step. The design
  fixes the run-time order, not the order of construction, and 2.2 puts the
  validation first in the task function.
- The `mementum/state.md` update is in the plan. The design does not name it;
  it follows the project's practice and adds no behaviour.
- The names of the private functions, the form of the fake and the number of
  temporary projects are left to the implementation.

## Noted in the design, not blocking

- The design's AC8 surface says "a `PATH` that has no `lychee`" and does not
  say how that project loads the library. Step 3.2 uses the arrangement of
  `bb-task-test-seam.md`, which task 004 also used.
- The reason in the diagnostic is the exception's message, which the operating
  system supplies. The subprocess test of AC8 can thus assert only the prefix.
- The design's AC6 surface makes the unit check that the path helper is not
  reached optional ("can also"). Step 2.2 leaves it to the implementation.
- The design does not say which project the AC2 subprocess uses. A temporary
  consumer makes the directory check exact.
- The design does not say how AC9 gets a port that refuses connections. That
  is a routine choice.
- The design's own "Noted, not blocking" items stay as they are.
