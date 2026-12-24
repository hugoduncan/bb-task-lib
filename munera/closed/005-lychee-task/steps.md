# Steps — Task 005: `lychee`

Before step 1.1, create `implementation.md` for the append-only log. Follow
[plan.md](plan.md) in order. Run
`bb test --nses hugoduncan.bb-task-lib.lychee-test` after each step. Use
[design.md](design.md) for the exact request, output and statuses.

No evidence obligation is open, so no step cites one
([plan](plan.md#evidence-obligations)).

## 1. Start request

- [x] **1.1** Create `lychee.clj` and `lychee_test.clj`. Add the constant of
  built-in options and the private pure function that returns the start
  request from the opts and the selected paths. Test the function directly:
  the complete default request for `.` with no `:dir`, project options that
  replace the built-in ones with paths that keep a space, `[]` for no
  options, and no effect of `:default-paths`. (R2, R3; AC4)

## 2. Task function

- [x] **2.1** Add path selection through `default-paths/resolve-paths` with
  the default `["."]`, the launch helper, and the private task function with
  an injected starter. Catch only around the start. Test the default request
  with the statuses 0, 1, 2 and 3 and no task output, the existence filter
  for `:default-paths`, the no-paths message with status 0 and no start (all
  absent, and `[]`), explicit paths with both opts, an `IOException` start
  with the exact diagnostic and status 1, and a wait exception that
  propagates with no diagnostic. The task function's unused-private-var lint
  warning can remain until 3.1. (R2, R4, R6, R7; AC8)
- [x] **2.2** Add argument validation as the first action of the task
  function. Test the first invalid argument for `doc --offline -x`, `-x`, `-`
  and `--`: the exact stderr line, empty stdout, status 2 and no start, also
  when no default path exists. Test that `check` and `fix` are paths. (R5;
  AC6)

## 3. Expose and verify `bb lychee`

- [x] **3.1** Add both `run` arities with the docstring for `:default-options`
  and `:default-paths`. Register `lychee` in `bb.edn`. Test that `bb tasks`
  lists it with a description. Confirm that lint reports no unused private
  var. (R1; AC1)
- [x] **3.2** Add subprocess tests with a fake `lychee` first on `PATH`, for
  the cases in the [plan's table](plan.md#3-expose-and-verify-bb-lychee-r1r7):
  one invocation in the current directory with the built-in arguments, the
  three explicit paths, both `:default-options` values, `:default-paths` with
  one path and with none, the rejected option with and without a default
  path, stdout, stderr and the statuses 0, 1, 2 and 3 as raw bytes, and an
  empty `PATH`. Run `bb test`. (R2–R7; AC2–AC8)

## 4. Manual checks and records

- [x] **4.1** With a real `lychee`, do AC9 and AC10 on a temporary project
  that registers `(lychee/run)`. Compare a checksum of the document before
  and after AC9. Append one entry for each criterion to `implementation.md`,
  with the lychee version, the command, the status and the result. (AC9,
  AC10)
- [x] **4.2** Add the `lychee` section to `README.md` and update
  `mementum/state.md`. Run `bb test`.

## 5. Authorised review corrections (Advisory)

- [x] **task-test-review-1, test-shaper-1** Test this repository's own
  `lychee` registration in `invocation-test`.
- [x] **review-task-docs-1** Say in `README.md` that lychee also exits 1 for a
  path that does not exist.
- [x] **review-task-docs-2** Say in `README.md` that the selected commit must
  contain the task.
