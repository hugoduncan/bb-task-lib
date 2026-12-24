# Requirements — Task 005: `lychee`

[scope.md](scope.md) gives the purpose, consumers, conditions and exclusions.
[task-decisions.md](task-decisions.md) has the user's choices and the evidence
for lychee's behaviour.

## New behaviour

- **R1 — Registration.** The library supplies a `lychee` task, registered as
  `mementum/state.md` (Task Shape) describes. It needs no project options.
- **R2 — Check.** The task starts `lychee` once, in the current directory, with
  the default options (R3) and then the selected paths (R4), and nothing else.
  Each option and path stays one argument, unchanged and in order.
- **R3 — Default options.** The built-in default options are `--offline` and
  `--include-fragments`. A project can set `:default-options`, a vector of
  strings, in the `run` opts map. Its value replaces the built-in options and
  is not merged with them. An empty vector gives no options.
- **R4 — Paths.** The built-in default path is `"."`. A project can replace it
  with `:default-paths`, independently of R3. Paths on the command line replace
  the default paths, not the default options. If there is no path to check, the
  task prints `No paths to check.` to stdout and exits 0 without starting
  lychee.
- **R5 — Command line.** The command line accepts only paths. Before it selects
  paths or starts lychee, the task rejects the first argument that starts with
  `-`. It writes `Invalid argument: <argument>` to stderr and exits 2, as
  `vale` does (task 002, R2).
- **R6 — Streams and status.** lychee's stdout, stderr and exit status become
  the task's, unchanged. The task adds no output when lychee runs, and does not
  interpret the status.
- **R7 — Start failure.** If the task cannot start lychee, it writes a
  diagnostic to stderr that names the program and the reason, without a stack
  trace, and exits nonzero. If lychee starts and then fails, only R6 applies
  (`mementum/memories/bb-process-launch-boundary.md`).

## Behaviour relied on

The task uses these guarantees. It does not implement or extend them.

- **Shared path helper** (task 003, R1, R3 and R5): explicit paths are not
  filtered, and default paths that do not exist are dropped.
- **lychee**: it finds the documents in a directory, reports each broken
  relative link, and exits nonzero if there is one. `--offline` prevents
  requests for web links, and `--include-fragments` adds the check of
  `#heading` anchors. It reads `lychee.toml` itself, and a command-line option
  has priority over that file.

## Acceptance criteria

### Automated, without lychee

These are part of `bb test`. Use a fake program in a subprocess where the
streams, status or arguments matter, and do not call `run` in unit tests
(`mementum/memories/bb-task-test-seam.md`).

- **AC1 (R1)** — `bb tasks` lists `lychee` with a description.
- **AC2 (R2–R4)** — `bb lychee` starts the program once, in the current
  directory, with exactly `--offline`, `--include-fragments` and `.`.
- **AC3 (R2, R4)** — `bb lychee missing 'my notes.md' check` gives the program
  the two built-in options and then exactly those three paths, in order.
- **AC4 (R3)** — With `:default-options ["--exclude" "a b"]` and no other
  project option, the arguments are exactly `--exclude`, `a b` and `.`. With
  `[]`, the only argument is `.`.
- **AC5 (R4)** — With `:default-paths ["doc" "missing"]` and only `doc`
  present, the arguments are the two built-in options and `doc`. With neither
  present, stdout is `No paths to check.` and a newline, stderr is empty, the
  status is 0, and the program does not start.
- **AC6 (R5)** — `bb lychee doc --offline -x` writes only
  `Invalid argument: --offline` and a newline to stderr, writes nothing to
  stdout, and exits 2. The program does not start. This is also the result when
  no default path exists.
- **AC7 (R6)** — For each of the statuses 0, 1, 2 and 3, the program's distinct
  stdout and stderr bytes arrive unchanged, with nothing added, and the task
  exits with that status.
- **AC8 (R7)** — When the program cannot be started, stderr has the diagnostic
  and no stack trace, stdout is empty, and the status is nonzero.

### Manual, with lychee

Do these checks on a temporary project during implementation, and record the
lychee version and the results in `implementation.md`. They are not part of
`bb test`.

- **AC9 (R2, R3, R6)** — One document has a link to a missing file, a link to a
  missing `#heading`, a correct relative link, and a web link to a local port
  that refuses connections. `bb lychee` reports the first two links only, exits
  nonzero, and leaves the document byte-identical.
- **AC10 (R2, R6)** — After the two broken links are corrected, `bb lychee`
  exits 0.

## Known limits

- lychee also accepts a URL as an input. The task does not detect one, and
  lychee fetches it even with `--offline`. The scope's promise of no network
  use is for local paths only.
- For a directory, lychee skips hidden files and files that Git ignores. To
  check them, name them as paths or set lychee's own options.
