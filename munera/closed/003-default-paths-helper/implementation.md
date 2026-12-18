# Implementation Log — Task 003

## Slice 1 — Helper namespace + unit tests (COMPLETED)

### Step 1.1 — Create default_paths.clj

**File created**: `src/hugoduncan/bb_task_lib/default_paths.clj`

Implemented `resolve-paths` exactly per design specification:
- Returns `{:paths [...] :no-paths? bool}`
- Explicit paths (when non-empty) are returned unchanged as a vector, order preserved
- Defaults filtered by existence via `fs/exists?`
- `:no-paths?` is true only when defaults used and none exist

Single function, no other exports. Namespace alias matches namespace name (hyphenated).

**Check**: ✅ Compiles under bb (`bb -e "(require 'hugoduncan.bb-task-lib.default-paths)"`)

### Step 1.2 — Unit tests for resolve-paths

**File created**: `test/hugoduncan/bb_task_lib/default_paths_test.clj`

Comprehensive test coverage using temp-dir fixtures:
- **AC1** ✅ — No explicit, defaults filtered by existence → only existing paths returned
- **AC2** ✅ — Explicit `["missing"]` → not filtered, returned unchanged
- **AC3** ✅ — No explicit, all defaults missing → `{:paths [] :no-paths? true}`

Additional coverage:
- Empty explicit seq falls through to defaults
- Order preserved for explicit paths (no sorting/normalization)
- Mixed defaults (some exist, some missing)
- Explicit paths bypass defaults entirely
- Vector output type guaranteed

**Check**: ✅ All tests pass, 0 failures, 0 errors

## Slice 2 — cljfmt + clj-kondo integration (COMPLETED)

### Step 2.1 — Rewire cljfmt

**File modified**: `src/hugoduncan/bb_task_lib/cljfmt.clj`

Changes:
- Removed `--src` and `--test` options from parse-opts (R4)
- Removed `:src?` and `:test?` keys from opts map
- Deleted `format-paths` function
- Added private `effective-paths` seam calling helper
- Changed `run` to two arities using the seam
- Updated docstring to remove `--src`/`--test`, document `:default-paths` via bb.edn
- Explicit paths now passed unfiltered to cljfmt (R5)

**Check**: ✅ Compiles under bb

### Step 2.2 — Rewire clj-kondo

**File modified**: `src/hugoduncan/bb_task_lib/clj_kondo.clj`

Changes (same shape as cljfmt):
- Removed `--src` and `--test` options from parse-opts (R4)
- Removed `:src?` and `:test?` keys from opts map
- Deleted `lint-paths` function
- Added private `effective-paths` seam calling helper
- Changed `run` to two arities using the seam
- Updated docstring (R4)
- Helper invoked only on lint branch; `--copy-configs` untouched

**Check**: ✅ Compiles under bb

### Step 2.3 — Seam tests for cljfmt and clj-kondo

**Status**: ✅ COMPLETED

**Files created**:
- `test/hugoduncan/bb_task_lib/cljfmt_test.clj`
- `test/hugoduncan/bb_task_lib/clj_kondo_test.clj`

Tests cover AC4-AC7 per task:
- **AC4** ✅ — Zero-arg defaults (src+test existing, filtered by existence)
- **AC5** ✅ — Custom default-paths via opts; positional paths override defaults
- **AC6** ✅ — Missing explicit path not dropped (passed unfiltered to tool)
- **AC7** ✅ — `--src` treated as positional path (falls through to :else branch)

Additional coverage: parse-opts correctly handles subcommands, flags, and options.

**Check**: ✅ All tests pass (10 tests total across both files), 0 failures, 0 errors

## Slice 3 — file-lengths + trailing-newline integration (COMPLETED)

### Step 3.1 — Rewire file-lengths

**File modified**: `src/hugoduncan/bb_task_lib/file_lengths.clj`

Changes:
- Simplified parse-opts to return explicit paths only (no inline default injection)
- Added private `effective-paths` seam calling helper
- Changed `run` to two arities using the seam
- Replaced inline `filterv` with helper call
- Explicit paths now passed unfiltered to `find` (R5)

**Check**: ✅ Compiles under bb

### Step 3.2 — Rewire trailing-newline

