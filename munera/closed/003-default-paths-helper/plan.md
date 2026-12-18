# Plan — Task 003: Extract a shared default-paths helper

## Implementation strategy

Three vertical slices in dependency order. Each slice ends with green tests and
a commit; no slice leaves the repo broken.

- **Slice 1 — helper + unit tests**: new namespace
  `hugoduncan.bb-task-lib.default-paths` with `resolve-paths`, plus its test
  cluster (AC1–AC3). No task changes yet.
- **Slice 2 — integrate cljfmt and clj-kondo**: remove `--src`/`--test` from
  both parsers, delete `format-paths`/`lint-paths`, wire helper via a per-task
  `effective-paths` seam, update docstrings, add seam tests (AC4–AC7). Two
  tasks in one slice because their changes are structurally identical.
- **Slice 3 — integrate file-lengths and trailing-newline**: rewire both to the
  helper, remove inline default/filter logic, update existing trailing-newline
  tests that pin `:defaults?`, add seam tests (AC4–AC6).

## Steps

### Slice 1 — Helper namespace

#### Step 1.1 — Create `default-paths` namespace with `resolve-paths`

Prerequisites: none.

Create `src/hugoduncan/bb_task_lib/default_paths.clj`:

```clojure
(ns hugoduncan.bb-task-lib.default-paths
  (:require [babashka.fs :as fs]))
```

Implement `resolve-paths` exactly as specified in design "Helper: interface and
semantics". Single function, no other exports. Implements R1.

Namespace alias: `default-paths` (hyphenated, matches namespace).

Check: compiles under bb (`bb -e "(require 'hugoduncan.bb-task-lib.default-paths)"`).

#### Step 1.2 — Unit tests for `resolve-paths`

Prerequisites: 1.1.

Create `test/hugoduncan/bb_task_lib/default_paths_test.clj`. Temp-dir fixtures
for existence checks; table-driven. Covers AC1–AC3:

- **AC1** — no explicit, defaults `["src" "missing"]` (only `src` exists) →
  `{:paths ["src"] :no-paths? false}`
- **AC2** — explicit `["missing"]` → `{:paths ["missing"] :no-paths? false}`
  (not filtered)
- **AC3** — no explicit, all defaults missing → `{:paths [] :no-paths? true}`

Also test: explicit empty seq falls through to defaults; order preserved for
explicit paths.

Check: all green via bb test invocation (`bb --classpath src:test -e "..."`)
before commit.

### Slice 2 — cljfmt + clj-kondo integration

#### Step 2.1 — Rewire cljfmt

Prerequisites: Slice 1 committed.

In `src/hugoduncan/bb_task_lib/cljfmt.clj`:

1. Remove `--src`, `--test` cases from `parse-opts`; remove `:src?`, `:test?`
   keys from the opts map. Unknown args (including literal `--src`) fall through
   to positional paths via the existing `:else` branch — R4, AC7.
2. Delete `format-paths`.
3. Add private seam `(defn- effective-paths [parsed-opts {:keys [default-paths]}])`
   that calls `resolve-paths` with parsed paths and
   `(or default-paths ["src" "test"])`. Returns the helper's output map.
4. Change `run` to two arities: `(run)` delegates to `(run {})`; `(run opts)`
   uses `effective-paths` instead of inline `filterv (format-paths ...)`. On
   `:no-paths?`, print "No paths to format." and exit 0 (R6). Pass `:paths`
   unfiltered to cljfmt tool invocation (R5).
5. Update docstring: remove `--src`/`--test`; document `:default-paths` via
   consumer's `bb.edn`.

Check: compiles; spot-eval seam with mock args.

#### Step 2.2 — Rewire clj-kondo

Prerequisites: Slice 1 committed (can land in same commit as 2.1).

In `src/hugoduncan/bb_task_lib/clj_kondo.clj`:

Same shape as Step 2.1: remove `--src`/`--test`, delete `lint-paths`, add
`effective-paths` seam, two-arity `run`. The helper is invoked only on the lint
branch; `--copy-configs` branch untouched (design "clj-kondo" integration). On
`:no-paths?`, print task's existing no-paths message and exit 0. Update
docstring (R4).

Check: compiles; spot-eval seam.

#### Step 2.3 — Seam tests for cljfmt and clj-kondo

Prerequisites: 2.1, 2.2.

Create/extend test files using the `@#'ns/fn` access pattern (as in
`trailing_newline_test.clj`) against temp-dir fixtures. Cover per task:

