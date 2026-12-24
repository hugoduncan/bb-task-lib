# Implementation log — Task 006

- **1.1, wait-case check.** With the dereference moved into the handler,
  `failed-wait-test` failed: the result was status 1 and
  `Could not run tool: wait failed`. The other two helper tests passed. The
  change was reverted.
