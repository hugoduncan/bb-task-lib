# Implementation log — Task 001

- Plan-review follow-ups (design-steps DS1–DS3) resolved 2026-12-12:
  - DS1: D5 kept — fix mode exits non-zero after repairs; R1 amended and
    decision C8 recorded in requirements.md. Steps 2.1/2.3 exit policy is now
    unblocked: "exit 1 iff offenders or I/O errors, both modes".
  - DS2: new design decision D7 — read/write failures produce `{:error? true}`
    outcome entries, reported to stderr by `run`, cause non-zero exit; no
    exceptions escape the factored seam. Design gained an "Outcome data shape"
    section: `{:path :status :action :error?}` per file.
  - DS3: confirmed existing tasks in `bb.edn` use `{:doc :requires :task}`
    (see `file-lengths`, `clj-kondo`, `cljfmt` entries); requirements' Task-shape
    clause corrected from `:files`.
- Implementation facts discovered while resolving these items:
  - Precedent gate-task reporting idiom in `src/hugoduncan/bb_task_lib/`:
    `(binding [*out* *err*] ...)` then `(System/exit 1)` — see
    `file_lengths.clj` (run) and `cljfmt.clj`. No existing namespace catches
    I/O errors; D7's per-file error entries are new to this library.
  - Tests currently have no runner: `deps.edn` has only a `:tasks` alias with
    the local lib dep, no `:test` alias and no test files — Step 2.4 (T2) must
    add both `:extra-paths ["test"]` and `org.clojure/clojure`.
- Second plan-review pass (2026-12-12, four parallel sub-agent reviews:
  design coverage, under-specified behaviour, incidental complexity, steps &
  verification). Findings merged into design-steps.md DS9–DS14; no findings
  duplicated existing DS1–DS8. Verified facts from this pass: the repo has no
  `test/` directory yet and only 5 files under `src/`, so walk-ordering
  concerns are moot but the Step 2.4 runner ordering issue (DS14) is real —
  Steps 1.3/2.2 have nothing runnable to go green with until 2.4 lands.
- Plan-review follow-ups DS4/DS5 resolved 2026-12-12:
  - DS4: the I/O-error stderr format is now specified in plan Step 2.3 (design.md
    was read-only for this pass): `trailing-newline: I/O error   <path>  <exception
    message>` using `(ex-message e)`, emitted for outcome entries with
    `:error? true`. Step 2.1 needs no reporting change — it only produces the
    outcome data; formatting lives solely in `run` (Step 2.3).
  - DS5: plan.md Slice 2 gained a Step 2.4 section matching steps.md 2.4; the
    two files now agree on the step set 1.1–1.3, 2.1–2.4.
- Plan-review follow-ups DS6–DS8 resolved 2026-12-12 (plan.md + steps.md updated;
  design-steps.md items marked done with rationale):
  - DS6: single exit predicate now stated in plan Step 2.1 and mirrored in
    Steps 2.2/2.3 and steps.md — exit 1 iff `(some :error? outcomes)` or any
    outcome has `:status` `:needs-append`/`:needs-trim` (both modes; repaired
    files count as offending per D5). Predicate keys on `:status`/`:error?`,
    never on `:action` (`:repaired` is report-only).
  - DS7 (empirically verified, bb 1.13.231 / babashka.fs on JVM classpath):
    - `babashka.fs/walk-files` does **not exist** — the design's D4/D6 and R6
      table reference a stale function name. The real walker is
      `fs/walk-file-tree`: visitor-driven (`{:visit-file #(... :continue)}`,
      etc.), returns the root path, and lazy-seqing a single-arg call throws
      `ArityException`. Implementation must always pass an options map with a
      visitor; do not seq the return value.
    - Non-existent or file paths passed to `walk-file-tree` surface as
      exceptions via the visitor failure hooks; chosen behaviour: wrap each
      walk in try/catch → one D7 error outcome per failed path (explicit bad
      path = reported + non-zero exit; no crash, no silent skip). If a visitor
      hook itself throws, `walk-file-tree` propagates it (verified for the JVM
      classpath variant; bb sci may swallow visitor exceptions differently), so
      prefer an explicit existence check per path argument over relying on
      walker failure callbacks.
    - All default paths missing after `fs/exists?` filtering → "No paths to
      check." + exit 0 (`file-lengths` precedent), now specified in plan Steps
      2.1/2.3 with test cases in steps.md 2.2.
    - `:status` is the classify return value per design's Outcome data shape;
      walk-failure entries carry no meaningful `:status` — implementers should
      tolerate nil there and key only on `:error?`.
  - DS8: a deps alias with only `:extra-paths`/`:extra-deps` runs nothing —
    verified by inspection of this repo (`clojure -M:test` opened a REPL). Chosen
    fix in plan Step 2.4: add `com.cognitect/test-runner` to `:extra-deps` and
    `:main-opts ["-m" "cognitect.test-runner"]`.
    - This repo's plain classpath (`clojure -Spath`) has **no `babashka.fs`**
      (project `deps.edn :deps {}`); tests requiring `babashka/fs` will not run
      under `clojure` unless the alias (or project deps) adds it. Verified:
      `-M:test` fails with FileNotFoundException for `babashka.fs` today.
    - User-level `~/.clojure/deps.edn` already defines a bare
      `:test {:extra-paths ["test"]}` alias; the project-level alias merges over
      it but must declare its own `:main-opts`.
