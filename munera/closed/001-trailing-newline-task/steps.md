# Steps — Task 001: `:trailing-newline`

## Slice 1 — Pure logic namespace + unit tests

- [x] **1.1** Scaffold `src/hugoduncan/bb_task_lib/trailing_newline.clj` with
      pure `classify` (empty → binary/NUL-in-first-8KiB → needs-append →
      needs-trim/ok) and `corrected-bytes` (append / strip trailing `\n` run +
      append one / identity). Check: functions compile; spot-evaluate
      representative byte arrays. Implements D2, R1–R5; unit-test fixtures listed
      in plan Step 1.1 — plain-LF cases only (DS15 dropped the CRLF claims;
      DS16 pinned all-newlines statuses: `"\n\n"` → `{:needs-trim}` corrected
      `"\n"`, `"\n"` alone → `{:ok}` unchanged, zero-byte strip → single `\n`).
- [x] **1.2** Add private `parse-opts` (cljfmt idiom): `--fix` → fix mode,
      else check; unknown `-` args are paths; explicit paths deduplicated,
      first-given order preserved (DS25); defaults `{:fix false :paths
      ["src" "test"] :defaults? true}`, `:defaults? false` once any explicit
      path is given; **no filtering here** (DS13 — filtering lives in Step
      2.1). Check: parse spot-checks match plan edge cases (incl. duplicate
      explicit paths). Implements A2, R6, R7.
- [x] **1.3** Create `test/hugoduncan/bb_task_lib/trailing_newline_test.clj`
      with table-driven tests of `classify`/`corrected-bytes` covering AC1–AC5
      fixtures (empty, missing newline, ok, double/multiple newlines, NUL
      binary incl. NUL-at-index-8191/in-8192 boundary (DS12), all-newlines
      fixtures with statuses per DS16). Check: all green before commit via the
      interim bb invocation in plan Step 1.3 (`bb --classpath src:test -e …` —
      DS18 corrected classpath; `clojure.test` is a bb builtin, DS14).

## Slice 2 — I/O wiring, integration tests, registration

- [x] **2.1** Add I/O layer (**sole authority for walker mechanics and exit
      predicate**, superseding design's stale `walk-files`/Exit-codes text —
      DS11): per-argument `(fs/exists? p)` pre-check — missing path (incl. a
      typo'd flag treated as a literal path, DS24) → one D7 error outcome with
      fixed message "no such file or directory" (DS13); default paths (`:defaults?`
      true) filtered with `fs/exists?`, explicit paths never filtered; factored
      function returns `{:outcomes [...] :no-paths? bool}` — `:no-paths?` true
      only when defaults were requested and all were filtered away, never for a
      clean scan (DS17); `walk-file-tree` with `{:follow-links true :visit-file …}`
      where the hook takes **2 args** `[file attrs]` and returns a walk action
      (D4; verified bb 1.13.231 — DS7/DS13); **per-file try/catch lives inside
      `:visit-file`** — classify/read/act for one file fully caught, D7 error
      outcome recorded, hook always returns `:continue`; outer try around the
      walk covers walker-internal failures only (DS19); whole-file byte read,
      classify-and-act producing per-file `{:path :status :error? :message}`
      entries containing **only interesting** ones (`:needs-append`/`:needs-trim`,
      repaired files with pre-repair status, error entries — DS9 reshaped per
      DS21, `:action` dropped); `:status ∈ {:needs-append :needs-trim nil}`,
      `:message` non-nil exactly when `:error? true`; **outcomes sorted by
      `:path`** (DS23). Read/write failures yield `:error?` outcomes, not
      exceptions; catch read and write separately per file — failed read must not
      attempt the fix-mode write (D7/DS7); permission-based failure tests are
      untested glue, exercised via the missing-path case instead (DS20). Exit
      predicate (single definition, DS6/C9): check mode exits 1 iff there is any
      outcome entry (all are offenders per DS9c); fix mode exits non-zero only
      on `:error?` entries — a repaired file does not cause failure (D5 as
      revised by C9). Check: namespace
      compiles; spot-evaluate the factored function on a scratch directory (DS27
      — end-to-end smoke runs live in 2.3).
- [x] **2.2** Integration tests in the same test file using `fs/create-temp-dir`:
      missing default dirs filtered (AC6) incl. all-paths-missing → empty
      outcomes + `:no-paths?` true + exit-0 signal via `run`'s check (DS7/DS13/
      DS17); **clean-scan case: existing default dirs, all files compliant →
      empty outcomes, `:no-paths?` false, exit 0 via the normal predicate**
      (DS17); explicit non-existent path → one `:error?` outcome treated as
      offending (DS7/D7); check-mode default reports violators (AC7); fix-mode
      repaired files produce exit-0 data — no `:error?` entries even though
      they appear in outcomes (D5 as revised by C9);
      binary/empty **and `:ok`** files absent from outcomes in both modes
      (AC4/AC5 wiring, DS9c); scan continues past a bad file — flanked violators
      both appear (DS19; portable read-failure triggers untested per DS20);
      outcome lists compared as sorted-by-`:path` sequences (DS23). Check: all
      green (interim bb invocation per plan Step 1.3 until 2.4 lands — DS14/DS18).
