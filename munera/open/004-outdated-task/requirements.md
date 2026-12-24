# Requirements — Task 004: `outdated`

[scope.md](scope.md) gives the purpose, consumers, conditions and exclusions.
Evidence for antq's behaviour is in [task-decisions.md](task-decisions.md).

## New behaviour

- **R1 — Registration.** The library supplies an `outdated` task, registered
  as `mementum/state.md` (Task Shape) describes. It needs no options.
- **R2 — Run antq.** The task starts antq once on the JVM, in the current
  directory. It does so with or without a `deps.edn` there.
- **R3 — Arguments.** antq receives all command-line arguments unchanged and in
  order. The task adds, removes and interprets none.
- **R4 — Streams and status.** The started program has the task's stdin, stdout
  and stderr, and its exit status becomes the task's. The task adds no output
  of its own.
- **R5 — Isolation.** The project's dependencies and source paths are not on
  antq's classpath. A dependency in `deps.edn` that cannot be resolved does not
  prevent the report, unless Babashka must also resolve it for `bb.edn`.
  Babashka resolves the `:deps` in `bb.edn`, and their transitive dependencies,
  before it runs a task. If one cannot be resolved, Babashka reports the error
  and the task does not start.
- **R6 — Version.** By default the task runs one exact antq release, not
  `RELEASE`, `LATEST` or a range. A project can select a different version when
  it registers the task, through the `run` opts map (the channel that task 003,
  R2 established), not through a command-line argument.
- **R7 — Start failure.** If the task cannot start the program, it writes a
  diagnostic to stderr that names the program and the reason, without a stack
  trace, and exits nonzero. A program that starts and then fails is covered by
  R4 and gets no such diagnostic
  (`mementum/memories/bb-process-launch-boundary.md`).

## Behaviour relied on

antq supplies these guarantees. The task must not defeat them, but does not
implement or extend them:

- It finds the dependency files, and reports outdated dependencies in
  `deps.edn` and `bb.edn`.
- It edits those files only for `--upgrade`, and does not prompt with `--force`.
- It exits 0 if no reported dependency remains, and 1 if one does. It also
  exits 1 for errors, and for a dependency whose versions it cannot fetch.

A report changes no dependency file. The Clojure tools can create caches, such
as `.cpcache`.

## Acceptance criteria

### Automated, without network access or antq

Use a fake program in a subprocess, and do not call `run` in unit tests
(`mementum/memories/bb-task-test-seam.md`).

- **AC1 (R1)** — `bb tasks` lists `outdated` with a description.
- **AC2 (R2, R3)** — `bb outdated` starts the program once, in the current
  directory, with no antq arguments. This is also true with only a `bb.edn`.
- **AC3 (R3)** — For the arguments `--upgrade`, `--force`, `--help`, `a b` and
  an empty string, antq's arguments are exactly those five, in that order.
- **AC4 (R4)** — The program reads the bytes given to the task's stdin. Its
  distinct stdout and stderr bytes arrive unchanged, with nothing added, for
  each of the statuses 0, 1 and 3, and the task exits with that status.
- **AC5 (R5, R6)** — The start request selects the exact default antq version
  and replaces the project's dependencies and paths. With a version in the
  `run` opts, only the antq version differs.
- **AC6 (R7)** — When the program cannot be started, stderr has the diagnostic
  and no stack trace, stdout is empty, and the status is nonzero.

### Manual, with network access and the default antq version

Do these checks on temporary projects during implementation, and record the
results in `implementation.md`. They are not part of `bb test`.

- **AC7 (R2–R4)** — With one outdated dependency in each of `deps.edn` and
  `bb.edn`, `bb outdated` reports both, exits 1 and leaves both files
  byte-identical.
- **AC8 (R3, R4)** — In that project, `bb outdated --upgrade --force` updates
  both files without a prompt and exits 0. `bb outdated` then exits 0.
- **AC9 (R4)** — `bb outdated --upgrade` with `y` on stdin upgrades one outdated
  dependency.
- **AC10 (R5)** — With one unresolvable and one outdated dependency in
  `deps.edn`, and a `bb.edn` that does not include the project's `deps.edn`,
  `bb outdated` reports the outdated one and shows the fetch
  failure of the other.

## Known limits

antq follows `:local/root` dependencies. It reports the outdated dependencies
of the local project, and `--upgrade` edits that project's files. This includes
this library when a project uses it by local path. antq owns its file edits
(scope, Invariants), so the task does not prevent this.
