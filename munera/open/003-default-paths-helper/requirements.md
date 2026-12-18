# Task 003 — Extract a shared default-paths helper

## Purpose

Every path-taking task re-implements the same default-path convention, and
the defaults (`src`, `test`) are hard-coded. Extract the convention into one
helper, and let a consuming project's `bb.edn` set a task's default paths
when it registers the task. Prerequisite for task 002 (vale), whose sensible
defaults are prose paths, not `src`/`test`.

## Current behaviour (duplicated)

In `cljfmt`, `clj-kondo`, `trailing-newline` (and `file-lengths`, to verify):

- positional path args override defaults;
- with no positional paths, defaults are `["src" "test"]`
  (`cljfmt`/`clj-kondo`: narrowed by `--src` / `--test`);
- non-existent *default* paths are silently dropped; explicit paths never are;
- no remaining paths → print "No paths to …" and exit 0.

`run` takes no arguments in every task.

## Constraints

- **Behaviour-preserving** except R4: with no new config, every existing
  task behaves as today (same paths, filtering, messages, exit codes).
- **Project-neutral** (AGENTS.md): defaults are sensible and overridable,
  never required.
- Helper lives in `src/hugoduncan/bb_task_lib/` as a pure function namespace.
- Small change: one intent (default-path resolution); argument parsing in
  general is out of scope.

## Requirements

- **R1** — A helper resolves effective paths from: explicit (positional)
  paths, a task's default paths, and an existence filter applied only to
  defaults. Returns data (paths, and whether nothing is left), not exits.
- **R2** — Each path-taking task's `run` accepts an optional opts map with
  `:default-paths`; when given, it replaces the task's built-in defaults.
  Zero-arg `run` keeps today's defaults. Example consumer `bb.edn`:

  ```clojure
  cljfmt {:requires ([hugoduncan.bb-task-lib.cljfmt :as cljfmt])
          :task (cljfmt/run {:default-paths ["src" "dev" "test"]})}
  ```
- **R3** — Positional paths on the command line still override
  `:default-paths`.
- **R4** — `--src` / `--test` are removed from `cljfmt` and `clj-kondo`;
  users pass `src` / `test` as literal positional paths instead
  (`bb cljfmt check src`). Intentional, user-visible CLI change: docstrings
  updated accordingly. _(user, 2026-12-18)_
- **R6** — Each task keeps its own "No paths to …" wording.
  _(user, 2026-12-18)_
- **R5** — All existing path-taking tasks use the helper; the duplicated
  logic is removed.

## Acceptance criteria

- **AC1** — Helper: no explicit paths, defaults `["src" "missing"]` →
  `["src"]`.
- **AC2** — Helper: explicit `["missing"]` → `["missing"]` (not filtered).
- **AC3** — Helper: no explicit paths, all defaults missing → reports
  nothing left.
- **AC4** — Each migrated task with zero-arg `run`: unchanged behaviour
  (existing tests pass), apart from R4.
- **AC6** — `--src` / `--test` no longer recognised by `cljfmt` /
  `clj-kondo`; `bb cljfmt check src` operates on `src` only.
- **AC5** — A task run with `{:default-paths ["dev"]}` and no positional
  paths operates on `dev` only; with a positional path, on that path only.

## Scope

Out of scope: a general shared CLI parser; changing default values; the
vale task itself (task 002).

## Notes

- `file-lengths` uses the same defaults (`["src" "test"]`, positional
  override) but does not filter missing default paths today; adopting the
  helper adds that filtering — a minor behaviour change, accepted as
  consistency.

- `gordian` is excluded: it passes all args straight to gordian (`proc/exec`),
  which does its own path auto-discovery; no default-path logic.
- `ref-report` is excluded: it takes no path args (reads a clojure-lsp dump).
  It does hard-code `/src/` and `/test/` URI classification — a separate
  project-neutrality concern, out of scope here (candidate task).
