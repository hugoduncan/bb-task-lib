# Task 008 — Plan for optional project verification

Implement the [design](design.md) in the order below. The [checklist](steps.md)
pairs each change with its checks. Source and test filenames are relative to
`src/hugoduncan/bb_task_lib/` and `test/hugoduncan/bb_task_lib/` respectively.
Use `bb test` throughout. Only a subprocess may call the exiting `run`.

## 1. Distinguish a failed start from a completed command

In `launch.clj`, move the existing start and wait rule into `launch/result`.
Keep the request opaque. Let `exit-status` project the result for existing
callers. Verification needs the whole map: both a missing program and a child
can yield status 1. Neither status nor output text identifies a failed start.

Extend `launch_test.clj` alongside the existing tests. Check the map and nil
outcomes directly. Use the [launch rule](../../../mementum/memories/bb-process-launch-boundary.md)
to test where the exception handler ends, including the deliberate wait-test
mutation in step 1.2. Keep the standalone tasks and their tests unchanged.

## 2. Run named checks in order and stop on failure

With slice 1 in place, add `verify.clj` (`hugoduncan.bb-task-lib.verify`,
`verify`) and `verify_test.clj` (`hugoduncan.bb-task-lib.verify-test`,
`verify-test`). Keep `run` limited to supplying `babashka.process/process`
and exiting. In private `run-task`, validate the entire project input before
launching. A malformed tail must neither allow earlier side effects nor leave
an unnamed check in a failure report.

Walk the validated checks by position. Submit one unchanged argument vector
at a time to `launch/result` with the executable as diagnostic name. Inherit
project context and stdin; request concurrent, separate byte captures. Apply
the [outcome table](design.md#one-check-at-a-time-r1-r3-d2d3) before advancing.
Start with full replay on both success and failure. Keep helper lines separate
from unterminated bytes and flush text and byte writes in report order within
each stream. Use explicit output streams in the private runner so tests can
observe raw writes and reporting exceptions. Release the current result
before starting another check.

Use injected starters to observe requests, waits, reports and short circuits
without calling `System/exit`. Complement them with real child processes in a
temporary project: independent event records reveal execution order, while
raw stream captures reveal any loss or reordering within a stream. Use a
bounded handshake rather than a sleep to inspect the last check in progress.

## 3. Shorten only declared progress on success

Change only the successful replay path in `verify.clj`. Scan each capture
independently for consecutive complete matches under [Output per occurrence](design.md#output-per-occurrence-r2-r3-d3d4).
Compare bytes rather than decoding and re-encoding tool output. Count a run
without collecting its lines. In `verify_test.clj`, compare the two progress
sizes and both stream assignments; use the same data on failure to detect
premature filtering. Run a real child that alternates writes exceeding pipe
capacity on both streams; bound the verification process and compare both
captures byte for byte. Review slices 2–3 together for linear work and storage
bounded by the checks and the largest capture, not cumulative output.

## 4. Demonstrate optional adoption and CI status

After slice 3, extend [the README example](../../../README.md#combine-checks-with-bb-verify)
alongside the shell alternative. Do not register a repository task or set
library defaults. Exercise the published entry itself in a temporary consumer
using this checkout and controlled child tasks. Observe the outer process
and independent child records, not just the verifier's claims. Step 4.2 owns
the outstanding [R4 evidence](implementation.md); a simulated starter or
`bb tasks` listing cannot establish that the documented wiring works. Keep
the subprocess fixture in `verify_test.clj` as regression coverage and
compare its entry with the final README example.

## Coverage review

| [Acceptance](requirements.md) and [decisions](task-decisions.md) | Slices and decisive observations |
|---|---|
| R1, D1 | 2: full validation, repeated A/B/A with intact arguments, alternating starts and completions, no early success. 4: real project entry. |
| R2, D3–D4 | 2–3: retain both streams, compare counts, warnings and paths, preserve unknown bytes. 4: explain when not to condense. |
| R3, D1–D3, task 006 launch invariants | 1: start versus wait and compatibility. 2: distinguish all outcomes, status and untouched suffix. 3: full failure replay even with progress declared. 4: external lint failure. |
| R4, inherited project neutrality and standalone behaviour | 1 and 4: regression suite, optional example, CI exit and independent test-start evidence. |

No uncovered criteria or blocking choices. Report wording and count notation
are implementation details; check the required information, destinations and
order rather than prescribing punctuation. No cross-stream ordering, live
output, tool-specific classification, hooks, commits or consumer migration
are part of the helper.
