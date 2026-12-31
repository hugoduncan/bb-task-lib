# Task 008 — Optional helper for project verification

The [verification example](../../../README.md#combine-checks-with-bb-verify)
runs commands in order. Projects must still write their own code to keep
success reports short and show which checks did not run. Calling task entry
points directly can end verification after the first successful check.

## Minimum outcome

A maintainer can use an optional helper in the project's `bb verify` task.
The project supplies the commands and their order. A developer, agent or CI
job can tell which checks ran and whether they passed.

- Run each command in order. Report success only after all checks succeed.
- Keep routine output short without hiding warnings or files that tools changed.
- If a command cannot start or fails, stop. Return a non-zero status, identify
  the failed check, keep the cause and diagnostics, and name the checks not run.
- Show how to use the helper in a project that runs formatting, lint and tests.

## Boundaries

Keep the helper project-neutral as required by [AGENTS.md](../../../AGENTS.md).
The project owns its checks, repair policy and test runner. Do not require
cljdev, Polylith or a common report format. Do not install hooks or commit.

Preserve standalone task behaviour and the distinction between launch and
command failures in [task 006](../../closed/006-shared-launch-helper/scope.md).
A successful command must not end the sequence. For example, if formatting
passes and lint fails, show the lint error and report that tests did not run.

The helper's API and how to summarise tool output remain open. Moving the
cljdev reporter into this library or migrating consumers is not part of this task.
