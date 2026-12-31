# Task 008 — Requirements for optional project verification

A developer, agent or CI job running a project's `bb verify` needs to know
what passed, where verification stopped and what remains unchecked.
[Scope](scope.md) governs all four requirements.

## R1 — Run the project's checks in order

Under [Minimum outcome](scope.md#minimum-outcome) and
[project neutrality](../../../AGENTS.md), accept a finite, nonempty ordered
sequence of external commands and their arguments. Run each occurrence once
in the project context, waiting for success before starting the next.
Identify each occurrence in the report, even when commands repeat. Report
success and finish with status zero only after every command returns zero.
This reports command results, not whether the project selected adequate checks.

**Acceptance:** Run a single passing check, then a sequence A, B, A with an
argument containing spaces. The observed starts and completions alternate in
that order, the argument arrives intact, and each pass is identifiable. A
successful child that exits explicitly does not end the sequence. While the
last check is still running there is no overall success report.

## R2 — Keep successful runs readable

Per [Minimum outcome](scope.md#minimum-outcome), condense routine success
output without losing warnings or the names of files reported changed on
either output stream. Where routine text cannot be distinguished safely,
retain the output. This concerns what commands report, not discovery of
silent edits. No common tool format is required ([Boundaries](scope.md#boundaries)).

**Acceptance:** In a supported success example, increasing repetitive progress
from ten lines to a thousand does not lengthen the routine summary. A warning
among those lines and a changed path on the other stream remain visible.
Repeat with streams reversed. Unrecognised output is not silently discarded.

## R3 — Stop and explain the first failure

For a failed start or nonzero command result, finish `bb verify` nonzero
without claiming success. Distinguish earlier passes, the check that could
not start or ran and failed, and every remaining check by name as not run.
Keep the cause and the failed command's diagnostics from both streams,
including output produced before failure. Do not start any later command.

[Boundaries](scope.md#boundaries) relies on [task 006's launch invariants](../../closed/006-shared-launch-helper/scope.md#invariants)
and the [launch rule](../../../mementum/memories/bb-process-launch-boundary.md).
These govern start diagnostics, child status and propagation of wait errors;
verification adds sequence reporting, not a new launch policy.

**Acceptance:** After formatting passes, have lint emit diagnostics on both
streams and exit 1. Compare with a missing lint executable: only the latter
is a failed start with its launch reason. A started wrapper reporting a missing
tool remains a command failure. In each case tests never start and are named
as skipped. Fail the first check to exercise multiple skipped checks and the
last to exercise none. A wait exception propagates without a false start
failure, further starts or a success report.

## R4 — Show optional adoption

Extend the [project example](../../../README.md#combine-checks-with-bb-verify)
so a maintainer can configure formatting, lint and tests and see how failure
reaches CI. Preserve standalone tasks and project control of checks, repairs
and runner. [Boundaries](scope.md#boundaries) excludes required frameworks,
reporter migration, consumer changes, hook installation and commits.

**Acceptance:** At implementation, exercise the documented `bb verify` entry
from a project root with passing commands and with failing lint. Observe R1–R3
from outside the task, including process status and whether tests actually
started. The example needs no changes to the standalone task entry points.
