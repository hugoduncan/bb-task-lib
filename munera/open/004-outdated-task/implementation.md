# Implementation log — Task 004

Append-only.

## 2026-12-24 — Step 1.1

- `start-request` takes `[args opts]` and returns the request. Step 2.1 is
  its first production caller, so clj-kondo reports it as unused until then.
- A test beyond the plan: a version that contains quotes and braces stays one
  string in the EDN (design, EDN text rule).

## 2026-12-24 — Step 2.1

- `run-task` takes `[args opts start-process]`, as in `vale.clj`. Step 3.1's
  `run` is its first production caller. Its unused-private-var warning is the
  only lint warning until then.
- Waiting inside the exception handler, tried as a temporary mutation, makes
  `wait-failure-test` fail.

## 2026-12-24 — Step 3.1

- `run` is registered as `outdated` in `bb.edn`. Lint now reports no warnings.

## 2026-12-24 — Step 3.2

- The fake `clojure` reads its stdin to the end, so each test must give it a
  stdin that closes. The tests always pass one, which can be empty.
- Temporary mutations each made at least one test fail: stdin not inherited, a
  second start, an empty argument dropped, the opts ignored, and the status not
  passed to `System/exit`.
- `bb test` passes: 29 tests, 198 assertions.
