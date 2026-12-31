# Task decisions — Task 008

## Inherited

[Project neutrality](../../../AGENTS.md), [scope](scope.md) and the
[launch rule](../../../mementum/memories/bb-process-launch-boundary.md)
apply. The following choices are for this helper, not a new convention for
standalone tasks.

## D1 — Named checks, not task functions

One ordered collection of maps gives the project explicit display names and
argument boundaries. A position distinguishes repeats without a uniqueness
rule. Names cost a little configuration but distinguish several `bb` commands
without printing possibly sensitive arguments. Validate up front so even the
skipped suffix can be named. A README-only `shell` loop leaves reporting to
each project; chaining `run` functions can exit the verifier on the first pass.

## D2 — Share the completed result

Status 1 alone cannot distinguish a failed start from lint exiting 1, and
status alone loses both streams. Add the complete-result operation beneath
`exit-status`, not a second launch handler or a parser for stderr. A started
program always yields a map, so nil suffices for no start. Unlike an exposed
start step, this keeps the wait inside launch. [Task 006 D6](../../closed/006-shared-launch-helper/task-decisions.md)
had no caller needing more than status; verification now needs the completed
map, not the live child. Keep the old interface and its tests intact.

## D3 — Buffer only the current check

Inheriting output prevents condensation; discarding progress while streaming
loses diagnostics on a later nonzero exit. Capture both streams concurrently
and decide after completion. Memory must fit the checks and the largest
child's output. This delays feedback but avoids temporary files and cleanup.
Drop each capture after reporting. Time outside the tools is linear in input
and output size; no history of results or list of all output lines is needed.

## D4 — One optional exact progress line per check

Only the project knows that a line is routine on both streams. A single
literal supports repetitive progress without tool-specific parsers, callbacks
or a common format. Keep one visible copy with a count per run, not a blanket
filter for anything lacking a warning prefix. Variable progress can stay
verbose. Omit the setting wherever the text could carry a diagnostic or form
part of a changed path. This gives up some compression to preserve evidence.
