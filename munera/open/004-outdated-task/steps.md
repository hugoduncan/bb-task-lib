# Steps — Task 004: `outdated`

Before step 1.1, create `implementation.md` for the append-only log. Follow
[plan.md](plan.md) in order. Run
`bb test --nses hugoduncan.bb-task-lib.outdated-test` after each step. Use
[design.md](design.md) for the exact request, output and statuses.

## 1. Start request

- [x] **1.1** Create `outdated.clj` and `outdated_test.clj`. Add the default
  version constant and the private pure function that returns the start
  request. Test the function directly: the complete default request with the
  EDN read back, only the version changed by `:antq-version`, the five
  arguments of AC3 as five elements, and `nil` the same as `[]`. (R2, R3, R5,
  R6; AC3, AC5)

## 2. Launch

- [x] **2.1** Add the launch helper and the private task function with an
  injected starter. Catch only around the start. Test statuses 0, 1 and 3
  with no task output, an `IOException` start with the exact diagnostic and
  status 1, and a wait exception that propagates with no diagnostic. The
  task function's unused-private-var lint warning can remain until 3.1. (R4,
  R7; AC6)

## 3. Expose and verify `bb outdated`

- [x] **3.1** Add both `run` arities with the docstring for `:antq-version`.
  Register `outdated` in `bb.edn`. Test that `bb tasks` lists it with a
  description. Confirm that lint reports no unused private var. (R1; AC1)
- [x] **3.2** Add subprocess tests with a fake `clojure` first on `PATH`, for
  the cases in the [plan's table](plan.md#3-expose-and-verify-bb-outdated-r1r7):
  one invocation in the current directory with and without `deps.edn`, the
  five arguments, stdin, stdout, stderr and the statuses 0, 1 and 3 as raw
  bytes, the consumer `:antq-version`, and a `PATH` without `clojure`. Run
  `bb test`. (R2–R7; AC2–AC6)

## 4. Manual checks and records

- [x] **4.1** With network access and the default antq version, do AC7, AC8,
  AC9 and AC10 on temporary projects that load a copy of `src` through a
  relative `:paths` entry. Append one entry for each criterion to
  `implementation.md`, with the tool versions, the command, the status and
  the result. (AC7–AC10)
- [x] **4.2** Add the `outdated` section to `README.md` and update
  `mementum/state.md`. Run `bb test`.

## 5. Authorised review corrections

- [x] **test-shaper-1, code-shaper-1** Keep the diagnostics when the fake
  `clojure` is not started.
- [x] **code-shaper-2** Name the expected default version in the tests.
- [x] **review-task-implementation-1, review-task-docs-1** Say in the README
  that antq handles other dependency files.
- [x] **review-task-docs-2** State the network requirement in the README.
- [x] **review-task-docs-3** State the limit on dependency isolation in the
  README.
- [x] **code-shaper-3** Correct the isolation statement in `state.md`.

Mechanical, after the others:

- [ ] **test-shaper-2** Confirm that the version literal appears once in the
  tests (edited with code-shaper-2).
- [ ] **test-shaper-3** Append directly to the fake's invocation record.
