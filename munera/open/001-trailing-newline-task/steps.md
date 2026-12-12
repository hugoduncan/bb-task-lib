# Steps — Task 001: `:trailing-newline`

## Slice 1 — Pure logic namespace + unit tests

- [ ] **1.1** Scaffold `src/hugoduncan/bb_task_lib/trailing_newline.clj` with
      pure `classify` (empty → binary/NUL-in-first-8KiB → needs-append →
      needs-trim/ok) and `corrected-bytes` (append / trim-to-one / identity).
      Check: functions compile; spot-evaluate representative byte arrays.
      Implements D2, R1–R5; unit-test fixtures listed in plan Step 1.1.
- [ ] **1.2** Add private `parse-opts` (cljfmt idiom): `--fix` → fix mode,
      else check; unknown `-` args are paths; defaults `{:fix false :paths
      ["src" "test"] :defaults? true}`, `:defaults? false` once any explicit
      path is given; **no filtering here** (DS13 — filtering lives in Step
      2.1). Check: parse spot-checks match plan edge cases. Implements A2, R6,
      R7.
- [ ] **1.3** Create `test/hugoduncan/bb_task_lib/trailing_newline_test.clj`
      with table-driven tests of `classify`/`corrected-bytes` covering AC1–AC5
      fixtures (empty, missing newline, ok, double/multiple newlines, NUL
      binary incl. NUL-at-index-8191/in-8192 boundary (DS12), all-newlines and
      CRLF-EOF fixtures per plan Step 1.1). Check: all green before commit via
      the interim bb invocation in plan Step 1.3 (`bb --classpath src -e …`;
      DS14 — `clojure.test` is a bb builtin, verified).

## Slice 2 — I/O wiring, integration tests, registration

- [ ] **2.1** Add I/O layer (**sole authority for walker mechanics and exit
      predicate**, superseding design's stale `walk-files`/Exit-codes text —
      DS11): per-argument `(fs/exists? p)` pre-check — missing path → one D7
      error outcome (no reliance on walker failure hooks; DS13); default paths
      (`:defaults? true`) filtered with `fs/exists?`, explicit paths never
      filtered; `walk-file-tree` with `{:follow-links true :visit-file …}`
      where the hook takes **2 args** `[file attrs]` and returns a walk action
      (D4; verified bb 1.13.231 — design-steps DS7/DS13); whole-file byte read,
      classify-and-act with a factored outcome function returning per-file
      `{:path :status :action :error? :message}` entries containing **only
      interesting** ones (`:needs-append`/`:needs-trim`, repaired files with
      their pre-repair status, and error entries — DS9); error entries carry
      `:status nil` + `:message`. Read/write failures yield `:error?` outcomes,
      not exceptions; catch read and write separately per file (D7/DS7). Exit
      predicate (single definition, DS6): exit 1 iff any outcome has
      `:error? true` or `:status` in `{:needs-append :needs-trim}` — a repaired
      file counts as offending (D5/D7). Check: temp-dir manual run fixes
      violators, leaves compliant/binary/empty untouched, double-fix idempotent;
      unreadable/unwritable file and missing explicit path reported and
      signalled via outcome data.
- [ ] **2.2** Integration tests in the same test file using `fs/create-temp-dir`:
      missing default dirs filtered (AC6) incl. all-paths-missing → empty
      outcomes + exit-0 signal via `run`'s defaults check (DS7/DS13); explicit
      non-existent path → one `:error?` outcome treated as offending
      (DS7/D7); check-mode default reports violators (AC7); fix-mode
      repaired-file outcomes signal failure per the DS6 predicate (D5);
      binary/empty **and `:ok`** files absent from outcomes in both modes
      (AC4/AC5 wiring, DS9c). Check: all green (interim bb invocation per plan
      Step 1.3 until 2.4 lands — DS14).
- [ ] **2.3** Add thin `run` (parse → if empty outcomes and `:defaults? true`,
      print "No paths to check." exit 0 (DS7/DS13) → act → stderr report: one
      line per outcome entry, fix mode reusing the check-mode offender wordings
      (DS10), I/O-error line printing `:message` (DS4/DS9b) → exit via the DS6
      predicate from Step 2.1, D5/D7/P3) and register `trailing-newline` in
      `bb.edn` mirroring the `file-lengths` shape (R10/P1). Check: smoke-run
      both modes on a scratch file; fix-mode idempotence; `bb clj-kondo` and
      `bb cljfmt` clean.
- [ ] **2.4** Make the test suite runnable: add a runnable `:test` alias to
      `deps.edn` with `:extra-paths ["test"]`, `com.cognitect/test-runner`
      extra-dep, and `:main-opts ["-m" "cognitect.test-runner"]` (T2 revised by
      DS8 — see plan Step 2.4 for the exact shape); add **`babashka/fs` to
      project `:deps`** — single choice, not alias-vs-deps either/or (DS14).
      Not a prerequisite for earlier steps' test gates (interim invocation,
      DS14). Check: `clojure -M:test` runs the suite from a single command,
      passes, and exits non-zero on failure.