# Task decisions — Task 006

## Evidence for the scope

Read at `838b205`, 2026-12-24:

- `start-check` (`vale.clj`), `start-antq` (`outdated.clj`) and `start-lychee`
  (`lychee.clj`) have the same body.
- The code after them, which prints the diagnostic or waits, differs only in the
  name that it prints.
- The tests of the three tasks reach this code only through each task's private
  `run-task` with an injected starter, and through `bb <task>`.
