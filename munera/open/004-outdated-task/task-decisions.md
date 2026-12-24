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

## Use a disposable library copy in the manual checks

The plan must make the temporary projects of AC7–AC10 use a disposable copy of
this library if they use it by `:local/root`. Otherwise `--upgrade` can edit
this worktree, because antq follows `:local/root`.
