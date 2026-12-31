# Task 008 — Implementation checklist

Work in [plan](plan.md) order. Each item builds on the preceding one. Run
focused tests as you go and `bb test` at each slice boundary. Check items
only after verification. Use the [design witnesses](design.md#design-review--acceptance-witnesses)
and the [test boundary](../../../mementum/memories/bb-task-test-seam.md).

## 1. Shared launch result (D2, R3)

- [x] 1.1 Add `launch/result` in `launch.clj` and project `exit-status` from
  it. Extend `launch_test.clj` to prove one unchanged request, one wait on a
  started child, the complete map including streams for exits 0, 1 and a
  different nonzero code, and nil with one existing diagnostic only on a
  failed start. Keep old status and standalone tests passing unchanged.
- [x] 1.2 Contrast `IOException` and `ex-info` at start with each at wait.
  Assert wait exception identity and silence. Temporarily move dereference
  inside the handler; confirm the wait test fails, restore and rerun green.

## 2. Ordered execution and stopping (D1–D3, R1/R3)

- [x] 2.1 Add `verify.clj` and `verify_test.clj`. Start private `run-task`
  with an injected starter. Realise and validate once before execution per
  [Project entry](design.md#project-entry-r1-r4-d1).
  With a recording starter, reject an empty sequence and malformed last maps
  (name, command or token, progress declaration, extra key). Expect status 2,
  field and applicable one-based position on stderr, and no start. Allow
  repeated names and commands, lazy finite input and empty trailing arguments.
- [x] 2.2 Run validated checks through `launch/result` and wire public `run`
  to the real starter and exit. Check exact shell-free requests, inherited
  context and stdin, separate `:bytes` captures and per-stream replay. Observe
  one wait, output and numbered stdout pass before each advance, overall
  success only after the final pass and return 0. Check empty and unterminated
  output. Let realisation and reporting exceptions escape without advancing.
- [x] 2.3 Implement the stopping paths in `run-task` and test them in
  `verify_test.clj`. After formatting passes, contrast lint exit 1 with
  diagnostics on both streams, a missing executable and a started
  wrapper reporting a missing tool with a distinct nonzero code.
  Assert earlier pass, exact status, numbered stderr failure
  with child code or unable-to-start and one launch reason, then numbered
  `not run` lines for tests and another remaining check in order. No retry,
  later start or overall success. Inject a throwing wait; assert identity,
  no launch diagnostic, further start or success.
- [x] 2.4 Run a temporary consumer via `bb verify` with real A, B, A children.
  Record starts, completions and received arguments outside the report. Check
  alternation, a spaced argument, project directory, environment and stdin,
  and continuation after an explicit exit zero. Hold the final A open, inspect
  output for no overall success, then release and check three identifiable
  passes, final success and status 0. Bound waits and clean up on failure.

## 3. Successful progress runs (D3–D4, R2/R3)

- [x] 3.1 Add the success-only byte scan in `verify.clj`. In `verify_test.clj`
  compare 10 and 1,000 declared LF progress lines split by a warning, with
  a changed path on the other stream. Reverse streams. Expect two routine
  lines showing the text and correct run counts at either size, with warning
  and path intact on their original streams.
- [x] 3.2 Compare raw bytes for singletons, near matches, CRLF, partial lines,
  unknown bytes and undeclared output. Repeat with declared progress before
  lint fails: retain every byte on both streams. Exercise simultaneous outputs
  larger than pipe buffers under a test timeout. Inspect for linear work,
  no line collection or history, and release of each capture after reporting.

## 4. Project adoption (D1, D4, R4)

- [x] 4.1 Extend README.md under “Combine checks with `bb verify`” with the
  design's optional `verify/run` entry for formatting, lint and tests. Retain
  the shell example and path caveat. Explain project control of commands,
  repairs and runner, and CI use of the root command's status. Omit
  `:progress-line` unless the text is routine on both streams and cannot
  be a diagnostic or part of a changed path. Leave standalone entries alone.
- [x] 4.2 **R4 evidence obligation** ([implementation.md](implementation.md),
  [R4 acceptance](requirements.md#r4--show-optional-adoption)): Exercise the
  documented project entry externally on success and lint failure; check
  reports, status and actual test invocation. Run `bb verify` from a temporary
  project root with the exact README entry and controlled tasks. Record starts
  independently, using a fresh test-start marker per run. Capture stdout and
  stderr separately. On success verify order, retained warnings and changed
  paths, three passes, overall success, exit 0 and one test invocation. On lint
  failure verify formatting passed, both lint streams, failed name and code,
  tests named not run, no success, matching nonzero exit and no test start.
  Append the command, fixture reference and both observations to
  `implementation.md`; append `EVIDENCE_OBLIGATION MET` pointing to that
  evidence when checking this item.
- [x] 4.3 Run the full `bb test` suite including unchanged standalone tests.
  Check the diff for project policy or task registration changes and confirm
  the recorded R4 evidence matches the final README entry.

## Review corrections

- [x] Material review-task-implementation-U2-01: normalize check maps before lookup.
- [x] Material task-test-review-01, test-shaper-01, code-shaper-U4-M1: retain declared lint progress in the failure fixture.
- [x] Advisory task-test-review-02, test-shaper-02: reject a nonempty set independently of emptiness.
- [x] Advisory test-shaper-03: distinguish lint-tool from lint on failed start.
- [x] Advisory review-task-implementation-U5-01, task-test-review-03, test-shaper-04: separate report information from literal child output across seven tests.
- [x] Advisory review-task-docs-01: explain whole-input preflight.
- [x] Advisory review-task-docs-02: distinguish launch and command statuses.
- [x] Advisory review-task-docs-03: explain successful progress runs and failure replay.
- [x] Advisory review-task-docs-04: describe per-check buffering and memory.
- [x] Mechanical code-shaper-U2-01: put index before check in check-status and its call.
- [x] Advisory follow-up (review-task-implementation-U5-01, task-test-review-03,
  test-shaper-04): verify punctuation and count variants, signed exits and
  exact child bytes separately from UTF-8 reports; run negative witnesses and suite.
