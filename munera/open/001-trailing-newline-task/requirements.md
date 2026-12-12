# Task 001 — Add a :trailing-newline bb task

## Purpose

Enforce that source and test files end with exactly one trailing newline (POSIX
text-file convention), so editors, diffs, and tooling never report
`\ No newline at end of file` noise.

The task should be usable in two modes:

- **check** — non-destructive; exit non-zero listing offending files (CI gate)
- **fix**  — append the missing newline (portable idiom), skipping binary files

Reference shell idiom the fix mode must remain equivalent to, even though the
implementation will likely be Clojure/Babashka:

```sh
# portable check-and-append (works in any shell, any OS)
[ -n "$(tail -c1 file)" ] && echo >> file
```

## Wider project requirements and decisions that constrain this task

- **Task shape** (`bbum.edn` manifest): the task must be registered as an entry
  in the `:tasks` map with `:doc`, `:files`, `:task` sub-map, matching existing
  tasks (`:file-lengths`, `:clj-kondo`, `:cljfmt`). Registered tasks are inserted
  alphabetically by bbum.
- **Project-neutral implementation** (AGENTS.md): the task code lives in
  `src/hugoduncan/bb_task_lib/` as a pure function namespace with a `run` entry,
  must be correct for any project using the library (no embedded knowledge).
- **CLI conventions**: default paths follow the `filter-default-paths` pattern —
  sensible defaults (`src/`, `test/` when no positional args), overridable by
  positional path arguments; existing dirs filtered with `fs/exists?`.
- **Exit-code convention**: gate-style tasks exit non-zero on failure
  (`:file-lengths` precedent); fix mode should be idempotent.

## Requirements

1. Given a file whose last byte is not a newline, in check mode the task reports
   the file and exits non-zero; in fix mode it appends a single trailing newline
   and exits zero.
2. Given a file that already ends with a newline, the task never modifies it and
   exits zero in both modes (idempotent; no churn on trailing-newline-only diffs).
3. Empty files are left unmodified (no synthetic newline added). _(decided A3)_
4. Binary files (detected by a heuristic, e.g. NUL byte in first chunk or
   non-UTF8/decode failure) are skipped entirely: never reported, never modified.
5. Default paths are `src/` and `test/` when no positional arguments are given;
   non-existent default dirs are silently filtered (per existing convention).
6. A `--fix` flag selects fix mode; the default is check mode. _(decided A2)_
7. The implementation uses Babashka/Clojure only — no external binaries — and
   works on macOS and Linux under any shell.
8. Registered in `bbum.edn` as `:trailing-newline` with doc one-liner, in the
   established task-shape; dogfooded usage documented in README if that is the
   existing pattern.

## Competing requirements / trade-offs

- **Safety of fix vs simplicity**: the portable `tail -c1 && echo >>` idiom is
  simple and battle-tested, but a Clojure implementation reading/rewriting bytes
  can avoid rewriting whole file content (memory) — for typical source files
  either is fine; in-place byte append preserves mtime-independent content.
- **Check vs fix as default**: check-as-default matches library gate tasks and
  CI safety; fix-as-default is more convenient locally but destructive by
  accident. Requirement 6 currently assumes check default.

## Scope

In scope: one new task namespace, manifest registration, the check/fix logic
with binary-file skip, tests for the logic.

Out of scope (separate tasks if wanted): a general "file hygiene" suite task;
configurable newline style (CRLF handling); pre-commit-hook integration;
fixing existing violations across projects.

## Domain / range

- **Input domain**: filesystem paths (files) under project dirs; CLI args
  `[--fix] [paths...]`.
- **Output domain**: check mode → report to stderr + exit code {0,1}; fix mode →
  byte-level file modification (append exactly `\n`) + exit {0, non-zero on I/O
  error}.

## Acceptance criteria

Each verifiable; test cluster in the task namespace.

1. A regular text file `a\nb` (no final newline) → check reports it and exits
   1; fix makes content `a\nb\n`. _(rules 1, 2)_
2. File `a\nb\n` → check exits 0 silently; fix leaves bytes unchanged
   (byte-identical). _(rule 2)_
3. Empty file → both modes exit 0 and leave it empty. _(rule 3, A3)_
4. Binary file (contains NUL byte) with no trailing newline → both modes exit 0,
   never modified/reported. _(rule 4)_
5. With no path arguments, only files under `src/` and `test/` are considered;
   missing default dirs do not cause errors. _(rule 5)_
6. Default (no `--fix`) is check mode: violating file → exit non-zero. _(rule 6, A2)_
7. Fixing an already-fixed tree changes nothing (idempotence, AC1+AC2 combined).

## Resolved ambiguities (user decisions, 2026-12-12)

- **A1 (scope)**: resolved — all text files under default paths (`src/` + `test/`).
- **A2 (mode default)**: resolved — check by default; fix is opt-in via `--fix`.
- **A3 (empty files)**: resolved — empty files stay empty.

No remaining ambiguities; requirements ready for design.

## Causes of complexity

**Inherent**: file-type detection is heuristic (binary vs text); byte-exact
append semantics; cross-platform paths via babashka.fs.

**Incidental risks**: hand-rolled arg parsing duplicating other tasks' patterns
(candidate for a shared parser later — out of scope here); binary-detection
threshold choices (chunk size) that don't need to be clever.

## Criticality / maturity

Low-criticality developer tooling: worst realistic failure is spurious modification
of a file in fix mode, which git recovers. This argues for conservative defaults
(check by default, skip binaries) rather than elaborate machinery. Marked as
assumed context; correct me if this task will gate releases (then check-mode
report quality matters more).