# State

## Current Focus
[Task 008](../munera/open/008-verify-helper/plan.md) has verified success-only progress condensation, raw-byte replay and
large dual-stream capture. Next: optional README adoption (step 4.1).
Named checks run in project order. Keep full failure output; condense only
project-declared progress on success. R4 external evidence is due at
implementation in [step 4.2](../munera/open/008-verify-helper/steps.md).

Branch `add-tasks` — adding new babashka tasks to `hugoduncan/bb-task-lib`.

## Project Snapshot
- **Lib:** `hugoduncan/bb-task-lib` — standalone babashka task library consumed via bb local/path dependencies
- **Src:** `src/hugoduncan/bb_task_lib/`
- **Existing tasks:** `:ref-report` (clojure-lsp public fn visibility), `:file-lengths` (line-count CI gate)

## Task Shape
Tasks are declared in `bb.edn` under `:tasks`:
```edn
task-name
{:doc      "One-liner description"
 :requires ([hugoduncan.bb-task-lib.task-name :as task-name])
 :task     (task-name/run)}
```
Implementation lives in `src/hugoduncan/bb_task_lib/task_name.clj`.

## Status
`:gordian`, `:clj-kondo`, `:cljfmt`, `:vale`, `:outdated`, `:lychee` tasks added and registered.

## Completed Tasks
- `:gordian` — `src/hugoduncan/bb_task_lib/gordian.clj`
  - **Pure passthrough** — all args forwarded directly to gordian CLI
  - Auto-installs gordian via `bbin install io.github.hugoduncan/gordian` if not on PATH
  - Post-install fallback: resolves exe via `bbin bin` dir (PATH is fixed at process start)
  - Uses `proc/exec` (replaces process) — gordian's exit code propagates directly; critical for `gate` CI command
  - `bbin` assumed installed; task only ensures _gordian_ is present


- `:clj-kondo` — `src/hugoduncan/bb_task_lib/clj_kondo.clj`
  - Default: lints existing `src/` + `test/` with `--repro`; `(run {:default-paths [...]})` in bb.edn replaces defaults
  - Positional args → lint exactly those paths, unfiltered (missing paths reach clj-kondo)
  - `--src` / `--test` removed (task 003); a literal `--src` is just a positional path
  - `--parallel`, `--fail-level` forwarded to clj-kondo
  - `--copy-configs [--classpath CP]` → init mode (`--skip-lint`); derives CP via `clojure -Spath` if not given
  - Exit code propagated from clj-kondo

- `:cljfmt` — `src/hugoduncan/bb_task_lib/cljfmt.clj`
  - Default subcommand: `check` (non-destructive); `fix` requires explicit intent
  - Default paths: `src/` + `test/`, filtered with `fs/exists?`; `(run {:default-paths [...]})` replaces them
  - Positional args override defaults entirely and are never filtered
  - `--src` / `--test` removed (task 003); a literal `--src` is just a positional path
  - `--parallel`, `--config FILE` forwarded to cljfmt
  - First non-flag arg consumed as subcommand if it is `check` or `fix`; otherwise treated as a path
  - Exit code propagated from cljfmt
- Default-path convention: `hugoduncan.bb-task-lib.default-paths/resolve-paths` (task 003) — explicit paths unchanged, defaults existence-filtered; used by cljfmt, clj-kondo, file-lengths, trailing-newline via `(run opts)` `:default-paths`
- Launch rule: `hugoduncan.bb-task-lib.launch/exit-status` (task 006) — takes the request, the diagnostic name and the starter; only a failed start gives `Could not run <name>: <reason>` and status 1, and it never exits the process; used by vale, outdated, lychee. Use it for new pass-through tasks

- Task 002 (Vale): six authorised corrections verified in
  munera/closed/002-vale-task. Tests observe validation before resolution
  and compare raw subprocess bytes without installed Vale.

- `:outdated` — `src/hugoduncan/bb_task_lib/outdated.clj` (task 004, closed)
  - Pure passthrough to antq on the JVM: `clojure -Sdeps <alias> -M:bb-task-lib/antq -m antq.core <args>`
  - The alias uses `:replace-deps` and `:replace-paths []`, so the project's dependencies and paths are not on antq's classpath. Babashka still resolves the `bb.edn` `:deps` (which can include the project's `deps.edn`) before the task starts
  - `(run {:antq-version "..."})` replaces the default version; no other opt
  - Starts through `launch/exit-status`, with the diagnostic name `clojure`
  - antq follows `:local/root`, so `--upgrade` can edit other local projects, including this library

- `:lychee` — `src/hugoduncan/bb_task_lib/lychee.clj` (task 005, closed)
  - Runs `lychee --offline --include-fragments .` once; `(run {:default-options [...] :default-paths [...]})` replaces each default independently, never merged
  - Command line accepts only paths; the first argument that starts with `-` is rejected with status 2, as in `vale.clj`
  - Starts through `launch/exit-status`, with the diagnostic name `lychee`

## API docs
Registered api-docs with default Quickdoc and custom JVM generator support. Verified both sibling references with --check.

## Task 007 — bb act
D11 adopted: PATH or opaque prefix only; no tool-manager integration. Plan and checklist in `munera/open/007-act-task/`; Step 4.3 verified PATH, explicit path and transparent wrapper dispatch with fixture executables. Step 5.1 verified native malformed-boolean equivalence on macOS arm64. Step 5.2 verified empty inherited host discovery through Podman API forwarding and early rejection of an empty project host. The Apple silicon Podman and Linux Docker matrices passed (5.3). Step 6.2 verified library and Project Tooling Setup guidance. Aitiograph adoption (6.1) passed in an ordinary clone with a runner-visible local library snapshot.

Task 007 substantive corrections verified: Git relocation and prerequisite checks,
bounded probes, validation, discovery and guidance. D12 accepted; see steps.md §9.
Enhanced Apple silicon Podman verified the committed marker versus the working
edit, matching host and runner HEAD and edit, prerequisite execution and exclusion
of the independent job with `-j verify`. Enhanced Linux Docker also passed both contrasts with unchanged snapshots (§§9, 12).
Independent recheck passed at c2dd555. Task 007 closed.
D13–14 adopted; Git trace and diagnostic corrections applied. See steps §14.