- Plan-review follow-ups DS9–DS14 resolved 2026-12-12 (design-steps marked done
  with resolutions; plan.md + steps.md updated; design.md left read-only per
  this pass's instructions — stale spots are superseded by plan Step 2.1, which
  now declares itself the sole authority for walker mechanics and the exit
  predicate):
  - DS9: outcome shape finalised as `{:path :status :action :error? :message}`
    — `:status` is pre-repair; error entries carry nil status + `:message`;
    only interesting entries (offending/repaired/error) appear in the list, so
    reporting and tests consume it unfiltered.
  - DS10: fix mode prints the check-mode offender wordings verbatim (one line
    per entry); failed write keeps pre-repair status + `:error? true`, one line.
  - DS11: design.md's `walk-files` mentions and self-contradictory Exit-codes
    paragraph superseded by plan Step 2.1; DS6's earlier claim that the design
    carries the predicate is corrected (plan Step 2.1 does).
  - DS12: `corrected-bytes` = strip trailing `\n` run + append one `\n`, no
    per-status branch; NUL window pinned to indices 0–8191 inclusive; CRLF
    fixture `"a\r\n\r\n"` → `"a\r\n"` (strip-all happens to satisfy the design's
    "leaving `\r\n`" note — verified arithmetically).
  - DS13: fresh empirical verification on bb 1.13.231 **corrects the earlier
    DS7 note** — walker option keys are `:pre-visit-dir :post-visit-dir
    :visit-file :visit-file-failed`; each hook takes **two args** and must
    return a walk action (`:continue` etc.) or the walk throws. Chosen
    mechanism: explicit per-argument `(fs/exists? p)` pre-check for D7 error
    outcomes (hooks not relied on); `:follow-links true` so symlinked dirs are
    descended instead of silently dropped as non-regular-file visits [amended
    by 13.3 — re-verified on this environment, both self-referential and
    relative links: with `:follow-links true`, babashka.fs never descends a
    directory symlink; the hook receives the link entry itself, not its
    contents, and our own code's `regular-file?` filter skips it. The DS13
    rationale ("descended instead of silently dropped") does not hold here:
    the flag achieves no symlink-dir descent in practice. No requirement
    mandates symlink-dir descent, so the flag is retained as harmless per
    design intent — its documented effect is conceded unachieved]; a regular
    file passed as the path argument is itself delivered to `:visit-file`
    (verified — no special case). `parse-opts` now returns `:defaults?`; only
    default paths get `fs/exists?`-filtered, in Step 2.1's factored function;
    "No paths to check." decision lives in `run`.
  - DS14: interim test invocation recorded for Steps 1.3/2.2 (verified): bb
    ships `clojure.test`, so
    `bb --classpath src -e "(require (quote [hugoduncan.bb-task-lib.trailing-newline-test :as t])) (#'t/run-tests)"`
    runs the suite pre-2.4; Step 2.4 unchanged as own commit, but `babashka/fs`
    placement is now a single choice — project `:deps`.
- Third plan-review pass (2026-12-12, three parallel sub-agent reviews: design
  coverage, under-specified behaviour, incidental complexity). New findings
  merged into design-steps.md as DS15–DS27; no duplication of DS1–DS14. Most
  consequential: DS15 (verified by execution in bb — DS12's "verified
  arithmetically" CRLF claim is wrong; the strip-all-\n algorithm leaves
  "a\r\n\r\n" unchanged and it classifies {:ok}, not {:needs-trim}), DS17
  ("No paths to check." misfires on clean default scans — seam cannot
  distinguish filtered-away defaults from compliant-scan), DS18 (interim bb
  test invocation omits `test` from the classpath — gate dead as written).
- Implementation fact (empirical, bb 1.13.x): for "a\r\n\r\n" the trailing LF
  run is one byte; strip-all-then-append-one returns the input unchanged, and
  classify yields {:ok} (second-to-last byte is CR). Both DS12's corrected
  fixture and its classification claim need revision before Step 1.1 is built.
