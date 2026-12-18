# Steps — Task 003: Extract a shared default-paths helper

## Slice 1 — Helper namespace + unit tests

- [x] **1.1** Create `src/hugoduncan/bb_task_lib/default_paths.clj` with
      `resolve-paths` exactly as specified in design "Helper: interface and
      semantics". Namespace alias `default-paths`. Check: compiles under bb.
      Implements R1.
- [x] **1.2** Create `test/hugoduncan/bb_task_lib/default_paths_test.clj` with
      temp-dir fixtures covering AC1 (defaults filtered by existence), AC2
      (explicit paths returned unchanged), AC3 (all defaults missing → no-paths).
      Also test: empty explicit seq falls through; order preserved. Check: all
      green via bb test invocation before commit.

## Slice 2 — cljfmt + clj-kondo integration

- [x] **2.1** Rewire `cljfmt.clj`: remove `--src`/`--test` from `parse-opts`
      and `:src?`/`:test?` keys; delete `format-paths`; add private
      `effective-paths` seam calling `resolve-paths`; change `run` to two arities
      using the seam; update docstring. Preserves "No paths to format." message
      (R6); passes explicit paths unfiltered (R5). Implements R2–R5, R7 for
      cljfmt. Check: compiles; spot-eval seam.
- [x] **2.2** Rewire `clj_kondo.clj`: same shape as 2.1 — remove `--src`/`--test`,
      delete `lint-paths`, add seam, two-arity `run`. Helper invoked only on lint
      branch; `--copy-configs` untouched. Update docstring. Implements R2–R5, R7
      for clj-kondo. Check: compiles; spot-eval seam.
- [x] **2.3** Create/extend seam tests for cljfmt and clj-kondo using temp-dir
      fixtures and `@#'ns/fn` access. Cover AC4 (zero-arg defaults), AC5
      (`:default-paths` opts), AC6 (missing explicit path not dropped), AC7
      (`--src` treated as positional path). Check: all green before commit.

## Slice 3 — file-lengths + trailing-newline integration

- [x] **3.1** Rewire `file_lengths.clj`: simplify `parse-opts` to return explicit
      paths only; add `effective-paths` seam; change `run` to two arities; replace
      inline `filterv` with helper call. Preserves existing no-paths message (R6);
      explicit paths reach `find` unfiltered (R5). Implements R2–R3, R5, R7 for
      file-lengths. Check: compiles; spot-eval seam.
- [x] **3.2** Rewire `trailing_newline.clj`: simplify `parse-opts` (remove
      default path injection and `:defaults?` key); update `check-files` to accept
      pre-resolved paths (no inline filter loop, no `:defaults?` branch); add
      `effective-paths` seam; change `run` to two arities. Preserves existing
      no-paths message (R6). Dedup by canonical key stays in walk. Implements
      R2–R3, R5, R7 for trailing-newline. Check: compiles; spot-eval seam.
- [x] **3.3** Update existing `trailing_newline_test.clj`: fix tests asserting
      `:defaults? true` from `parse-opts` and tests passing `:defaults?` to
      `check-files`. Add seam tests for file-lengths and trailing-newline covering
      AC4 (zero-arg defaults), AC5 (`:default-paths` opts), AC6 (missing explicit
      path not dropped). Check: all green before commit.

## Follow-up Items

(None remaining — all steps completed)

## Review-correction batch (2026-12-18, merged advisory assessment)

- [x] **M1 + CS-1** `check-files` no-paths ownership and dead computation:
      moved `unique-paths` inside the walk path, dropped `:no-paths?` from
      `check-files` input/output, `run` branches on `(:no-paths? resolved)`;
      docstring updated; no-paths check-files test removed (covered at seam /
      helper AC3). Verified: `bb test`, `bb cljfmt check`, `bb clj-kondo` clean.
- [x] **TS-1** deduplicate seam-test blocks and trim redundant helper-test
      blocks: added shared `seam-test-utils/resolve-paths-contract-test!`
      invoked once per task with each task's `@#'ns/fn` seam; AC4 repo-root
      assertion shape preserved verbatim; default_paths_test: AC1
      restatement "explicit empty seq falls through" removed; "mixed
      defaults" kept (default order preserved with several survivors) and
      "order preserved" kept (distinct obligations). Verified: `bb test` green with equal behavioural coverage.
- [x] **TS-2** make AC3 helper test deterministic: missing names now built
      as non-existent siblings inside a `fs/with-temp-dir`. Verified:
      `bb test` green; assertion unchanged in substance.

## Assessment-correction batch (2026-12-18)

- [x] **TS-2** Reworded stale `testing` descriptions and adjacent comments in
      `trailing_newline_test.clj`: removed "defaults mode"/"defaults
      composition"/"missing dirs are filtered" vocabulary that contradicted the
      R5 invariant; now describe explicit-path scanning of existing
      directories, consistent with `check-files`' docstring. No assertion,
      fixture or production-code change. Verified: `bb test` green (127
      assertions), `bb cljfmt check` and `bb clj-kondo` clean; read-back
      comments match the docstring.
