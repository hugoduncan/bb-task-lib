# Implementation log — Task 006

- **1.1, wait-case check.** With the dereference moved into the handler,
  `failed-wait-test` failed: the result was status 1 and
  `Could not run tool: wait failed`. The other two helper tests passed. The
  change was reverted.
- **3.1, AC4.** `bb test`: 44 tests, 249 assertions, 0 failures, 0 errors
  (41 and 243 before the task). `bb clj-kondo`: 0 errors, 0 warnings.
  `bb cljfmt`: no findings. `git diff 838b205` of `vale_test.clj`,
  `outdated_test.clj` and `lychee_test.clj` is empty.
- **3.1, AC5.** Inspection of the four source files: `try`, `Could not run` and
  the dereference of a program occur only in `launch.clj`. `vale`, `outdated`
  and `lychee` each call `launch/exit-status` once. `launch.clj` has no
  `System/exit` and no `:require`, and its only literal text outside
  docstrings is `Could not run ` and `: `.
- **Review of code and tests** (code-shaper, test-shaper, coding standards): no
  findings to correct.
- **4.1, test-shaper-1.** `failed-start-test` now also covers an `ex-info`.
  With the catch narrowed to `java.io.IOException`, only the new case failed.
  The change was reverted, and `git diff 42885e0 -- src` is empty. `bb test`:
  44 tests, 250 assertions, 0 failures, 0 errors. `bb clj-kondo` and
  `bb cljfmt` are clean. The three task tests still equal `838b205`.
