# Design — Task 006: shared launch helper

[requirements.md](requirements.md) governs this design.
[task-decisions.md](task-decisions.md) records the decisions (D1–D7) with their
alternatives. No evidence obligation was open at design: the task has no
`implementation.md`.

## Concepts

- **Launch helper.** One function in a new namespace,
  `hugoduncan.bb-task-lib.launch`. It owns the launch rule and nothing else
  (R1, R2, R3). It follows the precedent of `default_paths.clj`: one
  responsibility, one public function, its own test.
- **Start request.** The value that a task builds for the starter. The task owns
  its content. The helper passes it on and does not read it.
- **Program name.** The text that a task chooses for its diagnostic (R4).
- **Starter.** A function of one argument, the request. It returns a started
  program or throws. Each task's `run` supplies `babashka.process/process`, and a
  test supplies a fake.
- **Started program.** A value that gives a map with `:exit` when dereferenced,
  or throws.

The three tasks keep everything else: validation of arguments, selection of
paths, construction of the request, the choice of the name, and `System/exit`.

## Interface

`(launch/exit-status request program-name start-process)` returns an integer
status.

| Input | Type and domain | Trust |
|---|---|---|
| `request` | Any value. One, opaque, not inspected, copied or changed. | From the caller. |
| `program-name` | A string, already complete. One line is expected, but not checked. | From the caller. `vale` builds it from the project's `:command`. |
| `start-process` | A function of one argument. | From the caller. |

| Output | Range |
|---|---|
| Return value | 1 after a failed start. Otherwise the value under `:exit` of the dereferenced program, unchanged and unchecked. |
| Stderr | Nothing, or `Could not run <program-name>: <reason>` and one `\n`. It goes to the current binding of `*err*`. |
| Stdout | Nothing. |

The helper holds no collection and no state. Nothing is streamed or realised.

The reason is the exception's message, which is text from outside the library.
The helper prints it as it is. A nil message prints as the empty string, as
today.

## Behaviour

1. Call `start-process` once with `request`. Only this call is inside the
   handler. The handler catches `Exception`, as the three copies do.
2. If the call threw: write the diagnostic and return 1. Nothing is
   dereferenced.
3. Otherwise, outside the handler, dereference the result and return its
   `:exit`.

Invariants:

- The starter is called once for each call of the helper. There is no retry.
- The diagnostic appears only when the starter threw an `Exception`.
- The helper never calls `System/exit` and never writes to stdout.
- The helper has no knowledge of a specific program, task or consumer project.
  The only literal text in the diagnostic is `Could not run ` and `: `.

## Use by the tasks

Each task builds its request and name, and returns the helper's result as the
result of its private `run-task`.

| Task | Request | Program name |
|---|---|---|
| `vale` | `{:cmd (into command paths) :inherit true}`, as today | `command` joined with spaces |
| `outdated` | The result of `start-request`, as today | `"clojure"` |
| `lychee` | The result of `start-request`, as today | `"lychee"` |

`start-check`, `start-antq` and `start-lychee` are removed, with the diagnostic
and the dereference that follow them. No task then has a `try`, a
`Could not run` text or a dereference of a program.

The private functions that the existing tests reach stay, with the same names,
arguments and results: `run-task` in all three, `effective-paths` in `vale`, and
`start-request` in `outdated` and `lychee`. `run` and each `bb.edn` entry do not
change. Whether a task keeps a private function between `run-task` and the
helper (`run-check` in `vale` and `lychee`) is for the plan to decide. Neither
choice affects a requirement.

`vale` and `lychee` validate and select paths before they call the helper.
`outdated` has no validation, and builds its request from the arguments
directly. The helper does not depend on either.

## Failure semantics

| Condition | Detected by | Policy | Seen by the user |
|---|---|---|---|
| The starter throws an `Exception` | Helper | Report in the return value: diagnostic, status 1 | The diagnostic on stderr, and exit 1 |
| The program ends with a status that is not 0 | Nobody | Pass the status through | The program's own output and status |
| The dereference throws | Nobody | Propagate the identical exception | What Babashka prints for an uncaught exception, as today |
| The starter throws an `Error` that is not an `Exception` | Nobody | Propagate | As today |
| The started program has no `:exit`, or the starter returns a value that cannot be dereferenced | Nobody | Outside the domain. No check. The task then fails in `System/exit` or in the dereference, as today | As today |
| Exception before the helper is called (path selection, request construction) | Nobody | Propagate. Not the helper's concern | As today |

There is no recovery strategy. The helper does not retry, clean up or stop a
program. It does not check its inputs. This library's own code calls it, and
content from the project or the command line, such as `vale`'s `:command`, passes
through unchecked. A check would add a diagnostic that the requirements do not
have.

## Tests

`launch_test.clj` tests the helper directly with fake starters, in the unit-test
JVM. That is safe because the helper does not exit the process. It binds `*out*`
and `*err*` to writers and records each request that the starter receives.

| Criterion | Test of the helper |
|---|---|
| AC1 | A starter that throws `java.io.IOException` with the message `denied`, and a name of more than one word. Assert stderr exactly, empty stdout, the result 1, and one recorded request that is the given request. |
| AC2 | Starters whose programs end with 0, 1 and 3. Assert each result, empty stdout and stderr, and one recorded request each time. |
| AC3 | A program that throws on dereference. Assert that the caught exception is identical to the thrown one, that stdout and stderr are empty, and one recorded request. |

No subprocess test is added for the helper. An injected starter cannot prove
stream inheritance or exit wiring. The existing `bb <task>` tests of the three
tasks prove stdout, stderr and the exit status through the helper, and those of
`outdated` also prove stdin. AC4 keeps them unchanged.

## Coverage

| Source | Supported by |
|---|---|
| R1 | One namespace, one function. The three copies and their diagnostics and dereferences are removed. |
| R2 | Interface and Behaviour: three outcomes, one call, unchanged request. |
| R3 | Invariants: no `System/exit`, no specific name. Opaque request and caller-supplied name. |
| R4 | Use by the tasks: same requests, same names, same handler scope, same exception class, same stream, `run` unchanged. |
| Behaviour relied on | The helper only calls the starter and dereferences. It configures no stream. |
| AC1–AC3 | Tests. |
| AC4 | The functions that the tests reach keep their names, arguments and results. The texts and statuses are the same. |
| AC5 | Use by the tasks, and Invariants. Checked by inspection. |
| Scope: a test can supply the starter | `start-process` is an argument. |
| Scope: exclusions | No other task changes. No retry, timeout or hook. No shared test code for fake programs. |
| `bb-process-launch-boundary` | Handler around the start only. Dereference outside. `:exit` unchanged. |
| `bb-task-test-seam` | `run` is not called in tests. The helper and `run-task` are. |
| `AGENTS.md`, `λtask` | The helper names nothing of a project. |

All criteria are covered, and no design choice blocks planning.

## Notes that do not block

- The helper's contract permits any name. A name with a line break would give a
  diagnostic of more than one line. Only `vale` can pass such a name, from a
  project's own `:command`, and it can do so today.
- `mementum/memories/bb-process-launch-boundary.md` tells a reader to write the
  handler in each pass-through task. After this task it should point to the
  helper. That edit belongs to knowledge extraction, not to this design.
- `mementum/state.md` says that the launch code is repeated and that a shared
  helper would be a task of its own. It also describes `outdated`'s launch code
  as that of `vale.clj`. The implementation must update both entries.

Ready to plan.
