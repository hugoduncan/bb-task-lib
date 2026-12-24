# Requirements — Task 006: shared launch helper

[scope.md](scope.md) gives the purpose, consumers, obligations and exclusions.
[task-decisions.md](task-decisions.md) has the evidence for the duplication.

## New structure

- **R1 — One owner.** One helper in `src/hugoduncan/bb_task_lib/` owns the
  launch rule (R2). `vale`, `outdated` and `lychee` use it, and none of them
  keeps its own code to catch a failed start, print the diagnostic or wait.
- **R2 — Launch rule.** The caller gives the helper a start request, the name to
  use in a diagnostic, and the starter. The helper calls the starter once with
  the unchanged request. Then one of these applies:
  - The start throws an exception: the helper writes
    `Could not run <name>: <reason>` and one newline to stderr, and returns 1.
    The reason is the exception's message.
  - The program starts and ends: the helper returns its exit status unchanged
    and writes nothing.
  - The wait throws an exception: the same exception reaches the caller, and the
    helper writes nothing.
- **R3 — Limits of the helper.** The helper does not exit the process. It has no
  knowledge of a specific program, task or project.

## Behaviour to preserve

The three tasks already have this behaviour. This task moves the code that
supplies it, and does not specify it again.

- **R4 — No change for users.** Arguments, streams, exit statuses, messages and
  options of the three tasks stay the same (task 002, R1–R5; task 004, R2–R7;
  task 005, R2–R7). This includes the name in each diagnostic: `vale` gives its
  configured command, joined with spaces and without the paths, `outdated` gives
  `clojure`, and `lychee` gives `lychee`.

## Behaviour relied on

`babashka.process/process` throws if it cannot start the program, connects the
streams as the request says, and gives the exit status when dereferenced. The
helper uses these guarantees and does not implement or extend them.

## Acceptance criteria

All are part of `bb test`, except AC5, which is an inspection. No criterion
needs Vale, antq or lychee.

- **AC1 (R2)** — A test of the helper has a starter that throws a
  `java.io.IOException` with the message `denied`, and a name with more than one
  word. Stderr is exactly the diagnostic and one newline, stdout is empty, the
  result is 1, and the starter received the given request once.
- **AC2 (R2, R3)** — In a test of the helper, programs that end with the
  statuses 0, 1 and 3 give those results. Stdout and stderr are empty, and the
  starter received the given request once each time.
- **AC3 (R2)** — In a test of the helper, a wait that throws gives the caller
  the identical exception. Stdout and stderr are empty, and the starter
  received the given request once.
- **AC4 (R4)** — `vale_test.clj`, `outdated_test.clj` and `lychee_test.clj` pass
  without edits, and the full suite passes.
- **AC5 (R1, R3)** — In the source, the three tasks call the helper and have no
  launch handler, launch diagnostic or wait of their own. The helper has no
  knowledge of a specific program, task or consumer project, and does not call
  `System/exit`.