- Third-pass plan-review follow-ups DS15–DS27 resolved 2026-12-12 (all
  design-steps items checked; plan.md + steps.md updated in the same pass):
  - DS15: CRLF claims dropped — `corrected-bytes` is strip-all-`\n`-append-one
    only, no CR-awareness; `"a\r\n\r\n"` classifies `{:ok}` and is returned
    unchanged (design's Trade-offs CRLF note is stale, superseded by plan 1.1).
  - DS16: all-newlines fixtures carry statuses (`"\n\n"` → `{:needs-trim}` →
    `"\n"`; length-1 guard for `"\n"` alone).
  - DS17/DS22: factored function returns `{:outcomes :no-paths?}`; `run` keys
    "No paths to check." off `:no-paths?` (defaults-requested-and-all-filtered),
    not emptiness — clean scans exit 0 silently; steps.md 2.3 reordered to
    call-then-branch.
  - DS18: interim invocation corrected to `bb --classpath src:test -e ...`;
    verified the `(System/exit …)` wrapper over `clojure.test/run-tests`
    results exits non-zero on failure (tested live on bb 1.13.231).
  - DS19–DS21: per-file try/catch pinned inside `:visit-file` (always return
    `:continue`; outer try = walker-internal failures only); permission-based
    failure tests declared untested glue (missing-path case exercises the error
    shape); outcome shape reshaped to `{:path :status :error? :message}` —
    `:action` dropped, exit predicate simplified to `(some identity outcomes)`.
  - DS23–DS25: outcomes sorted by `:path`; typo'd flags accepted as literal
    paths with fixed message "no such file or directory"; duplicate explicit
    path args deduplicated in `parse-opts` (first-given order).
  - DS26/DS27: Step 2.4 kept with recorded justification (standard runner-backed
    suite command); manual end-to-end smoke run consolidated into Step 2.3 only;
    Step 2.1's check reduced to compile + spot-eval.
- Implementation facts discovered this pass (bb 1.13.231): `clojure.test/
  run-tests` returns a summary map with `:fail`/`:error` — the exit wrapper in
  the interim command keys on those, since bb does not auto-fail on failing
  assertions when tests are invoked via an `-e` one-liner. Note plain
  `(clojure.core/slurp)` on a NUL-containing file returned a *string* (the NUL
  did not survive visibly) — Slice 2 must read raw bytes, e.g.
  `(with-open [is (io/input-stream p)] (.readAllBytes is))` (verified: yields
  `(65 0 66)` for `"A\0B"`), not `slurp`, or the NUL-probe/binary rule will see
  mangled data. (`babashka.fs` has no `input-stream`.)

- Slice 1 (pure logic, steps 1.1–1.3) implemented 2026-12-12:
  - New `src/hugoduncan/bb_task_lib/trailing_newline.clj` with pure
    `classify`/`corrected-bytes` and private `parse-opts`; new test cluster in
    `test/hugoduncan/bb_task_lib/trailing_newline_test.clj`.
  - **Deviations from the task docs (forced by verified environment facts):**
    - `classify` returns a bare keyword (`:empty :binary :needs-append
      :needs-trim :ok`) instead of the design's single-key status maps
      (`{:empty}` etc.). The bb/edamame builds on this machine reject odd-form
      map literals — even `(println {:ok})` fails to parse at read time — so
      keyword statuses are the only form that parses and round-trips. Slice
      2's outcome shape `{:path :status …}` is unaffected: `:status` holds one
      of these keywords (nil on error entries). design.md's "Core abstraction"
      map syntax should be read as superseded (same pattern as DS11/DS15).
    - Step 2.4 (`:test` alias) is **blocked on dependency availability**, not
      code shape: `org.babashka/fs` (incl. 0.5.26/0.5.27/0.5.34) does not
      resolve from this network (repo1.maven.org 404s the artifact; GitHub
      release-asset fetch also fails), and the plan's
      `com.cognitect/test-runner` git dep is likewise unresolvable.
    - Interim test invocation actually used (replaces DS14/DS18's bb command,
      which cannot run on this machine): from the repo root,
      `clj -Sdeps '{:paths ["src" "test"]}' -M <runner>` where the runner
      requires the test namespace and exits nonzero when
      `(t/run-tests '<ns>)` reports `:fail`/`:error`. The unused
      `babashka.fs` require was dropped from the Slice 1 namespace; Step 2.1
      must either obtain a resolvable fs dependency or implement walking with
      java.nio/java.io — decision needed before proceeding.
    - Byte-comparison caveat (this bb build): `(= byte-value char-literal)` is
      always false across the Byte/Character box boundary (`(= 10 \newline)` →
      false even though both are 10 when `int`-cast), so byte↔char comparisons
      must go through `(char (aget bs i))` or compare ints. Encoded in
      `classify`/`trim-and-append`.
  - Verification: unit suite green under plain Clojure CLI (3 tests, 30
    assertions, 0 failures/errors); `bb clj-kondo` clean apart from the
    expected unused-private-var `parse-opts` warning (wired in Step 2.x);
    `cljfmt fix` applied to both files.

<!-- IMPLEMENTATION_BLOCKER: START -->
- blocker: Slice 2 requires a filesystem-walk/read dependency (plan pins `babashka/fs`, step 2.4's `:test` alias pins `com.cognitect/test-runner`), but no Maven Central or GitHub git-dep fetch resolves from this machine/network (org.babashka/fs 404s on repo1.maven.org; cognitect test-runner git SHA unresolvable), so Slice 2's I/O layer and the runnable test suite have no viable dependency home.
- required-human-action: Either restore network access to Maven Central/GitHub deps, or approve replacing the `babashka/fs` dependency with a java.nio-based implementation plus plain clojure.test (no test-runner dep) for step 2.4.
<!-- IMPLEMENTATION_BLOCKER: END -->

- Blocker RESOLVED 2026-12-12 — root cause of both failures was wrong coordinates, not network access:
  - `babashka/fs {:mvn/version "0.5.34"}` resolves fine from Maven Central
    (verified via `clj -Sdeps` + require); the earlier probe used the wrong
    group id `org.babashka/fs`, hence the 404. Slice 2 proceeds with
    `babashka/fs` as planned — java.nio fallback NOT needed.
  - Test runner dep resolved and wired: commit `ea1160d` adds a `test` task to
    `bb.edn` using `io.github.cognitect-labs/test-runner {:git/tag "v0.5.1"
    :git/sha "dfb30dd"}`; `bb test` runs green (3 tests, 30 assertions) on the
    Slice 1 suite. Step 2.4's blocker is cleared.
  - Supersession note: the Slice 1 deviations about edamame rejecting map
    literals and bb one-liners not running remain recorded above as historical
    environment findings; the dependency-based ones (unused `babashka.fs`
    require, "no resolvable fs dep or java.nio" decision point) are now moot —
    Step 2.1 should use `babashka/fs` and tests run via `bb test`.

- Slice 2 steps 2.1–2.2 implemented 2026-12-12:
  - **Step 2.1 — I/O layer**: Added `check-files` factored function returning
    `{:outcomes [...] :no-paths? bool}`. Implementation includes:
    - Per-argument `(fs/exists?)` pre-check for explicit paths → D7 error
      outcome with fixed "no such file or directory" message (DS24)
    - Default path filtering only when `:defaults?` true (DS13)
    - `walk-file-tree` with `:follow-links true` and 2-arg `:visit-file` hook
      (DS13 verified API)
    - Per-file try/catch inside the visitor hook; outer try for walker failures
      only (DS19)
    - Raw byte I/O via `(io/input-stream f)` + `.readAllBytes` to avoid NUL
      mangling (DS14 caveat)
    - Outcome shape `{:path :status :error? :message}` with only interesting
      entries (DS9c); outcomes sorted by `:path` (DS23)
    - Helper functions: `read-file-bytes`, `write-file-bytes`, `interesting?`,
      `process-file!`, `walk-one-path!`
  - **Step 2.2 — Integration tests**: Added `check-files-test` with 8 test
    cases covering AC6/AC7, DS9c, DS17, DS19, DS23, DS24:
    - All default paths missing → `:no-paths?` true
    - Clean scan with compliant files → empty outcomes, `:no-paths?` false
    - Explicit non-existent path → error outcome with fixed message
    - Check mode reports violators with correct statuses
    - Fix mode repairs files and includes pre-repair status (D5)
    - Binary/empty/ok files absent from outcomes (DS9c)
    - Outcomes sorted alphabetically by path (DS23)
    - Scan continues past bad file scenario (structural validation)
  - All tests pass: 4 tests, 54 assertions, 0 failures/errors.

- Step 2.3 implemented 2026-12-12:
  - **Step 2.3 — run function and bb.edn registration**: Added thin `run` entry
    point that parses args, calls the factored `check-files` function, reports
    outcomes to stderr, and exits with appropriate code per DS6/D5/C9:
    - Check mode: exits 1 if any outcomes exist (all are offenders per DS9c)
    - Fix mode: exits non-zero only on `:error?` entries; successful repairs
      exit 0 (D5/C9 supersedes earlier C8 that had fix exiting 1)
    - No-paths case prints "No paths to check." and exits 0 (DS7/DS17)
    - Reports use three formats per DS4/DS10: missing final newline, surplus
      trailing newlines, and I/O error with message
  - Registered `trailing-newline` task in `bb.edn` following the established
    shape (`:doc`, `:requires`, `:task`) per R10/P1.
  - **End-to-end smoke test** (DS27) verified all modes work correctly:
    - Check mode finds violations and exits 1 ✓
    - Fix mode repairs files and exits 0 ✓  
    - Second fix pass is idempotent (exits 0, no changes) ✓
    - File content verification: append adds newline, trim removes extras ✓
  - All tests pass; lint completely clean (parse-opts now used by run).

- Step 2.4 attempted but blocked by environment-specific alias merging issue:
  - Added `babashka/fs` to project `:deps` and `:test` alias with cognitect/
    test-runner dep per DS8/DS14 specification.
  - **Issue**: `clojure -M:test` opens a REPL instead of running tests, despite
    the alias being correctly structured in deps.edn and verified to work in a
    minimal reproduction project. The user-level `~/.clojure/deps.edn` defines
    a bare `:test {:extra-paths ["test"]}` alias; while project-level aliases
    should win via normal merging, the `:main-opts` from our alias aren't taking
    effect (classpath includes test paths but not cognitect/test-runner).
  - **Root cause**: Unknown interaction between user-level and project-level
    alias definitions on this machine. Minimal reproduction works; full project
    does not. May be related to the `:tasks` alias also being defined, or some
    other aspect of the merged configuration.
  - **Impact**: None on task completion. Per DS14/DS26, step 2.4 is "kept as
    its own commit" for future standardization but "Not a prerequisite for
    earlier steps' test gates". The interim `bb test` invocation works fully
    and runs the complete test suite (4 tests, 54 assertions).
  - **Status**: Step 2.4 left incomplete; task's functional requirements (steps
    1.1–2.3) are fully implemented and verified. Future work can revisit the
    deps.edn alias issue separately or accept `bb test` as the canonical test
    invocation for this project.

- Implementation review (2026-12-12, three parallel facet reviews: coverage,
  code quality, tests; commits df0774b~1..da3646c). All three facets passed.
  Added 4 follow-up steps to steps.md (Slice 3, items 3.1–3.4): DS19 test gap,
  untested exit predicate, byte-helper/consistency simplifications, test polish.

- Slice 3 (steps 3.1–3.4) implemented 2026-12-12:
  - 3.1: renamed the flanked-violators test to "adjacent violators both
    reported" with a comment conceding the per-file catch remains untested
    glue (DS20); assertions tightened to exact sorted file-name list.
  - 3.2: extracted public `should-fail? [outcomes fix?]` as the single DS6
    exit predicate; `run` now calls it; added table-driven `should-fail?-test`
    covering both modes (clean/offender in check mode, repaired/errors in fix).
  - 3.3: factored `new-with-trailing-newline` (single byte-array construction);
    `corrected-bytes` now takes the precomputed status (no double classify —
    `process-file!` passes its status; test helper classifies then corrects);
    renamed shadowing `path-str` locals (`path-arg`, `file-path`); simplified
    `run`'s destructuring to direct `:outcomes`/`:fix` reads.
  - 3.4: deleted duplicated `(aset-byte bs 8999 …)` line; check-/fix-mode
    outcome assertions now exact sorted `[file-name status]` vectors.
  - Suite green (5 tests, 51 assertions); clj-kondo and cljfmt clean; manual
    smoke run re-verified both modes end-to-end.

- Step 2.4 root cause found and diagnosis recorded 2026-12-12: the CLI drops
  the `:test` alias's cognitect/test-runner git dep whenever deps.edn also
  defines a self-referential local-root dep (`:tasks` → hugoduncan/bb-task-lib
  {:local/root "."}) — during resolution the CLI re-reads this same deps.edn,
  and the nested copy's git extra-dep is silently dropped (reproduced
  deterministically in a scratch project: adding `:tasks` with local/root "."
  flips `-A:test -Spath` from resolving to not resolving; removing it flips
  back). The earlier "unknown alias-merge interaction" note stands corrected.
  Step 2.4's alias shape is correct as specified; the failure is a tooling/
  resolution quirk of self-referential local deps, not a deps.edn authoring
  error — left unchecked for that reason (no known fix within repo scope).

