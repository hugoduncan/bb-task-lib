# Steps — Task 001: `:trailing-newline`

## Slice 1 — Pure logic namespace + unit tests

- [ ] **1.1** Scaffold `src/hugoduncan/bb_task_lib/trailing_newline.clj` with
      pure `classify` (empty → binary/NUL-in-first-8KiB → needs-append →
      needs-trim/ok) and `corrected-bytes` (append / trim-to-one / identity).
      Check: functions compile; spot-evaluate representative byte arrays.
      Implements D2, R1–R5; unit-test fixtures listed in plan Step 1.1.
- [ ] **1.2** Add private `parse-opts` (cljfmt idiom): `--fix` → fix mode,
      else check; unknown `-` args are paths; defaults `{:fix false :paths
      ["src" "test"]}`. Check: parse spot-checks match plan edge cases.
      Implements A2, R6, R7.
- [ ] **1.3** Create `test/hugoduncan/bb_task_lib/trailing_newline_test.clj`
      with table-driven tests of `classify`/`corrected-bytes` covering AC1–AC5
      fixtures (empty, missing newline, ok, double/multiple newlines, NUL
      binary incl. NUL-beyond-8KiB boundary). Check: all green before commit.

## Slice 2 — I/O wiring, integration tests, registration

- [ ] **2.1** Add I/O layer: `fs/exists?`-filtered default paths,
      `walk-file-tree` + `:visit-file` visitor with `regular-file?` discovery
      (D4; design-steps DS7 — `walk-files` does not exist in current bb),
      whole-file byte read, classify-and-act with a factored outcome function
      returning per-file `{:path :status :action :error?}` entries (T1 seam;
      design "Outcome data shape"; no `System/exit` inside). Read/write
      failures and walk failures on non-existent explicit paths yield `:error?`
      outcomes, not exceptions (D7/DS7). Exit predicate (single definition,
      DS6): exit 1 iff any outcome has `:error? true` or `:status` in
      `{:needs-append :needs-trim}` — a repaired file counts as offending
      (D5/D7). Check: temp-dir manual run fixes violators, leaves
      compliant/binary/empty untouched, double-fix idempotent; unreadable/
      unwritable file reported and signalled via outcome data.
- [ ] **2.2** Integration tests in the same test file using `fs/create-temp-dir`:
      missing default dirs filtered (AC6) incl. all-paths-missing → empty
      outcomes, exit-0 signal (DS7); explicit non-existent path → one `:error?`
      outcome treated as offending (DS7/D7); check-mode default reports
      violators (AC7); fix-mode repaired-file outcomes signal failure per the
      DS6 predicate (D5); binary/empty absent from outcomes in both modes
      (AC4/AC5 wiring). Check: all green.
- [ ] **2.3** Add thin `run` (parse → if no paths after default filtering print
      "No paths to check." exit 0 (DS7) → walk → act → stderr report of
      offenders and I/O errors → exit via the DS6 predicate from Step 2.1,
      D5/D7/P3) and register `trailing-newline` in `bb.edn` mirroring
      the `file-lengths` shape (R10/P1). Check: smoke-run both modes on a
      scratch file; fix-mode idempotence; `bb clj-kondo` and `bb cljfmt` clean.
- [ ] **2.4** Make the test suite runnable: add a runnable `:test` alias to
      `deps.edn` with `:extra-paths ["test"]`, `com.cognitect/test-runner`
      extra-dep, and `:main-opts ["-m" "cognitect.test-runner"]` (T2 revised by
      DS8 — see plan Step 2.4 for the exact shape; also add `babashka/fs` to
      project deps or the alias). Check: `clojure -M:test` runs the suite from
      a single command, passes, and exits non-zero on failure.