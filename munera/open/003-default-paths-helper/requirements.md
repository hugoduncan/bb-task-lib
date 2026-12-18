# Task 003 — Extract a shared default-paths helper

## Purpose

Every path-taking task re-implements the same default-path convention, and
the defaults (`src`, `test`) are hard-coded. Extract the convention into one
helper, and let a consuming project's `bb.edn` set a task's default paths
when it registers the task. Prerequisite for task 002 (vale), whose sensible
defaults are prose paths, not `src`/`test`.

## Current behaviour (duplicated, inconsistent)

Path-taking tasks: `cljfmt`, `clj-kondo`, `file-lengths`, `trailing-newline`.

- Positional path args override defaults.
- With no positional paths, defaults are `["src" "test"]`
  (`cljfmt`/`clj-kondo` can narrow these with `--src` / `--test`).
- Existence filtering differs:
  - `cljfmt` (`cljfmt.clj` `run`), `clj-kondo` (`clj_kondo.clj:92`) and
    `file-lengths` (`file_lengths.clj:51`) apply `fs/exists?` to **all**
    paths, default and explicit; a missing explicit path is dropped silently.
  - `trailing-newline` filters only default paths; explicit paths are
    passed on unfiltered.
- No remaining paths → print a task-specific "No paths to …" and exit 0.
- `run` takes no arguments in every task.

Consequence today: `bb cljfmt check scr` (typo) prints "No paths to format."
and exits 0 — a CI gate passes having checked nothing.

## Constraints

- **Behaviour-preserving except R4 and R5**: with no new config, every task
  otherwise behaves as today (same default paths, messages, exit codes).
- **Project-neutral** (AGENTS.md): defaults are sensible and overridable,
  never required.
- Helper lives in `src/hugoduncan/bb_task_lib/`; it does not print or exit,
  and its only side effect is checking whether paths exist.
- Small change: one intent (default-path resolution); argument parsing in
  general is out of scope.

## Requirements

- **R1** — A helper resolves effective paths from explicit (positional)
  paths and a task's default paths. Explicit paths, when present, are
  returned unchanged; otherwise defaults are returned filtered by
  existence. It returns data (the paths, and whether none remain); it does
  not print or exit.
- **R2** — The `run` of each of `cljfmt`, `clj-kondo`, `file-lengths` and
  `trailing-newline` accepts an optional opts map with `:default-paths`;
  when given, it replaces the task's built-in defaults. Zero-arg `run`
  keeps `["src" "test"]`. Example consumer `bb.edn`:

  ```clojure
  cljfmt {:requires ([hugoduncan.bb-task-lib.cljfmt :as cljfmt])
          :task (cljfmt/run {:default-paths ["src" "dev" "test"]})}
  ```
  Project context channels (AGENTS.md `λtask`): the consumer's `bb.edn`
  supplies defaults via the `run` opts map; the command line supplies
  explicit path args. _(user, 2026-12-18; requirements-questions.md)_
- **R3** — Positional paths on the command line override `:default-paths`.
- **R4** — `--src` / `--test` are removed from `cljfmt` and `clj-kondo`;
  users pass `src` / `test` as literal positional paths instead
  (`bb cljfmt check src`). Intentional user-visible change; docstrings
  updated. A removed `--src` / `--test` gets no special handling: like any
  other unrecognised argument it is passed through as a positional path
  (unfiltered, per R5), and the outcome is left to the tool.
  _(user, 2026-12-18; requirements-questions.md)_
- **R5** — No task filters explicit paths: `cljfmt`, `clj-kondo` and
  `file-lengths` stop dropping missing explicit paths and pass them to the
  underlying tool/walk, which decides the outcome. Intentional user-visible
  change, making all four tasks consistent with `trailing-newline`.
  For `file-lengths`, the existing `find` handling is kept: a missing
  explicit path yields no output and exit 0 (still a silent pass; out of
  scope). _(user, 2026-12-18; requirements-questions.md)_
- **R6** — Each task keeps its own "No paths to …" wording.
  _(user, 2026-12-18)_
- **R7** — `cljfmt`, `clj-kondo`, `file-lengths` and `trailing-newline` all
  use the helper; their duplicated default-path logic is removed.

## Acceptance criteria

Helper (unit-tested):

- **AC1** — No explicit paths, defaults `["src" "missing"]` (only `src`
  exists) → `["src"]`.
- **AC2** — Explicit `["missing"]` → `["missing"]` (not filtered).
- **AC3** — No explicit paths, all defaults missing → reports none remain.

Per task — each of `cljfmt`, `clj-kondo`, `file-lengths`,
`trailing-newline`, verified by a test of that task's path resolution
(the seam between arg parsing and tool invocation):

- **AC4** — Zero-arg `run`, no positional paths, project with `src` and
  `test` → operates on `["src" "test"]`; with only `src` → `["src"]`;
  with neither → that task's "No paths to …" message and exit 0.
- **AC5** — `run {:default-paths ["dev"]}`, no positional paths →
  operates on `dev` only; with positional `lib` → operates on `lib` only.
- **AC6** — Positional path `missing` (nonexistent) → `missing` is passed
  to the tool/walk, not dropped, and the run does not report
  "No paths to …".
- **AC7** — (`cljfmt`, `clj-kondo` only) `--src` / `--test` are not
  recognised as options; `bb cljfmt check src` operates on `src` only;
  `bb cljfmt check --src` passes `--src` to the tool as a positional path.

## Scope

Out of scope: a general shared CLI parser; changing default values; the
vale task itself (task 002); the exit behaviour of each tool when given a
missing path (whatever the tool does), including `file-lengths`' silent
pass via `find`.

## Notes

- `gordian` is excluded: it passes all args straight to gordian
  (`proc/exec`), which does its own path auto-discovery.
- `ref-report` is excluded: it takes no path args (reads a clojure-lsp
  dump). It hard-codes `/src/` and `/test/` URI classification — a
  separate project-neutrality concern, out of scope (candidate task).