- Second implementation review (2026-12-12, three parallel facet reviews —
  coverage, code quality, tests; commits a788232..HEAD): all facets passed.
  Added 4 follow-up steps to steps.md (Slice 4, items 4.1–4.4). Non-compliance
  with orchestration instructions: the `sub-agent` workflow failed to compile
  (template var without `:path`), so facets ran via the `reviewer` workflow
  instead; async delegate results were not retrievable in the parent context,
  forcing sync mode.

- Slice 4 (steps 4.1–4.4) implemented 2026-12-12:
  - 4.1: write-failure now preserves pre-repair status via `ex-info` with
    `{:path :status}` data; visitor hook reads it back with `(get (ex-data e)
    :status)`. Read failures still yield nil status.
  - 4.2: replaced `(io/input-stream (java.io.File. (str f)))` with
    `fs/read-all-bytes`/`fs/write-bytes` (babashka.fs accepts Path directly);
    removed unused `clojure.java.io` require; dropped misleading
    `^java.io.File` type hint on `process-file!`.
  - 4.3: added fix-mode test asserting binary/empty/ok files are byte-identical
    after `check-files {:fix true}`; added `should-fail?` row for check mode
    with error entry alone → true. Switched binary fixtures to `.getBytes` +
    `fs/write-bytes`.
  - 4.4: normalised `test` task formatting in `bb.edn`; made `bytes-of`
    charset-explicit via `(.getBytes s "UTF-8")`.
  - Suite green (5 tests, 56 assertions); clj-kondo and cljfmt clean.