- [x] **2.3** Add thin `run`, in order (DS22): parse → call the Step 2.1 factored
      function once → branch on its result: `:no-paths?` true → print "No paths
      to check." + exit 0 (DS7/DS13/DS17); else stderr report — one line per
      outcome entry, fix mode reusing the check-mode offender wordings (DS10),
      I/O-error line printing `:message` (DS4/DS9b) → exit via the DS6 predicate
      `(some identity outcomes)` from Step 2.1 (D5/D7/P3). Typos'd flags like
      `--fix=src/foo.clj` accepted as literal paths — check mode plus one I/O-error
      line, fixed message; no further invention (DS24). Register `trailing-newline`
      in `bb.edn` mirroring the `file-lengths` shape (R10/P1). Check: end-to-end
      smoke run of both modes on a scratch file (the plan's only manual fix-and-
      idempotence run — DS27); `bb clj-kondo` and `bb cljfmt` clean.

- [x] **2.4** Make the test suite runnable: add a runnable `:test` alias to
      `deps.edn` with `:extra-paths ["test"]`, a cognitect test-runner extra-dep,
      and `:main-opts ["-m" "cognitect.test-runner"]` (T2 revised by DS8 — see
      plan Step 2.4; coordinates updated per 12.10: the committed alias uses
      `io.github.cognitect-labs/test-runner {:git/tag "v0.5.1" :git/sha
      "dfb30dd"}`); add **`babashka/fs` to project `:deps`** — single choice,
      not alias-vs-deps either/or (DS14). Kept despite the working interim
      one-liner per DS26's recorded justification (standard runner-backed suite
      command; tooling stays out of the shipped task surface). Not a prerequisite
      for earlier steps' test gates (interim invocation, DS14). Check:
      `clojure -M:test` runs the suite from a single command, passes, and exits
      non-zero on failure.

## Slice 3 — Implementation-review follow-ups (2026-12-12)

- [x] **3.1** Make the DS19 "scan continues past bad file" test real:
      `check-files-test`'s flanked-violators case never induces a read
      failure, so it would pass even if the per-file catch in `:visit-file`
      were deleted (steps 2.2 sanctioned portable failure triggers as
      untested glue, but the test name claims more than it asserts). Rename
      to what it actually tests ("adjacent violators both reported") or induce
      a genuine read failure so the inner catch is exercised.
- [x] **3.2** Cover the DS6 exit predicate: step 2.2 claims "exit-0 via run's
      check" and "repaired files signal failure per the DS6 predicate", but no
      test exercises `run`'s exit decision — only `check-files` outcome data.
      Extract a small pure `should-fail? [outcomes fix?]` (or equivalent) seam
      and table-test it in both modes, or amend step 2.2's wording to concede
      the run-level exit behaviour is untested glue per DS20-style rationale.
- [x] **3.3** Simplify `trailing_newline.clj`: factor one private
      `new-with-trailing-newline` helper used by both `append-newline` and
      `trim-and-append` (currently two different byte-array construction
      mechanisms — internal consistency break), and stop classifying twice per
      offending file (`classify` runs in `process-file!` and again inside
      `corrected-bytes`; pass the computed status or branch on it). While
      there: rename the shadowing `path-str` local in `walk-one-path!` and
      simplify `run`'s two-source map rebuild destructuring.
- [x] **3.4** Test polish: delete the duplicated
      `(aset-byte bs 8999 (int \newline))` line in the "NUL at index 8192"
      boundary test; tighten the check/fix-mode outcome assertions from
      `some #(...)` to exact sorted path→status vectors for stronger failure
      signals.

## Slice 4 — Second implementation-review follow-ups (2026-12-12)

- [x] **4.1** Preserve the pre-repair status on write-failure outcomes: in
      `process-file!`, a throw from `write-file-bytes` currently yields
      `{:status nil :error? true}`, but DS10/step 2.1 pin "failed write keeps
      the pre-repair status with `:error? true`". Catch read and write
      separately (or thread the computed status into the error entry) so the
      entry retains its `:needs-append`/`:needs-trim` status; one line, no
      change to the exit predicate.
