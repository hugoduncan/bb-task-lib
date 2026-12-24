# Implementation log — Task 005

Append-only.

## 2026-12-24 — Steps 1.1, 2.1 and 2.2

- `start-request` and `selected-paths` take the paths or arguments first and
  then the opts, as `outdated.clj` does. `run-task` takes
  `[args opts start-process]`.
- The optional check that validation runs before path selection is not
  included. It needs `with-redefs` on a private function, and no outcome of
  the task depends on the order.
- Until step 3.1 adds `run`, lint reports `run-task` as unused.

## 2026-12-24 — Steps 3.1 and 3.2

- `run` is registered as `lychee` in `bb.edn`. Lint reports no warnings.
- Temporary mutations each made at least one test fail: streams not inherited,
  a second start, the wait inside the exception handler, the status not passed
  to `System/exit`, options merged with the built-in ones, and the opts
  ignored.