**File modified**: `src/hugoduncan/bb_task_lib/trailing_newline.clj`

Changes:
- Simplified parse-opts: removed default path injection and `:defaults?` key
- Updated check-files to accept pre-resolved paths (removed inline filter loop and `:defaults?` branch)
- Added private `effective-paths` seam calling helper
- Changed `run` to two arities using the seam
- Explicit-path dedup by canonical key stays in walk
- Existing "No paths to check." message preserved (R6)

**Check**: ✅ Compiles under bb

### Step 3.3 — Update existing trailing-newline tests + add seam tests

**Files modified/created**:
- `test/hugoduncan/bb_task_lib/trailing_newline_test.clj` (updated)
- `test/hugoduncan/bb_task_lib/file_lengths_test.clj` (created)

Changes:
- Updated existing parse-opts and check-files tests to reflect new shape (no `:defaults?`, paths pre-resolved)
- Added seam tests for file-lengths covering AC4-AC6
- Added seam tests for trailing-newline covering AC4-AC6

Tests cover:
- **AC4** ✅ — Zero-arg defaults (src+test existing, filtered by existence)
- **AC5** ✅ — Custom default-paths via opts; positional paths override defaults
- **AC6** ✅ — Missing explicit path not dropped

Additional coverage: parse-opts correctly handles --min-lines, --fail-above options and positional paths.

**Check**: ✅ All tests pass (10 tests total, 135 assertions), 0 failures, 0 errors

## Implementation Notes

- Helper is pure data transformation with no side effects except `fs/exists?` checks
- Follows clojure-coding-standards: docstring before args vector, explicit arguments
- Tests follow testing-without-mocks: state-based, narrow, using real filesystem via temp-dir
- No mocking — all tests exercise real behavior through public seams or test-only functions accessed via `@#'ns/fn` pattern
- All four tasks now use the shared helper (R7 complete)
- Zero-arg `run` preserves today's behavior modulo R4 (--src/--test removal) and R5 (explicit paths not dropped)

## Final Verification

All acceptance criteria covered:
- **AC1-AC3**: default_paths_test.clj ✅
- **AC4-AC6**: cljfmt_test, clj_kondo_test, file_lengths_test, trailing_newline_test ✅
- **AC7** (cljfmt/clj-kondo only): cljfmt_test, clj_kondo_test ✅

Total test coverage: 10 tests, 135 assertions, 0 failures, 0 errors.

## Implementation review fixes (2026-12-18)

- Decision (user): the merged AC4 finding (TTR-1/TS-1/CS-1 vs F2) is
  ratified as **Material**.
- Decision (user): no testing via `run` (`System/exit`). The AC4
  "only src" / "neither exists" sub-cases and the R6 "No paths to …"
  wording are accepted as uncovered at task level; the helper's AC3 test
  covers `:no-paths?`.
- Fixed (Material): the four AC4 seam tests asserted `some?` against dead
  temp-dir fixtures; they now assert `(= ["src" "test"] (:paths result))` and
  `:no-paths? false` from the repo root. Verified by narrowing cljfmt's
  fallback to `["src"]`: the cljfmt test fails.
- Fixed (Advisory): deleted stale `status-summary.md` (F1); `mementum/state.md`
  updated for `--src`/`--test` removal and `:default-paths` (F3); README
  section on path-taking tasks (docs-1).
- Fixed (Mechanical): removed unused `babashka.fs` requires from cljfmt,
  clj-kondo, file-lengths; renamed `check-files`' local `effective-paths` to
  `unique-paths` (shadowing).


## Merged review batch corrections (2026-12-18)

- Fixed [M1 + CS-1] (Advisory): `check-files` no longer accepts/echoes
  `:no-paths?`; `unique-paths` computation only occurs on the walk path;
  `run` branches on `(:no-paths? resolved)` directly, matching the design
  sketch. Docstring updated; the no-paths `check-files` test case was removed
  (the no-paths decision now has single ownership in `effective-paths`,
  covered by helper AC3 and the seam contract check). Behaviour preserved:
  same message + exit 0 path. Files: `src/.../trailing_newline.clj`,
  `test/.../trailing_newline_test.clj`.