- [x] **4.2** Simplify the I/O helpers in `trailing_newline.clj`: drop the
      misleading `^java.io.File` hint on `process-file!` (the walker delivers
      `java.nio.file.Path`) and remove the redundant `(java.io.File. (str f))`
      wrapping in `read-file-bytes`/`write-file-bytes` — `clojure.java.io`
      accepts the Path directly (or use `Files/readAllBytes`/`Files/write`).
- [x] **4.3** Tests: repeat the "binary, empty and ok files absent from
      outcomes" fixture with `:fix true`, asserting both empty outcomes and
      byte-identical file contents — the only regression currently unguarded
      in AC4/AC5 wiring (R4's never-modify obligation in fix mode). Also add
      one `should-fail?` table row: check mode with an error entry alone →
      true.
- [x] **4.4** Cosmetic consistency: normalise the new `test` task's formatting
      in `bb.edn` to the surrounding task entries' style; make `bytes-of`
      charset-explicit (`(.getBytes s "UTF-8")`) and write the binary test
      fixture with the same idiom as the other fixtures in the file.

## Slice 5 — Third implementation-review follow-ups (2026-12-12)

- [x] **5.1** Amend step 2.1's stale exit-predicate wording in this file: it
      still carries the pre-C9 text "exit 1 iff `(some identity outcomes)` … in
      both modes; a repaired file counts as offending". The implementation and
      plan Step 2.1 are correct per C9 (fix mode exits non-zero only on
      `:error?` entries); bring the checked step text in line with them.
- [x] **5.2** Strip task-decision identifier tags (`DS6`, `D7/DS7`, `DS9c`,
      `(Step 2.1)` etc.) from comments and docstrings in
      `src/hugoduncan/bb_task_lib/trailing_newline.clj`; keep the prose
      explanations, drop the jargon — sibling namespaces contain no such refs
      (the task docs retain the mapping).
- [x] **5.3** Finish step 4.4's bb.edn normalisation: the `test` task entry
      still uses value-aligned multi-space padding rather than the single-space
      style of its siblings. Optionally fix the pre-existing `{` brace
      formatting that makes `cljfmt check bb.edn` fail.
- [x] **5.4** Relax the platform-fragile message assertion in
      `check-files-test`'s "explicit non-existent path" block — it pins the JDK
      exception text "no such file or directory" verbatim, which varies across
      OS/Java versions; match loosely (e.g. case-insensitive regex or non-blank)
      unless CI is pinned to one OS.
- [x] **5.5** AC6 seam gap: no test asserts that with `:defaults? true` and an
      existing default dir present, offending files under it appear in outcomes
      (the clean-scan case uses `:defaults? false`). Add one case closing the
      loop.
- [x] **5.6** Test nits: use `(byte-array [65 0 66])` for the binary fixtures in
      `check-files-test` to match `classify-test`; either convert
      `should-fail?-test` to a doseq table or drop the "table-tested" wording
      from its comment.
- [x] **5.7** Record in implementation.md that the `bb.edn` `test` task was
      added deliberately as the working substitute for step 2.4's
      `clojure -M:test`, so it doesn't read as orphan surface.

## Slice 6 — Fourth implementation-review follow-ups (2026-12-12)

- [x] **6.1** Add the record step 5.7 requires to `implementation.md`: a
      note that the `bb.edn` `test` task was added deliberately as the working
      substitute for step 2.4's blocked `clojure -M:test` alias, so it doesn't
      read as orphan surface. Step 5.7 is currently checked off with a
      satisfaction note, but the required artifact does not exist in
      implementation.md (the claim points at the Slice 5 entry, which covers
      only 5.1–5.6).

- [x] **6.2** Simplify write-failure handling in `trailing_newline.clj`:
      `process-file!` catches a `write-file-bytes` exception only to rethrow an
      `ex-info` carrying `:path`/`:status`, which the visitor hook in
      `walk-one-path!` recatches one frame up. Since both sites produce exactly
      an outcome map anyway, have `process-file!` return the error outcome
      directly on write failure (`{:path path :status status :error? true
      :message (ex-message e)}`) and drop the throw/recatch; the outer catch
      keeps handling read/walk failures. Also fix the `walk-one-path!`
      docstring, which claims it "returns the walker's own error entry" — it
      never returns an entry (it conjes onto `outcomes` and returns nil).

- [x] **6.3** Strengthen the nul-at-window-end classify fixture in
      `trailing_newline_test.clj`: `(byte-array 9000)` is zero-initialised, so
      every byte is already NUL and setting index 8191 to 0 changes nothing —
      a classifier inspecting only byte 0 would pass. Fill the array with a
      non-NUL byte first, then set only index 8191 to 0 (keep or drop the
      separate 8192 boundary fixture).

- [x] **6.4** Restore signal in `check-files-test`'s "explicit non-existent
      path" case: the missing-path message is pinned by our own code
      (`walk-one-path!`, `"no such file or directory"`), never taken from a JDK
      exception, so step 5.4's relaxation to any non-blank string discards
      signal unnecessarily (a wrong walker-internal message would pass). Assert
      exact equality and correct the comment — the platform-fragile caveat
      applies only to read-failure outcomes, which this case doesn't induce.

## Slice 7 — Fifth implementation-review follow-ups (2026-12-12)

- [x] **7.1** `bb.edn` ends without a trailing newline (final byte is `}`);
      the tool itself would flag it if defaults covered root config files
      (defaults are only `src/` and `test/`). Append the missing `\n`.
      Optionally decide whether docs/defaults should acknowledge root config
      files, but that is arguably scope creep.

- [x] **7.2** Optional polish in `trailing_newline.clj`: extract the magic
      number 8192 (duplicated in code and docstring) as a named private
      constant; consider a tiny private `error-entry` helper for the repeated
      outcome-map literals in `process-file!`/`walk-one-path!` (both genuinely
      marginal — apply only if they improve local comprehension).

- [x] **7.3** Test polish in `trailing_newline_test.clj`: (a) derive missing
      paths in `check-files-test` from the temp dir (e.g. `(str dir
      "/missing")`) instead of hardcoded CWD-relative literals; (b) restructure
      the "defaults mode reports offenders" test to create the offender file up
      front for a cleaner arrange–act–assert shape; (c) add one case asserting
      a full `:path` (not just `(fs/file-name ...)`) so a wrong directory
      prefix cannot pass undetected.

- [x] **7.4** Coverage note (decision needed, not necessarily a change): no
      test pins "regular file passed directly as a path argument" behaviour
      nor `:follow-links true` symlink-dir descent. Either add tests or record
      an explicit untested-glue ruling in implementation.md (as done for the
      per-file catch, DS20).

## Slice 8 — Sixth implementation-review follow-ups (2026-12-12)

- [x] **8.1** Coverage gap vs steps.md 7.4(c): the full-`:path` assertion
      exists only in "defaults mode reports offenders" (`check-files-test`).
      The other sorted-path assertions ("outcome paths are sorted
      alphabetically", "adjacent violators both reported", "check mode
      reports violating files") still project paths through
      `(fs/file-name …)`, so a wrong directory prefix can pass there. Pin the
      full path in at least the sorting case (e.g. map over `:path` and assert
      equality with `(map (str dir-str "/…") …)`), leaving any deliberate
      filename-only relaxation recorded as such in implementation.md.

- [x] **8.2** Minor duplication: "binary, empty, and ok files absent from
      outcomes" and "binary, empty, and ok files unchanged in fix mode" repeat
      the same three-file arrange block verbatim. Extract a small local helper
      (or one `testing` with two `is` groups sharing the fixture) so the
      fixture is defined once. Marginal — apply only if it improves local
      comprehension.

- [x] **8.3** Note for the record (no code change proposed): `check-files`
      reads each file whole into a byte array, so a huge or non-text file under
      the default paths (`src/`, `test/`) is fully loaded before classification
      decides it may be binary. The design deliberately specifies whole-file
      byte reads and current defaults bound the blast radius; record an explicit
      performance ruling (accept as-is for the current scope) in
      implementation.md so later work need not re-derive it.

## Slice 9 — Seventh implementation-review follow-ups (2026-12-12)

- [x] **9.1** Fix a real crash on files whose trailing bytes are ≥ 0x80:
      `classify` and the trim loop in `corrected-bytes` compare via
      `(char (aget bs i))`, but byte arrays are signed, so bytes 0x80–0xFF
      become negative and `(char …)` throws `IllegalArgumentException`. Any
      non-UTF-8 or high-byte-tailed file is thus permanently misreported as an
      "I/O error" in both modes (verified live). Fix by comparing raw byte
      values instead — e.g. `(not= (aget bs (dec n)) (byte \newline))` and
      `(= (byte \newline) (aget bs (dec i)))`. Add classify/corrected fixtures
      with trailing high bytes (e.g. a `"é"` UTF-8 tail) built via `aset-byte`
      so they remain valid even while the defect is being fixed.

- [x] **9.2** Make `corrected-string` charset-explicit: `(String. ^bytes …)`
      in the test helper has no charset argument, unlike `bytes-of` (UTF-8 per
      step 4.4); on a non-UTF-8 default JVM every non-ASCII round-trip can
      false-fail or mask regressions. Use `(String. ^bytes … "UTF-8")`.

- [x] **9.3** Test signal polish: (a) delete the zero-signal duplicate empty-file
      block in `classify-test` (the `["" :empty]` table row already covers it,
      and its rule-order claim is not actually pinned); (b) add a nested-file
      fixture (`dir/sub/bad.txt`) to one `check-files-test` case so recursive
      walker descent is pinned — a regression scanning only the top level would
      currently pass the whole suite.

- [x] **9.4** Assert non-error outcome fields end-to-end: extend one existing
      exact-vector assertion in `check-files-test` to `(map (juxt :path :status
      :error? :message) …)` expecting `false`/`nil` on offender entries, so the
      DS9b invariant ":message non-nil exactly when :error? true" cannot
      regress silently. Marginal — apply if it improves signal without
      duplicating incidental detail.

- [x] **9.5** Optional docstring hardening: state in `corrected-bytes` that
      `status` must be the result of `classify` on those same bytes (all
      in-repo callers already pair them correctly; document only, no validation
      code).

## Slice 10 — Eighth implementation-review follow-ups (2026-12-13)

- [x] **10.1** Rename the high-byte fixture bindings `e-hi`/`e-lo` in
      `classify-test` to clearer hex-named values (e.g. `c3`/`a9`) and unify the
      "é"/"e-acute" naming across the surrounding comments, which currently mix
      both names for the same UTF-8 pair 0xC3 0xA9.

- [x] **10.2** Deduplicate the verbatim repeated comment "A nested file pins
      recursive walker descent" in `check-files-test`'s "check mode reports
      violating files" block, and soften the assertion comment's claim that the
      pinned `false nil` rows prove the ":message non-nil exactly when
      :error? true" invariant — they demonstrate only the two offender rows.

## Slice 11 — Ninth implementation-review follow-ups (2026-12-13)

- [x] **11.1** Complete step 10.2's dedup intent in
      `trailing_newline_test.clj`: "a nested file pins recursive walker
      descent" is still stated twice within the same `testing` block (block
      comment ~line 163 and assertion comment ~line 176) — 10.2 only
      paraphrased it. Delete one of the two sentences so the claim appears
      exactly once.
- [x] **11.2** Cosmetic: the `let` binding alignment in `classify-test`'s
      high-byte block (`trailing_newline_test.clj` ~lines 57–61) is ragged —
      `c3`/`a9`/`ok-high` are column-padded but `append-high`/`trim-high`
      overhang; align to the widest binding or move the two's-complement
      comments onto their own lines. Marginal — apply only if the file is
      touched anyway.
## Slice 12 — Tenth implementation-review follow-ups (2026-12-13)

- [x] **12.1** Fix a stale comment in `trailing_newline.clj`'s inner catch
      (`:visit-file`, ~line 134): "read failures and walker-level errors still
      land here" contradicts step 6.2's resolution — walker-internal failures
      are handled by the outer catch only, so this is a leftover from the
      pre-6.2 throw/recatch structure. Trim to "read (and unexpected classify)
      failures for one file".

- [x] **12.2** `classify` docstring in `trailing_newline.clj` references the
      private var `` `binary-probe-size` ``, coupling user-facing docs to an
      implementation detail (introduced by 7.2's constant extraction). Say
      "a NUL byte within the first 8 KiB" instead.

- [x] **12.3** Decide and record handling of overlapping explicit path
      arguments: `bb trailing-newline src src/foo.clj` scans the same file
      twice, producing duplicate outcome lines in check mode (fix-mode writes
      are idempotent, so cosmetic only). `parse-opts` already applies
      `distinct`, showing dedup intent, but stops at string equality. Either
      resolve paths to canonical form before walking or record an explicit
      accepted-edge-case ruling in implementation.md (7.4-style pattern).

- [x] **12.4** Verify/document symlink-loop behaviour of `:follow-links true`
      in `walk-one-path!`: no cycle protection is configured, so a directory
      symlink loop inside the scanned tree could recurse unboundedly. Either
      confirm babashka.fs's own loop handling and record it as an
      untested-glue ruling in implementation.md (matching 7.4), or drop
      `:follow-links` if symlink-dir descent is not required by any
      requirement.

- [x] **12.5** Test signal gap in `corrected-bytes-test`: the block "empty,
      binary and CRLF inputs are returned unchanged" (~line 63) contains no
      binary fixture — only `""` and `"a\r\n\r\n"` — so a regression where
      `corrected-bytes` attempted to trim a NUL-containing array would pass
      (the title-over-promises pattern step 3.1 flagged elsewhere). Add one
      binary fixture per the classify-first contract, or rename the block to
      "empty and CRLF inputs are returned unchanged".

- [x] **12.6** Fix-mode integration test (~line 197, "fix mode repairs
      files…") lacks a post-fix rescan: idempotence is asserted only at the
      pure layer. Append `(is (empty? (:outcomes (trailing-newline/check-files
      {:fix true :paths [dir-str] :defaults? false}))))` after re-running over
      the just-repaired temp dir, so a fix pass that leaves files re-offending
      cannot pass.

- [x] **12.7** Cosmetic: the NUL-window tests' explanatory comment ("byte-array
      zero-initialises … fill with a non-NUL byte first") is stated twice
      (~lines 26 and 35) — same verbatim-duplication pattern cleaned up in
      10.2/11.1. Keep it once; drop from the second test.

- [x] **12.8** Amend stale pre-C9 wording in steps.md 2.2: "fix-mode
      repaired-file outcomes signal failure per the DS6 predicate (D5)"
      contradicts step 2.1 as amended by 5.1, plan.md Step 2.2 ("exit-0 data"),
      and `should-fail?-test`. Amend to "fix-mode repaired files produce exit-0
      data — no `:error?` entries even though they appear in outcomes (D5 as
      revised by C9)".

- [x] **12.9** Delete the orphan prose under step 5.7 ("5.7 satisfied by the
      Slice 5 entry above…"): it was a stopgap superseded by step 6.1, which
      explicitly records that the satisfaction-note approach left no artifact —
      so the line now contradicts 6.1's own record.

- [x] **12.10** Record the test-runner coordinate substitution: plan.md Step
      2.4 and steps.md 2.4 pin `com.cognitect/test-runner` (sha `f7ef16dc…`),
      but the committed `deps.edn` `:test` alias uses
      `io.github.cognitect-labs/test-runner {:git/tag "v0.5.1" :git/sha
      "dfb30dd"}`. Update plan/steps 2.4's coordinates or add an explicit
      implementation.md record before step 2.4 is attempted again.

- [x] **12.11** Fix a merged bullet in implementation.md (DS6–DS8 entry): the
      second bullet runs into the first without a line break, swallowing the
      DS6/DS7/DS8 sub-bullets' rendering. Insert the missing newline before
      "- Plan-review follow-ups DS6–DS8".

- [x] **12.12** Cosmetic: reorder steps.md slices so they read 1, 2, 3, 4, …
      (Slice 4 currently sits between Slices 2 and 3). No content change.

- [x] **12.13** Low priority: design.md stale wording — the memory-profile
      paragraph says files are read "whole (`slurp` into byte array)" but the
      implementation uses `fs/read-all-bytes` (per 8.3's ruling); the
      Reporting block's column-aligned example differs from the actual
      single-space formats pinned in plan Step 2.3. Add these to design.md's
      supersession notes (DS11/DS15-style) or record that plan Step 2.1's
      sole-authority declaration covers them.

## Slice 13 — Eleventh implementation-review follow-ups (2026-12-13)

- [x] **13.1** `check-files` docstring and inline comment claim overlapping
      path arguments "scan each file at most once", but only outcome entries
      are deduped: `"src"` plus `"src/a.txt"` have distinct canonical keys, so
      the dir walk and the direct walk both read+classify `a.txt` (verified).
      Either weaken the wording to "report each file at most once" or thread a
      shared visited-file set into `walk-one-path!` (which would also make the
      outcome-level dedup redundant — pick one, not both).

- [x] **13.2** Simplify the outcome-dedup `reduce` in `check-files`: it carries
      a `[#{} []]` pair and reaches into it with `first`/`second`, inconsistent
      with the plain `loop` used for the path-arg dedup lines above. Rewrite as
      one `loop` mirroring that idiom (reverse-collect is harmless — the result
      is sorted afterwards).

- [x] **13.3** Correct the implementation.md 12.4 ruling: its parenthetical
      "babashka.fs descends links as non-followed entries here" contradicts its
      own "silently skips symlinked directories" clause and re-verified
      behaviour (with `:follow-links true`, a dir symlink is skipped entirely —
      never delivered to `:visit-file`). Consequence: DS13/steps 2.1's rationale
      for `:follow-links true` ("symlinked dirs are descended instead of
      silently dropped") does not hold in this environment, so the flag achieves
      nothing its documentation claims. Either drop `:follow-links` or amend the
      recorded rationale to concede symlink-dir descent is not achieved (no
      requirement mandates it).

- [x] **13.4** Nit: `bb.edn`'s `test` task docstring says "via
      cognitect/test-runner" — the committed dep is
      `io.github.cognitect-labs/test-runner` (the 12.10 substitution). Update
      the doc string for consistency.

## Slice 14 — Twelfth implementation-review follow-ups (2026-12-13)

- [x] **14.1** Flatten `walk-one-path!`'s visitor nesting: the `:visit-file`
      body is now `when → let → when-not → try/catch` (four flow-control
      levels wrapping one computation, lines to ~99 chars). Extract a private
      `visit-file! [f outcomes seen-files fix?]`; the hook becomes
      `(fn [f _attrs] (when (fs/regular-file? f) (visit-file! f outcomes
      seen-files fix?)) :continue)`. Same behaviour, one level shallower.
- [x] **14.2** Remove redundant mutable state in `check-files`: the
      path-argument dedup's `seen` volatile is owned exclusively by one
      synchronous `loop`; thread it as a plain loop accumulator (volatile only
      where shared across boundaries). Optional per 14.3 — if the arg-level
      dedup is deleted instead, this dissolves.
- [x] **14.3** Delete the path-argument canonical-dedup loop in `check-files`
      (or pin it): a mutation probe shows deleting it leaves the suite green,
      and per-file `seen-files` already subsumes its observable behaviour for
      `[dir dir]`, `[dir dir/x]`, etc. This is the "pick one, not both"
      situation step 13.2 itself invoked about outcome-vs-file dedup — no
      clean public-API test can pin it, which argues for deletion; if kept,
      record why in implementation.md. Relatedly: `(distinct paths)` in
      `parse-opts` is now subsumed by canonical-form dedup — drop it or add a
      one-line retention note.
- [x] **14.4** Record two test-facet rulings in implementation.md (no code/
      test change): (a) 13.1's "scanned once" test pins *report-once* only —
      read-once is verified by manual probe and is not pinnable through
      `check-files`' contract without an interaction spy (testing-without-mocks
      discourages it); (b) fix-mode content assertions use plain `slurp`, fine
      while all fixtures are ASCII — future non-ASCII fixtures must pass an
      explicit charset.
- [x] **14.5** Doc nits in implementation.md: (a) the "addressed Slice 13
      follow-ups" entry is dated "(2026-12-12)" — should be 2026-12-13 (slice
      header, steps heading and commit 4a13355 all say Dec 13); (b) the 6.1
      entry still says "step 2.4 remains unchecked due to the self-referential
      local-root dep resolution quirk" — add a bracketed amendment "[superseded
      by the Slice 12 entry: root cause was an `:aliases` typo; step 2.4 now
      complete]" matching the file's existing amendment idiom.

## Slice 15 — Thirteenth implementation-review follow-ups (2026-12-13)

- [x] **15.1** Remove verbatim comment duplication in `visit-file!`
      (trailing_newline.clj ~lines 131–140): the docstring and the catch-body
      comment both say read/(unexpected classify) failures become an error
      outcome — same pattern cleaned up in 10.2/11.1/12.7. Keep one occurrence.

- [x] **15.2** Trim the redundant comment above `check-files`' return
      ("Files are visited once across all arguments via the shared seen-files
      set") — it restates the docstring and the dedup-loop comment; also
      condense that loop's three-sentence comment to a short line.

- [x] **15.3** Rule on the "adjacent violators both reported" test in
      `check-files-test`: it is strictly weaker than "check mode reports
      violating files" (same status coverage, ordering, recursion; filename-only
      projection) and its own comment concedes no additional obligation is
      pinned. Delete the block or record why it is retained (8.1's ruling
      relaxed path pinning but never addressed retaining this test).

- [x] **15.4** Annotate stale `:follow-links true` claims in plan.md Step 2.1
      ("so symlinked directories are descended, not silently dropped — DS13")
      and design-steps.md DS13 ("walker then treats it as a dir and descends"):
      13.3 verified the descent effect is never achieved in this environment;
      both files carry the disproven rationale unamended while plan.md claims
      sole authority for walker mechanics. Add "[amended by 13.3]" markers or
      pointers to implementation.md's corrected record.

- [x] **15.5** Nit: annotate stale test-runner coordinates in design-steps.md
      DS8 (`com.cognitect/test-runner` sha `f7ef16dc…`) with a pointer to the
      12.10 substitution; and fix the missing blank line before the
      `## Slice 10` heading in steps.md.
## Slice 16 — Fourteenth implementation-review follow-ups (2026-12-13)

- [x] **16.1** Re-nest the four orphaned `testing` blocks in
      `trailing_newline_test.clj` ("fix mode repairs files…", "binary, empty,
      and ok files…", "outcome paths are sorted alphabetically", "overlapping
      explicit path arguments are scanned once", lines ~178–254): the fb87a5a
      paren repair closed `(deftest check-files-test …)` one paren early, so
      these blocks execute at namespace load — outside the test lifecycle, and
      their failures do not affect `bb test`'s exit code (verified: broken
      assertion still exits 0; runner reports only "Ran 5 tests"). Move them
      inside `(deftest check-files-test …)` (or a new deftest), re-indent via
      cljfmt, then verify `bb test` counts the restored blocks and that a
      deliberately broken assertion yields non-zero exit.

- [x] **16.2** Optionally simplify `corrected-bytes`: the
      `:needs-append`/`:needs-trim` branches are identical calls to
      `new-with-trailing-newline`; could collapse via an if on
      `(#{:needs-append :needs-trim} status)`. Current form is acceptable.

## Slice 17 — Fifteenth implementation-review follow-ups (2026-12-13)

- [x] **17.1** Tighten `canonical-key` fallback so dedup does not weaken
      silently when canonicalisation fails: the current fallback keys on the
      literal string, so two spellings of an unnormalisable path (`./a/../f`
      vs `f`) are processed twice; the comment "paths that fail to
      canonicalise are always kept" misdescribes this. Prefer `(fs/abs-path
      p)` as fallback (succeeds far more often than `canonicalize`), or
      correct the comment to state the per-spelling keying honestly.
- [x] **17.2** Name the two-tier error-handling seam at each catch site:
      `process-file!` catches write failures (keeping pre-repair status) while
      read/classify failures propagate to `visit-file!`'s catch. Add a
      one-line comment in `check-files`/`visit-file!` naming the split
      ("process-file! owns write errors; visit-file! owns discovery/read
      errors") so the boundary is locally comprehensible without restructuring.
- [x] **17.3** Close the AC6 test-composition gap: with no path arguments, only
      files under `src/` and `test/` are considered — the default-path value is
      pinned at the `parse-opts` level and missing-dir filtering is tested, but
      the composition "no args ⇒ only src/ + test/ scanned" is not exercised
      end-to-end through `check-files` with an actual fixture. Add one case
      (or record an explicit untested-glue ruling per DS20-style rationale).

## Slice 18 — Sixteenth implementation-review follow-ups (2026-12-13)

- [ ] **18.1** Stringify the missing-path outcome's `:path` in
      `walk-one-path!` (`trailing_newline.clj` ~lines 141/162): the error
      entry stores the raw `path-arg` while every other outcome stores
      `(str f)`. Safe from the CLI (all strings), but a programmatic caller
      passing `java.nio.file.Path` args mixes types into `sort-by :path`
      (Path vs String → IllegalArgumentException). Wrap both
      outcome-construction sites in `(str path-arg)`, or document that path
      arguments must be strings.

- [ ] **18.2** Tidy `canonical-key`'s type story (`trailing_newline.clj`
      ~lines 127–131): the catch fallback is effectively dead on POSIX —
      `fs/canonicalize` does not throw for nonexistent paths (verified with
      this bb) — and the two branches return different types (`java.nio.file.Path`
      vs `String`). Either drop the try/catch and return `(str (fs/canonicalize
      p))`, or keep it as explicit defensive coding with a comment stating that
      canonicalise-on-POSIX practically never throws.

- [ ] **18.3** Assert full paths in the fix-mode test (~lines 193–195):
      `trailing_newline_test.clj`'s "fix mode repairs files…" block projects
      paths through `(fs/file-name …)` while every other check-files test pins
      full paths precisely to catch wrong-directory-prefix regressions. This is
      the sole remaining filename-only assertion; pin `(str dir-str "/fix1.txt")`
      directly.

- [ ] **18.4** Merge `defaults-composition-test` (~lines 271–288) into
      `check-files-test`: it largely duplicates "defaults mode reports offenders
      under an existing default dir" (same fixture shape, only difference is
      both dirs exist vs. one missing) and breaks the file's otherwise strict
      `<function>-test` naming convention. Fold it in as one extra case rather
      than a standalone deftest. Marginal — apply only if it improves local
      comprehension.