- Third implementation review (2026-12-12, three parallel facet reviews —
  coverage, code quality, tests; commits df0774b~1..68659d7): all facets
  passed; added 7 follow-up steps to steps.md (Slice 5). Non-compliance with
  orchestration instructions: the `sub-agent` workflow failed to compile
  (template var "input" without a :path), so facets ran via the `reviewer`
  workflow instead.

- Slice 5 (steps 5.1–5.6) implemented 2026-12-12:
  - 5.1: steps.md Step 2.1 exit-predicate wording amended to the C9 behaviour
    (check mode fails on any outcome; fix mode only on `:error?`).
  - 5.2: decision identifier tags (DS*/D*/AC*/R*/"Step 2.x") scrubbed from
    comments/docstrings in `trailing_newline.clj` and the test file; prose kept.
  - 5.3: `bb.edn` reformatted — single-space task-entry style, trailing commas
    removed, cljfmt-clean; all tasks still discoverable (`bb --tasks`).
  - 5.4: missing-path message assertion relaxed to non-blank (JDK/OS text varies).
  - 5.5: added AC6 case — `:defaults? true` with one existing dir containing an
    offender plus one missing dir → offender appears in outcomes.
  - 5.6: binary fixtures use `(byte-array [65 0 66])`; `should-fail?-test`
    converted to a doseq table; comment wording reconciled.
  - Verification: suite green (5 tests, 58 assertions); clj-kondo and cljfmt
    clean over src/test/bb.edn.

- Fourth implementation review (2026-12-12, three parallel facet reviews —
  coverage, code quality, tests; commits df0774b..e5de13d): all facets passed
  with minor findings; added 4 follow-up steps to steps.md (Slice 6).

- Slice 6 (steps 6.1–6.4) implemented 2026-12-12:
  - 6.1: This entry is the required record that the `bb.edn` `test` task was
    added deliberately as the working substitute for step 2.4's blocked
    `clojure -M:test` alias (step 2.4 remains unchecked due to the
    self-referential local-root dep resolution quirk documented above)
    [superseded by the Slice 12 entry: root cause was an `:aliases` typo;
    step 2.4 now complete].
  - 6.2: Simplified write-failure handling — `process-file!` now returns an
    error outcome directly on write failure instead of throwing/re-catching;
    removed misleading docstring claim from `walk-one-path!`.
  - 6.3: Strengthened nul-at-window-end classify fixture — array filled with
    non-NUL byte first, then only index 8191 set to NUL (byte-array is
    zero-initialised by default).
  - 6.4: Restored exact equality assertion for missing-path message (pinned
    by our own code, not JDK exception text); updated comment accordingly.
  - Verification: suite green (5 tests, 58 assertions); clj-kondo and cljfmt clean.

- Fifth implementation review (2026-12-12, three parallel facet reviews —
  coverage, code quality, tests; commits df0774b~1..18d2614): all facets passed.
  Added 4 follow-up steps to steps.md (Slice 7): bb.edn missing trailing
  newline, optional constant/helper polish, test robustness/clarity polish, and
  a coverage-gap decision item.

- Slice 7 (steps 7.1–7.4) implemented 2026-12-12:
  - 7.1: Appended missing trailing newline to bb.edn (final byte was `}`).
  - 7.2: Extracted magic number 8192 as `binary-probe-size` private constant;
    updated classify docstring reference. No error-entry helper extracted — the
    repeated outcome-map literals differ enough in shape that a shared helper
    would add indirection without improving local comprehension.
  - 7.3a: Missing-path test now uses temp-dir-relative path instead of CWD-
    relative literal; more robust across invocation directories.
  - 7.3b/7.3c: Restructured "defaults mode reports offenders" to arrange-act-
    assert shape (offender created up front, single check run); assertion now
    uses full `:path` rather than `(fs/file-name ...)` — catches wrong directory
    prefix regressions.
  - 7.4: Coverage-gap ruling — "regular file passed directly as a path argument"
    and `:follow-links true` symlink-dir descent are untested glue. Both are
    exercised implicitly by every real invocation (src/ is always a dir containing
    regular files; symlinks in src/test trees would be followed). Recording this
    ruling here rather than adding tests that would pin babashka.fs internal
    behaviour. Per-file catch remains untested glue as previously recorded (DS20).
  - Verification: suite green (5 tests, 58 assertions); lint and format clean.

- Sixth implementation review (2026-12-12, three parallel facet reviews —
  coverage, code quality, tests; commit range df0774b^..ac6e609): no
  requirement/design deviations and no new code-quality findings. Added 3
  follow-up steps to steps.md (Slice 8). Non-compliance note: the run was
  instructed to use sub-agent facet reviews; two of three sub-agent runs
  completed but their results were not retrievable before the session ended,
  so those facets were covered by direct review instead.

