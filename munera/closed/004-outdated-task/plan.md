# Plan — Task 004: `outdated`

Implement the [design](design.md) in four slices. Follow [steps.md](steps.md)
in order. Each slice adds one concept of the design with its own checks. The
task stays unregistered until its launch behaviour is tested.

No change to another task's code, to the shared helpers or to the
dependencies is necessary. `babashka.process` is built in.

## Artifacts

| Artifact | Change |
|---|---|
| `src/hugoduncan/bb_task_lib/outdated.clj` | New. Namespace `hugoduncan.bb-task-lib.outdated`, alias `outdated`. |
| `test/hugoduncan/bb_task_lib/outdated_test.clj` | New. Namespace `hugoduncan.bb-task-lib.outdated-test`. |
| `bb.edn` | The `outdated` entry. |
| `README.md` | A section for the task (slice 4). |
| `mementum/state.md` | The task's summary (slice 4). |
| `implementation.md` | Created before slice 1. Receives the results of AC7–AC10. |

Run `bb test --nses hugoduncan.bb-task-lib.outdated-test` after each step.
Tests use private functions through `@#'outdated/…` and never call `run`.

## 1. Start request (R2, R3, R5, R6)

**1.1 — Build the request.** Create both files. Add the default version as a
constant of the namespace, and a private pure function of the arguments and
the opts that returns the request of
[design, Start request](design.md#start-request-r2-r3-r5-r6). Make the EDN
string with the printer from a data structure.

Checks, on the function itself (AC5, and AC3 without a process):

- With no opts, the result is `{:cmd argv :inherit true}` and nothing else.
  Compare elements 1, 2 and 4–6 literally. Read element 3 back as EDN and
  compare it with the complete expected data, which has the version
  `2.11.1276`. A comparison of strings would depend on the printer's key order.
- With `:antq-version`, the request differs from the default one only in the
  version inside the EDN.
- The five arguments of AC3 follow `antq.core` as five elements. `nil` and
  `[]` give the same request, which ends at `antq.core`.

Complete when these pass. An unused-private-var lint warning can remain until
1.1's function has a caller in slice 2.

## 2. Launch (R4, R7)

**2.1 — Start, wait and return the status.** Prerequisite: 1.1. Add the launch
helper and a private task function of the arguments, the opts and a starter,
as [design, Launch](design.md#launch-r4-r7) describes. The exception handler
contains only the call of the starter. The code follows `vale.clj`; do not
extract a shared helper (`task-decisions.md`, Keep the launch code local).

Checks, with an injected starter and with the task's `*out*` and `*err*`
captured separately (AC6 unit surface, and R4 without a process):

- A starter that returns a child with status 0, 1 or 3: one start, the
  request of 1.1, no task output, and that status.
- A starter that throws `java.io.IOException`: one start, stderr exactly
  `Could not run clojure: <message>` and a newline, stdout empty, status 1.
- A child that throws on the wait: the same exception propagates, and stderr
  is empty.

Complete when these pass. The task function has no production caller until
`run` exists (design, Inherited conventions), and use through `@#'` in tests
does not count for lint. Its unused-private-var warning can thus remain until
3.1.

## 3. Expose and verify `bb outdated` (R1–R7)

**3.1 — Register.** Prerequisite: 2.1. Add both `run` arities per
[design, Inherited conventions](design.md#inherited-conventions-r1). Only `run`
calls `System/exit`. Its docstring describes `:antq-version` and the default.
Add the `outdated` entry to `bb.edn`. A subprocess test runs `bb tasks` and
checks the meaning of the `outdated` line, not its exact words (AC1).

Complete when this passes and lint reports no unused private var.

**3.2 — Verify the process boundary.** Prerequisite: 3.1. Add subprocess tests
with a fake `clojure` that is first on the `PATH` of the subprocess. The
[acceptance review](design.md#acceptance-review) gives the surface for each
criterion. The fake must:

- record each invocation such that two invocations differ from one, with its
  working directory and its arguments delimited by NUL;
- copy its stdin to a file;
- write stdout and stderr bytes that differ and include invalid UTF-8, and
  exit with a status that the test selects.

Cases:

| Criterion | Project | Case |
|---|---|---|
| AC2 | This repository; a temporary one with only `bb.edn` | No arguments. One invocation, in the project's directory, and the record ends at `antq.core`. |
| AC3 | Either | The five arguments. The record after `antq.core` is exactly those five. |
| AC4 | Either | Bytes on stdin, for each of the statuses 0, 1 and 3. Compare stdin, stdout and stderr as raw bytes, and the status. |
| AC5 | A temporary consumer with `(outdated/run {:antq-version …})` | The EDN in the record differs from the default only in the version. |
| AC6 | A temporary project, `PATH` without `clojure` | stderr is one line that starts `Could not run clojure: ` and has no stack trace; stdout is empty; the status is 1. |

The first four temporary projects can get the library by `:local/root`, as
`vale_test.clj` does. The AC6 project uses the arrangement that the design
checked for an empty `PATH`: a copy of `src`, a relative `:paths` entry, and
Babashka started by its absolute path (design, Acceptance review, second
check). The design did not check `:deps` resolution with that `PATH`.

Risks:

- Read the fake's records as bytes. `slurp` damages NUL
  (`mementum/memories/clojure-slurp-nul-mangling.md`).
- A temporary directory can have a symbolic link in its path, so the directory
  that the fake records can differ in spelling from the one that the test
  made. Compare real paths.
- The reason in the AC6 diagnostic comes from the operating system. Assert the
  prefix, not the complete line. Step 2.1 asserts the complete line.

Complete when `bb test` passes without network access and without antq.

## 4. Manual checks and records (AC7–AC10)

**4.1 — Check with antq.** Prerequisite: 3.1. Needs network access, Java and
the Clojure CLI. Do AC7–AC10 as `requirements.md` gives them, with the default
antq version, on temporary projects that load a copy of `src` through a
relative `:paths` entry (`task-decisions.md`, Load the library through
`:paths`). For AC7, compare checksums of both files before and after. The
AC10 project's `bb.edn` must not bring in its `deps.edn`.

Append one entry for each criterion to `implementation.md`: the tool versions,
the command, the status and the observed result. If the network or a tool is
not available, record that as an obstacle and leave the step open. Do not
replace these checks with the fake.

**4.2 — Document.** Prerequisite: 3.1. Add a `README.md` section, as task 002
did after its review: the registration, that all arguments go to antq, the
`:antq-version` opt and its default, that Java and the Clojure CLI are
necessary, and the `:local/root` limit of `requirements.md`, Known limits.
Update `mementum/state.md`. Finish with `bb test`.

## Evidence obligations

`implementation.md` did not exist when this plan was written, so the task has
no recorded evidence obligation. None is due at plan, and none needs a step.
AC7–AC10 are acceptance criteria; step 4.1 produces their evidence.

## Coverage review

This table shows where the plan covers each item, not that the implementation
meets it.

| Item | Slice |
|---|---|
| R1, AC1 | 3.1 |
| R2, AC2 | 1.1 (one request, no directory), 3.2 |
| R3, AC3 | 1.1, 3.2 |
| R4, AC4 | 2.1 (status, no output), 3.2 (streams) |
| R5, R6, AC5 | 1.1, 3.2 (consumer) |
| R7, AC6 | 2.1, 3.2 |
| AC7–AC10 | 4.1 |
| Inline alias; `:antq-version` | 1.1 |
| Start and wait; launch code stays local | 2.1 |
| `clojure` on `PATH`, no `:command` opt | 1.1 (literal first element), 3.2 (fake on `PATH`) |
| Manual checks through `:paths` | 4.1 |
| `project-decisions.md` | None to implement. |

The plan does not cover the signal and termination rows of the design's
failure table. They need no code: the status passes through, and the design
adds no mechanism.

## Decisions of this plan

- The namespace alias is `outdated`.
- The README section and the `mementum/state.md` update are in the plan. The
  design does not name them; they follow the project's practice and add no
  behaviour.
- The names of the private functions and the form of the fake are left to the
  implementation.

## Noted in the design, not blocking

- Design, Acceptance review, gives the way that the AC6 project loads the
  library (`:paths`) only in the checks at its end, and does not say whether
  `:local/root` would also work there. Step 3.2 uses the checked way.
- The design does not say how the AC6 test finds Babashka's absolute path.
  That is a routine choice.
- The design fixes the diagnostic's form but not the reason's text, so the
  subprocess test of AC6 can assert only the prefix.
