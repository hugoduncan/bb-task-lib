# Task 008 — Design of optional `bb verify`

[Requirements](requirements.md) and [scope](scope.md) govern. The project
chooses and orders the checks. The helper runs them and reports results;
[launch](../../../src/hugoduncan/bb_task_lib/launch.clj) owns start and wait.
[Task decisions](task-decisions.md) explain the alternatives. No new
project-wide policy.

## Project entry (R1, R4; D1)

Extend the [README example](../../../README.md#combine-checks-with-bb-verify)
with an alternative `verify` entry requiring `hugoduncan.bb-task-lib.verify`
as `verify`. Its task calls `verify/run` with these checks in a vector:

| `:name` | `:cmd` |
|---|---|
| `"formatting"` | `["bb" "cljfmt" "check"]` |
| `"lint"` | `["bb" "clj-kondo"]` |
| `"tests"` | `["bb" "test"]` |

These are examples, not defaults. Keep the existing path caveat: a pass means
exit zero, not proof that a tool found work. CI runs `bb verify` from the
project root and uses its process status. The project can replace any command,
including the runner, or choose repairs. Keep standalone tasks unchanged.
The helper neither installs hooks nor commits. It requires no migration,
framework or common report format.

In the README, advise maintainers to omit `:progress-line` unless the exact
line is routine on both stdout and stderr and cannot carry a diagnostic or
form part of a changed path (D4).

`run` takes one finite, nonempty sequential collection of maps. Each needs a
nonblank single-line string `:name` and a nonempty flat vector `:cmd` of
NUL-free strings. The first token is a nonempty executable name or path;
remaining tokens may be empty. Optional `:progress-line` is one nonempty
single-line string (no CR or LF). No other keys. The project is trusted to
choose programs and safe progress text, not to get the shape right.

Realise and validate the entire sequence once before starting anything.
Reject malformed input with a field-specific stderr diagnostic (include the
one-based position when applicable) and status 2. Finiteness is a caller
precondition. Identify each check by position and name; neither
names nor commands need be unique.

## One check at a time (R1, R3; D2–D3)

`run` supplies `babashka.process/process` to private `run-task` and calls
`System/exit` with its returned integer. The private runner accepts byte
output streams; launch still owns diagnostic formatting, while the runner
forwards the failed-start diagnostic to its stderr destination. For each
position, all previous
checks have passed and no later one has started. Pass the vector unchanged,
without a shell, inheriting directory, environment and stdin. Request separate
`:bytes` capture of stdout and stderr. The process library drains both while
the child runs. Do not launch ahead or invoke task functions in-process.

Expose `launch/result` with the same request, diagnostic name and starter
arguments as `launch/exit-status`. It owns the existing rule: call the starter
once, catch `Exception` only there, print the existing diagnostic and return
nil on failed start. Otherwise dereference once outside the handler and return
the complete result map (integer `:exit` and, for these requests, byte
arrays `:out` and `:err`, possibly empty). Keep `exit-status` as the projection to `:exit` or 1 on
nil. No change to its callers. Verification supplies the executable token as
the diagnostic name and consumes the result directly.

| Outcome | Report and continuation |
|---|---|
| Started, `:exit` zero | Render success output, print one numbered pass on stdout, then advance. Only after the last pass print overall success and return 0. |
| Started, nonzero | Replay both streams in full, including earlier progress. Identify the failed occurrence and exit code on stderr. Stop with that code, even for a wrapper reporting a missing tool. |
| No start | Launch already wrote `Could not run <program>: <reason>` to stderr. Identify the occurrence as unable to start, not a child exit. Stop with 1. |

Before either failure return, print one numbered `not run` line on stderr
for each remaining name in order. No retry or rollback. Wait exceptions
propagate unchanged: completion and capture are unknown; no start diagnostic,
further launch or success. No new child termination policy. Other exceptions
(e.g. realising input or writing the report) also propagate without advancing;
output may be partial.

## Output per occurrence (R2, R3; D3–D4)

Treat child bytes as opaque, never as status. After the wait, replay each
stream to its own destination in order, separating unterminated output from
helper lines. No live display or inter-stream ordering guarantee.

Only on zero, and only with `:progress-line`, compare complete LF-terminated
lines: the bytes before LF must equal the UTF-8 encoding of the declared
text. Replace two or more consecutive matches with one line showing the
text and count on that stream. Leave single matches intact.
For example, `Working...` repeated around one warning yields two progress
lines and that warning, whether ten or a thousand repetitions. Preserve all
other bytes, including near matches, CRLF, changed paths and partial lines.
Without a declaration, retain everything. Never infer silent changes.

## Design review — acceptance witnesses

Use `bb test` with injected starters for `run-task` and launch; exercise the
exiting `run` only in a subprocess. Keep existing launch and standalone tests.
Check that a malformed last entry prevents even the first start. For the
[shared rule](../../../mementum/memories/bb-process-launch-boundary.md),
contrast `IOException` and `ex-info` during start with the same exceptions
during wait. Only start exceptions get a diagnostic. Check a non-1 failure
status too. Confirm that moving the dereference inside the start handler
makes the wait test fail.

- **R1:** Observe alternating starts and completions of A, B, A, including a
  spaced argument and explicit child exit zero. Hold the last child open;
  assert no overall success until release, then three distinct passes and zero.
- **R2:** Compare the two sizes above with a changed path on the opposite
  stream. Reverse streams. Compare unknown bytes verbatim and count routine
  lines. Use a real child and a bounded wait to verify byte-exact replay of
  output exceeding pipe capacity on both streams.
- **R3:** After formatting passes, contrast lint exit 1 with both streams,
  missing executable and started wrapper. Check status, cause, skipped tests
  and absence of their start. Include declared progress before failure.
  Inject a throwing wait; check exception identity, no further start and
  no false launch failure or success.
- **R4:** Exercise the documented entry externally on success and lint failure;
  inspect reports, status and an independent test-start marker. This remains
  due at implementation per [the log](implementation.md), not at design.

Ready to plan.