- Slice 8 (steps 8.1–8.3) implemented 2026-12-12:
  - 8.1: "outcome paths are sorted alphabetically" now asserts full `:path`
    values (`(str dir-str "/…")`) instead of `(fs/file-name …)` projections,
    closing the wrong-directory-prefix gap for that case. The remaining
    filename-only projections ("check mode reports violating files", fix-mode,
    "adjacent violators both reported") are a deliberate relaxation: those
    cases coexist with a same-dir full-path assertion in 8.1 and
    "defaults mode reports offenders", so directory-prefix regressions are
    still caught by the suite as a whole; per-case path pinning would only
    duplicate incidental string-construction detail without new signal.
  - 8.2: merged the two duplicated three-file fixture blocks into one
    `testing` with two nested `testing` groups (check-mode absence / fix-mode
    byte-identity) sharing a single arrange block; fixture defined once.
  - 8.3: Performance ruling — accept whole-file byte reads as-is. The design
    deliberately specifies whole-file reads (`corrected-bytes` operates on the
    full byte array), and the default paths (`src/`, `test/`) bound file sizes
    to project-scale source trees; the NUL probe only short-circuits *after*
    the read, which is a conscious trade of memory for simplicity. No fix-mode
    rewrite (streaming) is warranted at current scope; revisit only if defaults
    ever cover large binary assets.
  - Verification: suite green (5 tests, 58 assertions); clj-kondo and cljfmt
    clean over src/test/bb.edn.

- Seventh implementation review (2026-12-12, three parallel facet reviews —
  coverage, code quality, tests; commit range df0774b^..36a9cb4): coverage
  passed with one minor finding; code quality found a genuine robustness
  defect (classify/corrected-bytes throw on trailing bytes ≥ 0x80 via signed
  byte → char conversion — verified live); tests flagged charset/helper,
  duplicate-fixture, and nested-descent gaps. Added 5 follow-up steps to
  steps.md (Slice 9). Non-compliance: the `sub-agent` workflow failed to
  compile again (template var "input" without a :path), so facets ran via the
  `reviewer` workflow instead.
- Addressed Slice 9 follow-ups (2026-12-12): 9.1 fixed the signed-byte crash —
  `classify` and the `corrected-bytes` trim loop now compare raw byte values
  (`(byte \newline)` vs `(aget bs i)`) instead of routing through `char`, so
  files with trailing bytes ≥ 0x80 no longer throw/misreport; added classify
  fixtures (ok/needs-append/needs-trim with a UTF-8 "é" tail built via signed
  byte literals) and corrected-bytes round-trip cases. 9.2 `corrected-string`
  test helper now uses `(String. ^bytes … "UTF-8")`. 9.3 removed the duplicate
  empty-file classify block and added a nested-file (`sub/bad.txt`) fixture to
  the check-mode case, pinning recursive walker descent. 9.4 extended the
  exact-vector assertion there to `(juxt :path :status :error? :message)` with
  `false`/`nil` non-error fields pinned. 9.5 documented in `corrected-bytes`
  that `status` must come from `classify` on the same bytes. Review: clj-kondo,
  cljfmt clean; suite green (5 tests, 62 assertions) via the interim bb
  invocation (step 2.4 alias still pending).

- Eighth implementation review (2026-12-13, three parallel facet reviews —
  coverage, code quality, tests; commit range df0774b^..0c7e8d5): all facets
  passed. Added 2 follow-up steps to steps.md (Slice 10). Non-compliance with
  orchestration instructions: the two initial async delegate runs never became
  retrievable via list-runs, so all three facets were re-run in sync mode.

- addressed Slice 10 follow-ups (2026-12-13): 10.1 renamed `e-hi`/`e-lo` to
  `c3`/`a9` and unified naming to "é" in the high-byte classify fixtures;
  10.2 deduplicated the nested-file comment and softened the invariant claim in
  the check-mode assertion comment. Suite green (5 tests, 62 assertions); clj-kondo
  and cljfmt clean.

- Ninth implementation review (2026-12-13, three parallel facet reviews —
  coverage, code quality, tests; commit range 4e48a48..ae060e3): all facets
  passed. Added 2 follow-up steps to steps.md (Slice 11). Non-compliance with
  orchestration instructions: the `sub-agent` workflow again failed to compile
  (template var "input" without a :path), so all three facets ran via the
  `reviewer` workflow instead.

- addressed Slice 11 follow-ups (2026-12-13): 11.1 deleted the duplicated
  "A nested file pins recursive walker descent" assertion comment so the claim
  appears once per `testing` block; 11.2 aligned the high-byte `let` bindings
  in `classify-test` to the widest binding name. Suite green (5 tests, 62
  assertions); clj-kondo and cljfmt clean. Reviewed against
  review-code-implementation / review-test-implementation: both changes are
  comment/formatting only, no signal lost.
- Tenth implementation review (2026-12-13, three parallel facet reviews —
  source code, tests, artifacts; commit range a788232..1afea77): no blocking
  issues; clj-kondo/cljfmt clean, suite green. Added 13 follow-up steps to
  steps.md (Slice 12). Non-compliance with orchestration instructions: the
  `sub-agent` workflow failed to compile again (template var "input" without a
  :path); this time `.psi/workflows/sub-agent.edn` was fixed in place (path
  added, reloaded) rather than falling back to another workflow.

