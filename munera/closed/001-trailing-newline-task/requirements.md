# Task 001 — Add a :trailing-newline bb task

## Purpose

Enforce that source and test files end with exactly one trailing newline (POSIX
text-file convention), so editors, diffs, and tooling never report
`\ No newline at end of file` noise.

The task should be usable in two modes:

- **check** — non-destructive; exit non-zero listing offending files (CI gate)
- **fix**  — make the trailing bytes correct: append a missing newline, strip
  surplus trailing newlines down to exactly one; skip binary files

Reference shell idiom the fix mode must remain equivalent to, even though the
implementation will likely be Clojure/Babashka:

```sh
# portable check-and-append (works in any shell, any OS)
[ -n "$(tail -c1 file)" ] && echo >> file
```

## Wider project requirements and decisions that constrain this task

- **Task shape** (project manifest): the task must be registered in the project's
  `bb.edn` tasks map with `:doc`, `:requires`, `:task` sub-map, matching
  existing tasks (`:file-lengths`, `:clj-kondo`, `:cljfmt`). _(corrected
  2026-12-12 — original text said `:files`, contradicting the cited precedents)_
- **Project-neutral implementation** (AGENTS.md): the task code lives in
  `src/hugoduncan/bb_task_lib/` as a pure function namespace with a `run` entry,
  must be correct for any project using the library (no embedded knowledge).
- **CLI conventions**: default paths follow the `filter-default-paths` pattern —
  sensible defaults (`src/`, `test/` when no positional args), overridable by
  positional path arguments; existing dirs filtered with `fs/exists?`.
- **Exit-code convention**: gate-style tasks exit non-zero on failure
  (`:file-lengths` precedent); fix mode should be idempotent.

## Requirements