- **AC4** — zero-arg path resolution: `src`+`test` exist → both; only `src` →
  `[src]`; neither → `:no-paths? true`.
- **AC5** — `{:default-paths ["dev"]}` no positional → `["dev"]`; with
  positional `lib` → `["lib"]`.
- **AC6** — positional `missing` → present in paths, not dropped, `:no-paths?`
  false.
- **AC7** (cljfmt/clj-kondo only) — parse-opts treats `--src` as a positional
  path (appears in parsed paths list); `bb cljfmt check src` → only `src`.

Check: all green before commit.

### Slice 3 — file-lengths + trailing-newline integration

#### Step 3.1 — Rewire file-lengths

Prerequisites: Slice 1 committed.

In `src/hugoduncan/bb_task_lib/file_lengths.clj`:

1. Simplify `parse-opts` to return explicit paths only (no inline default
   selection). The current code likely already does `["src" "test"]` as a
   literal in the parser — remove it; paths become user-provided-only from the
   parser's perspective.
2. Add private `effective-paths` seam calling `resolve-paths` with parsed
   explicit paths and `(or default-paths ["src" "test"])`.
3. Change `run` to two arities. Replace `filterv` call with helper invocation.
   On `:no-paths?`, print task's existing no-paths message and exit 0. Pass
   `:paths` unfiltered to `find` (R5; missing explicit path yields no output
   and exit 0 via find — kept per requirements question).

Check: compiles; spot-eval seam.

#### Step 3.2 — Rewire trailing-newline

Prerequisites: Slice 1 committed (can land in same commit as 3.1).

In `src/hugoduncan/bb_task_lib/trailing_newline.clj`:

1. Simplify `parse-opts`: remove built-in default path injection; return
   explicit paths only. Remove `:defaults?` key from the opts map.
2. Update `check-files` to accept pre-resolved `{:paths :no-paths?}` instead of
   raw opts with `:defaults?`; remove inline filter loop and `:defaults?`
   branch. The explicit-path dedup by canonical key stays in the walk.
3. Add private `effective-paths` seam (same shape as other tasks).
4. Change `run` to two arities using the seam. Existing no-paths message
   preserved (R6).

Check: compiles; spot-eval seam.

#### Step 3.3 — Update existing trailing-newline tests + add seam tests

Prerequisites: 3.1, 3.2.

Update `test/hugoduncan/bb_task_lib/trailing_newline_test.clj`:

- Tests that assert `parse-opts` returns `:paths ["src" "test"] :defaults?
  true` — update to reflect new shape (no `:defaults?`; defaults resolved by
  helper in seam). Per design-steps resolution, tests are updated in the same
  change.
- Tests passing `:defaults?` to `check-files` — remove that key; pass pre-resolved
  paths instead.

Add seam tests for file-lengths and trailing-newline (AC4–AC6, per task), using
temp-dir fixtures and `@#'ns/fn` pattern. AC7 not applicable (no `--src`/`--test`).

Check: all green before commit.

## Coverage check

| Criterion | Slice/Step |
|-----------|------------|
| R1        | 1.1 (`resolve-paths`) |
| R2        | 2.1–2.2, 3.1–3.2 (two-arity `run` with `:default-paths`) |
| R3        | 1.1 (explicit branch priority) + seam tests in 2.3/3.3 |
| R4        | 2.1, 2.2 (`--src`/`--test` removal), AC7 tested in 2.3 |
| R5        | 2.1–2.2, 3.1–3.2 (explicit paths unfiltered) |
| R6        | 2.1–2.2, 3.1–3.2 (task-specific messages preserved) |
| R7        | 2.1–2.2, 3.1–3.2 (helper replaces duplicated logic) |
| AC1–AC3   | 1.2 |
| AC4–AC6   | 2.3, 3.3 (per-task seam tests) |
| AC7       | 2.3 (cljfmt/clj-kondo parser assertions) |

All acceptance criteria and requirements covered by at least one step. No gaps.

## Decisions

- **D1 — Two tasks per integration slice** (cljfmt+clj-kondo, then
  file-lengths+trailing-newline): the first pair share `--src`/`--test` removal
  and are structurally identical; the second pair have different parsers but
  the same helper-integration shape. Grouping reduces redundant context-switch
  without creating oversized commits.
- **D2 — Per-task `effective-paths` seam rather than testing `run`**: design's
  rationale preserved — `run` calls `System/exit`; the seam is the smallest
  boundary where all requirements compose observably without tool invocation or
  process exit.