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

## 2026-12-24 — Step 4.1

lychee 0.24.2. A temporary project registered `(lychee/run)` and loaded the
library by `:local/root`. Its `doc.md` had links to `gone.md` (missing),
`other.md#nope` (missing heading), `other.md#real` (correct) and
`http://127.0.0.1:9/`, where nothing listened.

- **AC9 — pass.** `bb lychee`: status 2. The report has two errors, `gone.md`
  ("File not found") and `other.md#nope` ("Cannot find fragment"), with 1 OK
  and 1 excluded. The SHA-256 of `doc.md` was the same before and after. As a
  control, `lychee --include-fragments .` also reported the web link
  ("Connection refused"), so `--offline` is what excludes it.
- **AC10 — pass.** With both links corrected, `bb lychee`: status 0, 3 OK,
  0 errors, 1 excluded.

## 2026-12-24 — Authorised Advisory review corrections

- **task-test-review-1, test-shaper-1:** `invocation-test` now runs this
  repository's own `lychee` entry. With `:task` temporarily set to a function
  that does not exist, only this case failed. `bb.edn` was restored.
- **review-task-docs-1:** with lychee 0.24.2, `bb lychee no-such-file.md` gave
  status 1 and lychee's own error, with no `Could not run lychee:` line.
- **review-task-docs-2:** the example SHA is unchanged. Its tree has no
  `lychee.clj`, so the `README.md` note applies to it.