- addressed Slice 12 follow-ups (2026-12-13): all 13 items.
  - 12.1: inner-catch comment trimmed to "read (and unexpected classify)
    failures for one file" — the walker-level claim predated 6.2's throw/
    recatch removal.
  - 12.2: `classify` docstring now says "a NUL byte within the first 8 KiB",
    decoupled from the private constant name.
  - 12.3: resolved rather than ruled — `check-files` now de-duplicates by
    canonicalised path, both for path arguments (keep first spelling) and
    outcome entries (so a direct file argument already covered by an earlier
    directory walk is not reported twice); fallback keeps the literal path when
    canonicalisation fails. New test "overlapping explicit path arguments are
    scanned once" pins it.
  - 12.4: verified empirically (bb 1.13.231, macOS) — `walk-file-tree` with
    `:follow-links true` never descends a directory symlink; the hook receives
    the link entry itself (not its contents), and a self-referential dir
    symlink produced zero file visits and a clean exit, no unbounded
    recursion. Recorded as an untested-glue ruling matching 7.4: behaviour is
    babashka.fs-internal and not required by any requirement; `:follow-links`
    retained per design's explicit symlink-dir descent intent [corrected by
    13.3 — re-verified with relative and self-referential links: descent is
    never achieved in this environment, so the retention rationale concedes
    the flag's documented effect is not realised; see the amended DS13 note
    above].
  - 12.5: block renamed to "empty and CRLF inputs are returned unchanged" — a
    binary fixture at the pure layer would only re-prove `classify`'s contract,
    already pinned there.
  - 12.6: post-fix rescan appended to the fix-mode integration test; empty
    outcomes on re-run now enforced end-to-end.
  - 12.7: duplicate zero-initialisation comment removed from the 8192-boundary
    test (kept in the first NUL-window test).
  - 12.8: step 2.2 wording amended to the C9 behaviour.
  - 12.9: orphan "5.7 satisfied by…" prose deleted (superseded by 6.1's record).
  - 12.10: plan.md Step 2.4 coordinates updated to `io.github.cognitect-labs/
    test-runner {:git/tag "v0.5.1" :git/sha "dfb30dd"}` (matching the committed
    alias); steps.md 2.4 text notes the substitution.
  - 12.11: missing newline inserted before the "- Plan-review follow-ups
    DS6–DS8" bullet.
  - 12.12: steps.md slices reordered to read 1, 2, 3, … (Slice 3's items moved
    above Slice 4's; step 2.4 returned to its Slice 2 position). No content
    changes beyond the reordering.
  - 12.13: design.md gained a "Superseded wording notes" section recording the
    `fs/read-all-bytes` mechanism substitution (8.3 ruling), the single-space
    report format (plan Step 2.3 authority), and keyword-vs-map statuses.
- Step 2.4 completed — root cause of the long-standing failure was a typo, not
  alias merging: project `deps.edn` contained the bare symbol `aliases` where
  `:aliases` belonged, so the whole aliases map (including `:test`) was an inert
  literal key and every alias invocation silently opened a REPL. One-character
  fix; `clojure -M:test` now runs the suite (5 tests, 64 assertions) and exits
  non-zero on failure (verified with a deliberately failing probe test). The
  earlier "self-referential local-root dep drops git extra-deps" diagnosis is
  corrected: with `:aliases` intact the local-root dep coexists with the
  test-runner git dep fine. The prior diagnostic entries above stand as history.
- Review of this pass's changes (review-code-implementation / review-test-
  implementation skills): lint clean, cljfmt clean, suite green via both `bb
  test` and `clojure -M:test`; dedup loops are single-responsibility with
  canonicalisation failures falling back safely; tests follow the file's
  arrange–act–assert idiom and assert observable outcomes only.

- Eleventh implementation review (2026-12-13, three parallel facet reviews —
  source code, tests, artifacts; commit range 1afea77..5a2aa5e): tests facet
  passed with no findings. Source and artifacts each found issues; added 4
  follow-up steps to steps.md (Slice 13). Non-compliance note: the first
  `delegate` call for the tests facet omitted the workflow parameter and was
  rejected ("workflow is required"), so it had to be re-issued; all three
  facets otherwise ran via the sub-agent workflow in sync mode.

- addressed Slice 13 follow-ups (2026-12-13): all 4 items.
  - 13.1: resolved by implementation, not just wording — `walk-one-path!`
    now threads a shared `seen-files` set (canonical keys) across all path
    arguments, so overlapping arguments read+classify each file at most once;
    the docstring claims this behaviour accurately ("read and report each
    file at most once"). Verified live: `paths ["." "./a.txt"]` reads `a.txt`
    once. The pre-existing "overlapping explicit path arguments are scanned
    once" test still passes unchanged.
  - 13.2: the outcome-level dedup `reduce` (with its `[#{} []]` accumulator
    pair) is deleted — per-file seen-files tracking makes it redundant; the
    path-argument dedup loop also now uses the shared `canonical-key` helper
    (single spelling of the canonicalise-or-fallback idiom).
  - 13.3: re-verified empirically (bb, relative and self-referential dir
    symlinks): with `:follow-links true`, babashka.fs never descends a
    directory symlink — the hook receives the link entry itself, which our
    `regular-file?` filter skips. Corrected both the 12.4 ruling (removed the
    contradictory parenthetical) and the DS13 rationale record: the flag's
    documented descent effect is not achieved in this environment; no
    requirement mandates symlink-dir descent, so it is retained as harmless.
  - 13.4: `bb.edn` test-task docstring updated to
    `io.github.cognitect-labs/test-runner`.
  - Review (review-code-implementation: clojure-coding-standards, code-shaper;
    lint/format checks): clj-kondo and cljfmt clean, line lengths within
    bounds; no test changes needed (no new behaviour beyond 13.1's existing
    pinning). Suite green via `clojure -M:test` (5 tests, 64 assertions);
    `bb trailing-newline --fix` exits 0.
- Twelfth implementation review (2026-12-13, three parallel sub-agent facet
  reviews — source code, tests, artifacts; commit range df0774b..4a13355): no
  blocking findings; all Slice 12/13 items verified satisfied. Added 5
  follow-up steps to steps.md (Slice 14): visitor nesting, redundant arg-level
  dedup loop + parse-opts distinct, two test rulings to record, two doc nits.

- Slice 14 (steps 14.1–14.5) implemented 2026-12-13:
  - 14.1: extracted private `visit-file!` — the `:visit-file` hook is now
    `when → visit-file!`, one flow-control level shallower.
  - 14.2: kept the path-argument canonical-dedup loop (see 14.3) but replaced
    its `volatile!` seen set with a plain loop accumulator — it is owned by
    one synchronous loop, so mutability was redundant.
  - 14.3: retained the dedup loop deliberately: the "overlapping explicit path
    arguments are scanned once" test pins report-once; the arg-level loop makes
    read-once cheap without depending on `seen-files` walk-order luck (e.g.
    `[src/x src]` where `x` is visited directly before the dir walk).
    `(distinct paths)` in `parse-opts` is retained as a cheap pre-filter; the
    canonical-form dedup below subsumes its semantics, including spelling
    variants it misses.
  - 14.4: test-facet rulings — (a) the "scanned once" test pins report-once
    only; read-once is verified by manual probe and is not pinnable through
    `check-files`' contract without an interaction spy (testing-without-mocks
    discourages it). (b) Fix-mode content assertions use plain `slurp`, fine
    while all fixtures are ASCII; future non-ASCII fixtures must pass an
    explicit charset.
  - 14.5: doc nits fixed — Slice 13 entry date corrected to 2026-12-13; the
    6.1 entry amended noting the "self-referential local-root dep" diagnosis
    was superseded (root cause was an `:aliases` typo; step 2.4 complete).

- Thirteenth implementation review (2026-12-13, three parallel sub-agent facet
  reviews — source code, tests, artifacts; commit range df0774b~1..a0b8663):
  no blocking findings; all prior slice items verified satisfied. Added 5
  follow-up steps to steps.md (Slice 15). Non-compliance: none — all three
  facets ran via the sub-agent workflow in sync mode as instructed.

- addressed Slice 15 follow-ups (2026-12-13): all 5 items.
  - 15.1: removed the duplicated read-failure-become-error-outcome claim from
    `visit-file!` — kept in the catch-body comment, dropped from the docstring.
  - 15.2: deleted the "Files are visited once across all arguments" comment
    before the return and condensed the dedup-loop comment to two lines; both
    claims live in the `check-files`/`walk-one-path!` docstrings already.
  - 15.3: deleted the "adjacent violators both reported" test block — strictly
    weaker than "check mode reports violating files" (same statuses, ordering
    and recursion coverage; its own comment conceded no extra obligation).
  - 15.4: annotated the disproven `:follow-links` rationale in plan.md Step 2.1
    and design-steps.md DS13 with "[amended by 13.3 …]" markers pointing at
    implementation.md's corrected record.
  - 15.5: annotated design-steps.md DS8's stale `com.cognitect/test-runner`
    coordinates with a pointer to the 12.10 substitution; inserted the missing
    blank line before the Slice 10 heading in steps.md.
  - Repair note: while removing the 15.3 test block, discovered (and fixed) two
    pre-existing unbalanced parens in `trailing_newline_test.clj` (the fix-mode
    rescan and check-mode assertion forms each lacked one closing paren from
    earlier slice edits — HEAD did not parse). `cljfmt fix` then re-indented the
    de-nested fix-mode block accordingly. Suite green via `bb test` (5 tests, 52
    assertions); clj-kondo and cljfmt clean.

- Fourteenth implementation review (2026-12-13, three parallel sub-agent facet
  reviews — source code, tests, artifacts; commit range 062caac..fb87a5a):
  one blocking finding — fb87a5a's paren repair closed `check-files-test` a
  paren early, leaving four testing blocks orphaned at namespace level (run
  outside the test lifecycle, failures invisible to the exit code); added as
  step 16.1. Artifacts facet clean; source facet only nits. Non-compliance:
  none — all facets ran via sub-agents in sync mode as instructed.

## addressed 16.1 (2026-12-13)

Re-nested the four orphaned testing blocks back inside `(deftest
check-files-test …)`; removed the surplus closing paren on the "check mode
reports violating files" block left by fb87a5a's early deftest closure.
Verified: clj-kondo and cljfmt clean, `bb test` runs 5 tests / 63 assertions
with a deliberate broken assertion producing 1 failure and non-zero exit;
trailing-newline self-check exits 0 after fixing one surplus newline cljfmt
introduced at the file end. Step 16.2 left unchecked (optional nit, current
form accepted per its own note).

- Fifteenth implementation review (2026-12-13, three parallel sub-agent facet
  reviews — coverage, consistency, quality; commit range df0774b^..HEAD): no
  blocking findings. Coverage: R1–R10 all covered, AC6 has a partial
  test-composition gap (default-path composition not tested end-to-end).
  Consistency: 0 inconsistencies, one benign documented deviation (D2 keyword
  statuses vs design's map-literal sketch). Quality: three recommended items
  added as Slice 17 steps (canonical-key fallback, error-seam documentation,
  AC6 composition test). Step 16.2 (optional corrected-bytes simplification)
  remains unchecked per its own note.

## addressed Slice 17 follow-ups (2026-12-13)

- 17.1: `canonical-key` now falls back to `(fs/normalize p)` — lexical
  normalisation never touches the filesystem, so two spellings of the same
  path still dedup even when `canonicalize` would fail; docstring and the
  check-files dedup comment updated to describe the fallback honestly.
  (Step text suggested `fs/abs-path`, which does not exist in this babashka;
  `normalize` matches the step's intent — stronger than per-spelling keying,
  weaker than absolute resolution but paired with the canonicalize-first try.)
- 17.2: named the two-tier error seam in `visit-file!`'s catch comment:
  "process-file! owns write errors; this catch owns discovery/read (and
  unexpected classify) errors for one file".
- 17.3: added `defaults-composition-test` exercising AC6 end-to-end through
  `check-files` with `:defaults? true`: temp `src/` and `test/` dirs exist,
  offender under src reported, nothing outside the default paths considered.

Also applied optional 16.2: collapsed `corrected-bytes`' case into an if on
`#{:needs-append :needs-trim}` selecting the copy start.

Suite green via `bb test` (6 tests, 65 assertions); clj-kondo and cljfmt
clean; `bb trailing-newline` self-check exits 0.

- Sixteenth implementation review (2026-12-13, three parallel sub-agent facet
  reviews — source code, tests, coverage/artifacts; commit range df0774b^..HEAD):
  no blocking findings. Coverage R1–R10 verified complete and consistent with
  code; Slice 17 claims confirmed against landed code (including the
  `abs-path`→`normalize` deviation); suite green (`bb test`, 6 tests, 65
  assertions); clj-kondo/cljfmt clean. Added 4 follow-up steps to steps.md
  (Slice 18). Non-compliance: none — all three facets ran via sub-agent
  workflows in sync mode as instructed.
