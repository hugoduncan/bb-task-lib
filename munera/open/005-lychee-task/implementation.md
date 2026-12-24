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
