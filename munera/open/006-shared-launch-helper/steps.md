# Steps — Task 006: shared launch helper

Before step 1.1, create `implementation.md` for the append-only log. Follow
[plan.md](plan.md) in order. Commit after each step, with `bb test` passing.
Use [design.md](design.md) for the exact interface, output and statuses.

No evidence obligation is open, so no step cites one
([plan](plan.md#evidence-obligations)).

## 1. Helper

- [x] **1.1** Create `launch.clj` with the one public function
  `launch/exit-status` (request, program name, starter), and `launch_test.clj`.
  Catch only around the start, and dereference outside the handler. Test with
  recording fake starters and separately captured `*out*` and `*err*`: an
  `IOException` start with a name of more than one word (exact diagnostic,
  status 1), programs that end with 0, 1 and 3, and a wait exception that
  reaches the caller as the identical object. Each case has empty unexpected
  streams and one recorded request that is the given one. Confirm that the
  wait case fails when the dereference is moved into the handler, then
  revert. (R1, R2, R3; AC1, AC2, AC3)

## 2. Use by the tasks

- [x] **2.1** `vale.clj`: require the helper, remove `start-check`, and make
  `run-check` call the helper with the same request and the command joined
  with spaces. `bb test --nses hugoduncan.bb-task-lib.vale-test` passes with
  no edit to the test. (R1, R4)
- [x] **2.2** `outdated.clj`: require the helper, remove `start-antq`, and
  make `run-task` call the helper with the result of `start-request` and the
  name `clojure`. `bb test --nses hugoduncan.bb-task-lib.outdated-test`
  passes with no edit to the test. (R1, R4)
- [x] **2.3** `lychee.clj`: require the helper, remove `start-lychee` and
  `run-check`, and make `run-task` call the helper with the result of
  `start-request` and the name `lychee`.
  `bb test --nses hugoduncan.bb-task-lib.lychee-test` passes with no edit to
  the test. (R1, R4)

## 3. Verify and record

- [x] **3.1** Run `bb test`, `bb clj-kondo` and `bb cljfmt`. Record in
  `implementation.md` the totals of the suite, the empty diff of the three
  task tests against `838b205`, and the result of the source inspection of
  [plan, 3.1](plan.md#3-verify-and-record-ac4-ac5). (AC4, AC5)
- [x] **3.2** Update `mementum/state.md`: correct the `:outdated` and
  `:lychee` entries that describe the launch code as repeated, and add an
  entry for the helper.

## 4. Review corrections

- [x] **4.1** test-shaper-1 (Advisory): in `failed-start-test`, add a case
  whose starter throws an `ex-info`, and keep the `IOException` case. Confirm
  that only the new case fails when the catch is narrowed to
  `java.io.IOException`, then revert. (R2; D5)
