# Task decisions — Task 006

## Evidence for the scope

Read at `838b205`, 2026-12-24:

- `start-check` (`vale.clj`), `start-antq` (`outdated.clj`) and `start-lychee`
  (`lychee.clj`) have the same body.
- The code after them, which prints the diagnostic or waits, differs only in the
  name that it prints.
- The tests of the three tasks reach this code only through each task's private
  `run-task` with an injected starter, and through `bb <task>`.

## Design decisions

No decision is inherited except those in the sources that
[scope.md](scope.md) lists. All of the following are new and internal to this
task.

- **D1 — A new namespace, `hugoduncan.bb-task-lib.launch`, with one public
  function, `exit-status`.** It matches `default_paths.clj` (task 003): one
  responsibility and its own test. The name says what the function returns, and
  does not collide in meaning with each task's `run`, which exits.
  Alternative: add the function to an existing namespace. None has a related
  responsibility.
- **D2 — Arguments in the order request, program name, starter.** The starter
  is last in every existing `run-task` and `run-check`, and R2 lists the three
  in this order. Alternative: an options map. Three required arguments need
  none.
- **D3 — The name is a complete string that the caller builds.** `vale` joins
  its command, and the others pass a literal. Alternative: derive the name from
  the request's `:cmd`. Rejected: the helper would then read the request,
  `vale`'s name leaves out the paths, and `outdated` names `clojure` and not its
  full command (R4).
- **D4 — The request is opaque.** The helper does not add `:inherit true` or
  any other key. Alternative: the helper takes an argument vector and builds the
  request. Rejected: R2 requires that the starter receives the unchanged
  request, and the existing tests compare the requests that `start-request`
  builds.
- **D5 — The handler catches `Exception`, and the reason is `ex-message`.**
  This is what the three copies do, so R4 holds for every class of exception.
  Alternative: catch only `java.io.IOException`. Rejected: it changes what a
  user sees for other exceptions. Trade-off: a defect in a starter that throws
  an `Exception` is reported as a failed start. This is the present behaviour.
- **D6 — One function, with no separate "start" step in the interface.** The
  three copies split the start from the report through a map with `:child` or
  `:launch-error`. Inside one function the split is an internal detail.
  Alternative: export both steps. Rejected: no caller needs the intermediate
  value, and an exported step lets a task write its own diagnostic again (R1).
- **D7 — No input checks in the helper, and no subprocess test of the
  helper.** The callers are this library's own code. The existing `bb <task>`
  tests prove stdout, stderr and the exit through the helper, and those of
  `outdated` also prove stdin (AC4). Trade-off: the
  helper's own test does not prove stream inheritance. The helper does not
  claim it. `babashka.process/process` and the request supply it.
