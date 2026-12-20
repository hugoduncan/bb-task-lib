# Steps — Task 002: Vale prose check

Before implementation, initialize `implementation.md` for the append-only
execution log. Follow [plan.md](plan.md) in order.
Run `bb test --nses hugoduncan.bb-task-lib.vale-test`
after each step. Use [design.md](design.md) for exact outputs and statuses.

## 1. Select paths

- [x] **1.1** Create `vale.clj` and `vale_test.clj`. Delegate private
  `effective-paths` to the shared resolver. Assert exact maps locally for `.`,
  filtered and empty defaults, and explicit paths including duplicates,
  missing names and spaces. Do not change the shared test helper. (R1, R5)

## 2. Decide whether to launch and return a status

- [x] **2.1** In `vale.clj`, route raw CLI arguments through validation, the
  path seam and at most one injected start. In `vale_test.clj`, verify first
  flag rejection before resolution, no start on empty results, exact task
  streams and statuses, independent overrides, one `:cmd`/`:inherit` map
  and unchanged child status. Test private functions, not `run`. Confirm the
  path seam no longer triggers an unused-private-var warning. (R1–R3, R5)
- [x] **2.2** Limit error handling to the starter call. Test a `denied`
  launch of `bundle exec vale` for the exact diagnostic without paths or
  trace, no retry and exit 1. Distinguish child exits from launch failure;
  verify resolver and wait exceptions propagate. (R3, R4)

## 3. Expose and verify `bb vale`

- [x] **3.1** Add both `run` arities in `vale.clj`, passing the real process
  starter and exiting with the private function's result. Register `vale`
  in `bb.edn`. Confirm `bb tasks` describes the check and `.` default. (R5, R6)
- [x] **3.2** Add subprocess checks in `vale_test.clj` with fake `vale` and
  `bundle` first on PATH. Verify the repository and consumer invocations in
  the [coverage table](plan.md#coverage-review), including exact argv and
  early exits. Compare stdout and stderr separately, byte-for-byte, for both
  commands at statuses 0–3, including a wrapper failure. Run `bb test`.
  (R1–R3, R5, R6)

## Authorised corrections

- [x] Observe entry to the real path seam for invalid arguments and a valid
  control (`task-test-review-01`, `test-shaper-01`,
  `review-task-implementation-01`, `code-shaper-01`).
- [x] Exercise launch failure with `IOException` (`task-test-review-02`).
- [x] Compare raw child stream bytes for both commands (`task-test-review-03`,
  `test-shaper-02`).
- [x] Check the Vale listing for meaning rather than exact wording
  (`review-task-implementation-02`, `task-test-review-04`, `test-shaper-03`).
- [x] Document Vale registration and behaviour for consumers (`review-task-docs-001`).
- [x] Extract nonempty-path execution from routing (`code-shaper-02`).