- **R1** — Given a file whose last byte is not a newline, in check mode the task
  reports the file and exits non-zero; in fix mode it appends a single trailing
  newline and the run exits zero (non-zero is reserved for problems with the
  fix itself, e.g. I/O errors) — matching the `cljfmt` precedent. Compliant
  no-op runs exit zero. _(decision C9 supersedes C8's "fix mode still exits
  non-zero" ruling)_
- **R2** — Given a file whose trailing bytes are exactly one newline (`...\n` but
  not `...\n\n`), the task never modifies it and exits zero in both modes
  (idempotent; no churn on compliant files). _(decided C4)_
- **R3** — Given a file ending in two or more newlines (`...\n\n...`), in check
  mode the task reports it and exits non-zero; in fix mode it strips surplus
  trailing newlines so exactly one remains. _(decided C4)_
- **R4** — Empty files are left unmodified (no synthetic newline added).
  _(decided A3)_
- **R5** — Binary files (detected by a heuristic, e.g. NUL byte or decode
  failure) are skipped entirely: never reported, never modified. The specific
  heuristic is a design choice; the outcome guarantee is the obligation.
  _(decided C7)_
- **R6** — Default paths are `src/` and `test/` when no positional arguments are
  given; non-existent default dirs are silently filtered (per existing convention).
- **R7** — A `--fix` flag selects fix mode; the default is check mode. _(decided A2)_
- **R8** — The implementation uses Babashka/Clojure only — no external binaries or
  shell dependency — and supports macOS and Linux as a minimum platform obligation
  (this rules out designs relying on single-vendor CLI tooling such as `sed -i`).
  _(decided C5)_
- **R9** — Offending files are reported to the user and the task exits non-zero;
  the output stream is a design choice (stderr used by precedent tasks, not a rule).
  _(decided C3)_
- **R10** — Registered in the project's `bb.edn` as `:trailing-newline` with doc
  one-liner, in the established task-shape. _(decided C1 — README clause removed;
  no per-task README convention exists)_

## Competing requirements / trade-offs

- **Safety of fix vs simplicity**: the portable `tail -c1 && echo >>` idiom is
  simple and battle-tested, but only covers appending; surplus-newline stripping
  (R3) forces a read/rewrite design in Babashka rather than pure shell
  append. For typical source files either memory profile is fine.
- **Check vs fix as default**: check-as-default matches library gate tasks and
  CI safety; fix-as-default is more convenient locally but destructive by
  accident. Resolved: check default (A2).

## Scope

In scope: one new task namespace, manifest registration, the check/fix logic
(append missing newline, strip surplus trailing newlines) with binary-file skip,
tests for the logic.

Out of scope (separate tasks if wanted): a general "file hygiene" suite task;
configurable newline style (CRLF handling); pre-commit-hook integration;
fixing existing violations across projects.

## Domain / range

- **Input domain**: filesystem paths (files) under project dirs; CLI args
  `[--fix] [paths...]`.
- **Output domain**: check mode → user-visible report of offending files + exit
  code {0,1}; fix mode → byte-level file modification (exactly one trailing
  newline) + exit code {0,1}. I/O error behaviour is unspecified: no requirement
  constrains it beyond "not silently successful". _(decided C6)_

## Acceptance criteria

Each verifiable; test cluster in the task namespace.

- **AC1** — A regular text file `a\nb` (no final newline) → check reports it and
  exits 1; fix makes content `a\nb\n`. _(R1, R2)_
- **AC2** — File `a\nb\n` → check exits 0 silently; fix leaves bytes unchanged
  (byte-identical). _(R2)_
- **AC3** — File `a\nb\n\n` → check reports it and exits 1; fix makes content
  `a\nb\n`. Also `a\nb\n\n\n\n` → fix yields `a\nb\n`. _(R3, C4)_
- **AC4** — Empty file → both modes exit 0 and leave it empty. _(R4, A3)_
- **AC5** — Binary file (contains NUL byte) with no trailing newline → both modes
  exit 0, never modified/reported. _(R5)_
- **AC6** — With no path arguments, only files under `src/` and `test/` are
  considered; missing default dirs do not cause errors. _(R6)_
- **AC7** — Default (no `--fix`) is check mode: violating file → exit non-zero.
  _(R7, A2)_

_(Idempotence of fix — old AC7 — is composition of AC1 and AC2; removed per C2.)_

## Resolved ambiguities (user decisions, 2026-12-12)

- **A1 (scope)**: resolved — all text files under default paths (`src/` + `test/`).
- **A2 (mode default)**: resolved — check by default; fix is opt-in via `--fix`.
- **A3 (empty files)**: resolved — empty files stay empty.

## Challenge decisions (2026-12-12, user)

- **C1**: accepted — README documentation clause removed from registration requirement.
- **C2**: accepted — redundant idempotence AC consolidated into AC1+AC2.
- **C3**: accepted — report stream decoupled; non-zero exit + user-visible report is the obligation.
- **C4**: accepted with scope expansion — surplus trailing newlines are stripped in
  fix mode and reported in check mode (new requirement 3, new AC3). The task now
  enforces "exactly one" as originally stated in Purpose.
- **C5**: accepted — macOS + Linux retained as an explicit minimum platform
  obligation; rationale: keeps single-vendor CLI tooling (e.g. `sed -i`) out of
  plausible designs.
- **C6**: accepted — I/O-error clause removed from output domain; unspecified,
  only "not silently successful" retained.
- **C7**: accepted — binary-detection heuristic is a design choice; outcome
  guarantee (never report/modify binaries) is the requirement.
- **C8** (2026-12-12, plan-review resolution): fix mode exits non-zero when it
  repaired files, superseding R1's original "exits zero" wording (design D5).
  _(superseded by C9)_
- **C9** (2026-12-12, user decision): fix mode exits zero on successful repair;
  non-zero is reserved for problems with the fix itself (I/O errors) — matching
  the verified `cljfmt` precedent. Supersedes C8; design D5 revised accordingly.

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