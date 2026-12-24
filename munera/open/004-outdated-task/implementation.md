# Implementation log — Task 004

Append-only.

## 2026-12-24 — Step 1.1

- `start-request` takes `[args opts]` and returns the request. Step 2.1 is
  its first production caller, so clj-kondo reports it as unused until then.
- A test beyond the plan: a version that contains quotes and braces stays one
  string in the EDN (design, EDN text rule).
