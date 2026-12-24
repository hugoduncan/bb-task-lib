# Task decisions — Task 004

## Run antq on the JVM

- Decision: start antq as a JVM program from the task.
- Alternative: load antq in Babashka. Rejected, because it fails with
  `Unable to resolve classname: org.apache.maven.model.Model`.
- Evidence: Babashka 1.13.232 and antq 2.11.1276, 2026-12-24.

## Evidence for the design

Tested on temporary projects with antq 2.11.1276, 2026-12-24.

- With antq in `:deps` through `-Sdeps`, the project's dependencies are also on
  the classpath. An unresolvable dependency then stops antq with
  `Error building classpath`. With antq in the `:replace-deps` of an alias, the
  report is complete and shows `Failed to fetch` for that dependency.
- Exit status: 1 if a dependency is outdated, 0 if none is, 0 after a
  successful `--upgrade --force`, and 1 for an unknown option.
- A project that has `bb.edn` but no `deps.edn` gets a correct report.

Further tests during specification, same versions and date:

- `--upgrade` without `--force` reads its confirmation from stdin.
- A dependency that antq cannot fetch gives exit status 1, also with
  `--upgrade --force`.
- antq follows `:local/root`. `--upgrade --force` in a project whose `bb.edn`
  has `{:local/root "../lib"}` changed `../lib/deps.edn`. `--ignore-locals` does
  not prevent this: it ignores versions in the local Maven repository.
- A report left `deps.edn` and `bb.edn` unchanged, and the Clojure CLI created
  `.cpcache` in a project that has `deps.edn`.
- Babashka 1.13.232: with `{:local/root "."}` in `bb.edn` and an unresolvable
  dependency in `deps.edn`, Babashka stops with `Error building classpath`
  before the task starts. Without that entry, the task runs.

## Load the library through `:paths` in the manual checks

- Decision: each temporary project of AC7–AC10 has a copy of this library's
  `src` and names it with a relative `:paths` entry in `bb.edn`. It does not
  use `:local/root`.
- Reason: antq follows `:local/root`. `--upgrade` could then edit the library,
  and the one `y` of AC9 could upgrade a dependency of the library instead of
  the project's.
- Evidence: Babashka 1.13.232, 2026-12-24. A task loads from a relative
  `:paths` entry. An absolute entry fails with `is not a relative path`.

## Design decisions

Evidence: Clojure CLI 1.12.8.1691, Babashka 1.13.232, antq 2.11.1276,
2026-12-24. [design.md](design.md) has the details.

### Select antq with an inline alias

- Decision: `clojure -Sdeps <alias with :replace-deps and :replace-paths []>
  -M:bb-task-lib/antq -m antq.core <arguments>`.
- Alternative: antq in `:deps` through `-Sdeps`. Rejected: the project's
  dependencies stay on the classpath (see above), against R5.
- Alternative: `:replace-deps` without `:replace-paths`. Rejected: the
  project's source paths stay on the classpath, against R5.
- Alternative: the `-T` tool interface of antq. Rejected: it takes key and
  value arguments, so `--upgrade` cannot pass through unchanged (R3).
- The alias name has a namespace, so that it cannot be confused with an alias
  of the project.

### Start and wait

- Decision: `babashka.process/process` with `:inherit true`, then wait.
- Alternative: process replacement, as `gordian` does. Rejected: start and wait
  follows `mementum/memories/bb-process-launch-boundary.md`, and a test can
  supply the starter. Replacement could also give the R7 diagnostic:
  `babashka.process/exec` throws `Cannot resolve program` for a missing program.
- Consequence: antq can continue if only Babashka is terminated. Tested
  2026-12-24 with Babashka 1.13.232: after SIGTERM to Babashka, its child
  continued. A shutdown hook is not added, because no requirement needs one.

### Find `clojure` on `PATH`

- Decision: no install step and no `:command` opt.
- Reason: R1 says that the task needs no options, and R6 permits one opt. The
  tests replace the program with a fake that is first on `PATH`.

### Name the opt `:antq-version`

- Decision: `(outdated/run {:antq-version "…"})`. The default is `2.11.1276`.
- Alternative: `:version`. Rejected: it does not say which program.
- The task does not validate the value. The Clojure CLI reports a bad one.

### Keep the launch code local

- Decision: repeat the start and wait code of `vale.clj`.
- Alternative: extract a shared helper. Rejected for this task: it changes the
  code of a closed task. Reconsider when a third task needs it.
