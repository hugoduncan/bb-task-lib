# Plan — Task 002: Vale prose check

Implement the [design](design.md) in three slices, each with its own checks.
Follow [steps.md](steps.md) in order. Keep the task private until its exit
and output behaviour is tested. No changes to the shared resolver, test
helper or dependencies are needed.

## 1. Select paths (R1, R5)

**1.1 — Establish the path seam.** Task 003's resolver is already available.
Create `src/hugoduncan/bb_task_lib/vale.clj` (`hugoduncan.bb-task-lib.vale`,
alias `vale`) and `test/hugoduncan/bb_task_lib/vale_test.clj`
(`hugoduncan.bb-task-lib.vale-test`, alias `vale-test` if required).
Implement private `effective-paths` per design outcome 2, delegating to
`default-paths/resolve-paths`. Its input is already validated; slice 2 owns
that precondition.

Check exact result maps through `@#'vale/effective-paths`. Use local assertions:
`seam-test-utils` would impose the wrong built-in defaults. Check `.` from the
repo root, temporary existing and missing defaults, all missing and explicitly
empty defaults, and explicit paths with duplicates, missing names and spaces.
Only defaults should be filtered. Run the Vale tests after this and each
subsequent change (`bb test --nses hugoduncan.bb-task-lib.vale-test`).

## 2. Decide whether to launch and return a status (R1–R5)

Extend `vale.clj` and `vale_test.clj` in both steps. Exercise the private task
function with raw arguments, opts and an injected starter, never `run`.
Capture task stdout and stderr separately. Once routing uses the path seam,
check lint to confirm the interim unused-private-var warning is gone.
Use the exact stream, newline and
status expectations in [design outcomes 1–4](design.md#task-decisions-and-outcomes).

**2.1 — Route arguments to zero or one start.** With 1.1 available, validate
raw CLI arguments before calling the seam. Cover both early returns and the
successful path through dereferencing the starter's result. Record the single
options map supplied to the fake starter and return a dereferenceable exit
map. Verify:

- `doc --help -x` and `-x` reject only the first offending argument. Include
  `-` and `--`. Observe zero resolver calls as well as zero starts; use defaults that throw when read
  for the option-only cases rather than replacing the resolver. A missing
  start alone cannot establish validation order.
- With no CLI arguments, test all-missing defaults and `:default-paths []`.
  Assert zero starts, the no-path message and status 0 for both.
- For nonempty paths assert one `:cmd` vector, `:inherit true`, no task output
  and the returned child status. Check each override independently and both
  together. Configured elements are not CLI inputs. Preserve argument boundaries
  without shell parsing or the two-argument process form.

**2.2 — Isolate launch failure.** With the successful flow in place, handle
exceptions only at the starter call. For `bundle exec vale` and an appended
path, throw `denied` from the starter. Assert one attempt, status 1, empty
stdout and exactly `Could not run bundle exec vale: denied\n` on stderr.
Contrast a child returning 1 or 2 and a result throwing on dereference. Check
that wait and path-resolution exceptions propagate unchanged, with no
launch diagnostic. The successful-start tests from 2.1 already cover
child exits 1 and 2 with empty task streams.

## 3. Expose and verify `bb vale` (R1–R3, R5, R6)

**3.1 — Wire the public boundary.** After 2.2, add both `run` arities in
`vale.clj` per [project conventions](design.md#project-conventions-r1-r5-r6).
Supply `*command-line-args*`, opts and `babashka.process/process`; only `run` calls `System/exit`.
Register `vale` in `bb.edn` with `:requires`, `:task` and `:doc`. Confirm
`bb tasks` advertises the prose check and `.` default with a subprocess
listing test. Cover absent CLI arguments (`nil`) at the private task seam.

**3.2 — Verify the actual process boundary.** Extend `vale_test.clj` to run
`bb vale` as a subprocess against the repository registration and a temporary
consumer `bb.edn` using the library's absolute local root for overrides. Put
fake `vale` and `bundle` executables first on the subprocess PATH. Record each
invocation and individual arguments separately from the two output streams.
Use the consumer working directory to control whether `doc` exists.

Check the [acceptance examples](design.md#acceptance-review) below. For both
commands compare distinct stdout and stderr byte-for-byte and inspect the
actual status for 0, 1, 2 and 3. Include a failure emitted by `bundle` itself.
A fake starter alone cannot prove stream inheritance or `System/exit` wiring.
Finish with `bb test`; no installed Vale, wrapper or `.vale.ini` is required.

## Coverage review

Numbers follow the [requirements' acceptance criteria](requirements.md#acceptance-criteria)
in order. This maps planned evidence, not completed tests.

| Criterion | Implementation and verification |
| --- | --- |
| 1. Listing and `vale .` | 1.1 default, 2.1 argv, 3.1–3.2 registration and real invocation |
| 2. `["doc" "missing"]` defaults | 1.1 filtering, 2.1 early return, 3.2 `vale doc` versus no start |
| 3. Explicit paths replace those defaults | 1.1 precedence, 2.1 and 3.2 `missing` and `my notes.md` as two arguments |
| 4. Reject first flag | 2.1 ordering and diagnostics, 3.2 CLI forwarding and exit 2 |
| 5. Command override alone | 2.1 and 3.2 `bundle exec vale .` |
| 6. Child streams/status versus failed launch | 2.1–2.2 starter and wait boundary, 3.2 both command matrices |

All six requirements and the [task](task-decisions.md) and [project](project-decisions.md)
decisions are covered. No blocking ambiguity. The private task function name
and fake executable format are implementation choices. Malformed opts are
outside the caller contract; do not add validation policy, installation,
wrapper inspection, configuration discovery or lint rules.