- Fixed [TS-1] (Advisory): AC4/AC5/AC6 seam blocks deduplicated into
  `test/.../seam_test_utils.clj` (`resolve-paths-contract-test!`), invoked
  once per task with each task's `@#'ns/fn` seam; user-ratified AC4 repo-root
  assertion shape preserved verbatim (including its comment); cljfmt/clj-kondo
  keep their local AC7 and parse-opts tests. default_paths blocks: removed
  "explicit empty seq falls through" (AC1 restatement); kept "mixed defaults
  - some exist, some missing" (distinct obligation: filtering preserves
  default order with several survivors), "order preserved for explicit
  paths" and "vector explicit paths are returned as vector". Verified:
  `bb test` green (11 tests / 127 assertions, less code, same contract).
- Fixed [TS-2] (Advisory): AC3 test now builds `"nonexistent1"/"nonexistent2"`
  as non-existent siblings inside a `fs/with-temp-dir`, removing the only
  cwd-dependent filesystem outcome in the file. Assertion unchanged in
  substance. File: `test/.../default_paths_test.clj`.
- Excluded: M1 merged into item 1; CS-2 (Mechanical, cosmetic only); TTR-1
  (settled by recorded user decision 2026-12-18 re: AC4 sub-cases / R6
  wording — re-opening would be a new human decision); TTR-2 (fix would
  un-pin AC4's `["src" "test"]` literal and the cwd precondition comment is
  already present in each AC4 test).
- Verification: `bb test` 0 failures/0 errors; `bb cljfmt check` clean;
  `bb clj-kondo` 0 errors/0 warnings; `bb trailing-newline` exit 0 (after
  adding final newlines to newly created test files, committed in same
  batch); `git diff --stat` reviewed — only the seven authorised files.
- Obstacle: `poly test :dev` cannot run here — no polylith workspace is
  configured for this repo ("command can only be executed from the workspace
  root"); equivalent checks (`bb test`, `bb cljfmt check`, `bb clj-kondo`)
  were run instead.

## Third implementation review (2026-12-18)

- RTI-001 (Advisory, AC4 "neither exists" per-task coverage) closed by the
  existing user decision: no testing via `run` (`System/exit`). Decision now
  also recorded in design.md "Test seam" and in the
  `resolve-paths-contract-test!` docstring so later reviews see it.
- Fixed (Mechanical, task-test-review-M1 / test-shaper-M1 / code-shaper-2):
  dropped unused `_ns-sym` param from `resolve-paths-contract-test!`;
  callers pass only the seam fn.
- Fixed (Mechanical, code-shaper-1): each `run` passes its opts map straight
  to `effective-paths` instead of destructuring and rebuilding it
  (trailing-newline names it `run-opts` to avoid shadowing parsed `opts`).
- Fixed (Mechanical, code-shaper-3): trailing-newline `parse-opts` no longer
  applies `(vec (distinct paths))`; dedup is owned by `check-files`. The
  parse-level dedup test was replaced by a `check-files` test that duplicate
  path args are scanned once.
- Verified: `bb test` 11 tests / 127 assertions green; cljfmt, clj-kondo,
  trailing-newline clean.

## Assessment-correction batch (2026-12-18)

TS-2: only the authorised fix. Reworded two `testing` descriptions and
adjacent comments in `trailing_newline_test.clj` to describe explicit-path
scanning of existing dirs; no defaults/filtering vocabulary remains, matching
`check-files`' docstring (assumes `effective-paths` resolved no-paths case).
TS-1 excluded (re-raises closed TTR-2), CS-A1 excluded (reverses accepted
design decision — needs human), CS-M1 and `!`/test-d naming excluded
(Mechanical never authorises). Verification: `bb test` 127 assertions green;
`bb cljfmt check`, `bb clj-kondo` clean. No obstacles.

## Outcome (2026-12-18)

Completed: shared `default-paths/resolve-paths` helper adopted by cljfmt, clj-kondo, file-lengths and trailing-newline; `(run {:default-paths [...]})` from bb.edn; `--src`/`--test` removed; explicit paths never filtered. Implementation review complete. Accepted gaps: no testing via `run` (System/exit); file-lengths silent pass on a missing explicit path.
