- EVIDENCE_OBLIGATION (due: implementation): Exercise the documented project entry externally on success and lint failure; check reports, status and actual test invocation. Source: requirements.md R4 acceptance.
- EVIDENCE_OBLIGATION PLANNED: Exercise the documented project entry externally on success and lint failure; check reports, status and actual test invocation. Step: steps.md item 4.2.

### Slice 1 verification

- `bb test --nses hugoduncan.bb-task-lib.launch-test`: 5 tests, 19 assertions.
- With the wait temporarily inside the start handler, the focused suite
  reported six assertion failures: wait exception identity and silence were
  lost for both exception types and through the status-only projection.
- After restoration, `bb test` passed: 99 tests, 903 assertions. Formatting
  and lint checks passed for both changed Clojure files.

### Slice 2 verification

- `bb test --nses hugoduncan.bb-task-lib.verify-test`: 4 tests, 39 assertions.
  `bb test`: 103 tests, 942 assertions. Formatting and lint passed for both
  new Clojure files.
- Step 2.4: ran `bb verify` from a temporary consumer with a local dependency
  on this checkout. Three `sh child.sh` commands recorded start/completion,
  argument count, directory and environment in an independent event file.
  The record alternated A complete, B complete, A complete, each preceded by
  its own start. Both A invocations received `a b` as one argument; B read a
  supplied stdin line and exited explicitly with zero. All three observed the
  consumer root and inherited environment marker.
- The final A signaled readiness via FIFO and waited for a release line on
  stdin. Before release, stdout contained only the first two tool outputs and
  numbered passes. After release, the final output, third pass and overall
  success appeared in order; stderr was empty and the status was 0. Readiness
  and exit waits were bounded and the temporary consumer was removed.

### Step 3.1 verification

- `bb test --nses hugoduncan.bb-task-lib.verify-test`: 5 tests, 51 assertions.
  `bb test`: 104 tests, 954 assertions. Formatting and lint passed for both
  changed Clojure files.

### Step 3.2 verification

- `bb test --nses hugoduncan.bb-task-lib.verify-test`: 7 tests, 64 assertions.
  `bb test`: 106 tests, 967 assertions. Formatting and lint passed.
- The real child alternated writes totaling just over 1 MiB per stream.
  Both captures matched byte for byte under the 15-second timeout.
- Review found no production change needed. The scanner visits each byte at
  most once for LF detection and once for matching. It holds only the current
  run count; the runner carries only the exit status across checks, not the
  completed result or its captures.

### Slice 4 verification

- `bb test --nses hugoduncan.bb-task-lib.verify-test` passed: 8 tests,
  76 assertions. `readme-consumer-test` ran `bb verify` from two fresh
  temporary project roots with a local dependency on this checkout.
  Compared the `readme-verify-entry` fixture with the final README snippet
  as Clojure data; the entries matched.
- Success: the independent start log recorded formatting, lint, tests in
  order. Stdout retained `src/a file.clj` and lint detail, then reported all
  three numbered passes and overall success. Stderr retained the lint
  warning, exit was 0, and the test-start file had exactly one entry.
- Lint failure: stdout retained the formatting pass and lint detail;
  stderr retained the lint warning, named lint with exit 1, and named tests
  as not run. Exit was 1, there was no overall success, the start log ended
  at lint, and the test-start file was absent.
- `bb test` passed: 107 tests, 979 assertions. Formatting and lint passed
  for the changed test file. Review confirmed no library code, standalone
  task registration or project policy changes.
- EVIDENCE_OBLIGATION MET: Exercise the documented project entry externally on success and lint failure; check reports, status and actual test invocation. Evidence: implementation.md#slice-4-verification, `readme-consumer-test` in `test/hugoduncan/bb_task_lib/verify_test.clj`.

## Review corrections — Material and Advisory

Supplied implementation, test, test-shape, documentation and code-shape reviews
of 7133f786218c638700aab2e2e70bb9183272b7d1 covered launch, preflight/order,
failure and exception boundaries, capture/progress and consumer adoption.
No uncommitted inputs or missed subjects reported; exception cases resolved
by inspection despite pack discovery limits. No correction blockers.

Checked README against preflight, three failure paths, both progress tests
and dual-stream capture with the slice 3 resource evidence. Temporary mutations
caught unordered input, wrong launch name, wrong counts and failed condensation
(on both streams); alternative punctuation and bracketed counts passed.
Restored production code. Launch + verify passed 13 tests/114 assertions;
`bb test` passed 107/998.

## Mechanical correction

Confirmed index-first definition and call. Launch + verify passed 13/114;
`bb test` passed 107/998. Both batches passed diff checks.

## Advisory follow-up — U5-01, task-test-review-03, test-shaper-04

Temporary classpath copies of verify.clj passed all eight verify tests with
`[1] formatting passed`, `2. lint unable-to-start`, `— exit: 1`, `{x2}`,
`[2 times]` and UTF-8 `(×2)` (including opaque output). Separate mutations
failed for negative exit, wrong occurrence, wrong count, an extra byte in
opaque output, stdout replayed on stderr and starting at the second check.
Direct probes rejected -1, 11 and 127 for 1 and missing, multiple or wrong
counts. Independent consumer start checks remain unchanged.

`bb test --nses hugoduncan.bb-task-lib.verify-test`: 8 tests/95 assertions.
`bb test`: 107/998, no failures or errors. cljfmt and clj-kondo passed.
