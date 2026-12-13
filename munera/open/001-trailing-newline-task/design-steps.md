# Design steps — Task 001: `:trailing-newline`

Follow-up items arising from the plan/steps review (2026-12-12). Each item is
an actionable finding not already captured in design.md / plan.md / steps.md.

## Slice 1

- [x] **DS1 — Resolve fix-mode exit code: D5 conflicts with R1.** Plan Step
      2.1 and decision D5 keep "fix mode exits 1 when it found offenders", but
      requirements R1 explicitly say "in fix mode it appends a single trailing
      newline **and exits zero**". Design D5 justifies the deviation, but the
      requirement text is not amended to match. Either amend R1 (record as a
      user decision superseding the original exit-zero wording) or change
      D5/plan Step 2.3 so fix mode exits 0 after successful repair. Do not
      implement Step 2.3's exit policy until this is settled — it changes the
      contract of the outcome seam (T1) and its integration tests (Step 2.2).
      *Resolved 2026-12-12: D5 kept (fix mode exits 1 when it repaired files);
      requirements R1 amended with a superseding decision record. Plan updated.*

- [x] **DS2 — I/O-error behaviour: "not silently successful" has no plan
      step.** Requirements keep the residual obligation that I/O errors are
      only constrained by "not silently successful" (decided C6), but neither
      the design nor the plan/steps address read/write failures at all. Add an
      explicit, minimal handling decision — e.g. unreadable/unwritable files
      are reported to stderr and cause a non-zero exit — and reflect it in the
      outcome data shape (T1 seam) so Step 2.1's factored function can carry
      the error case without calling `System/exit`.
      *Resolved 2026-12-12: new decision D7 — read/write failures produce an
      outcome entry reported to stderr and cause non-zero exit; outcome shape
      extended in design and plan Step 2.1.*

- [x] **DS3 — Confirm `bb.edn` entry keys: `:requires` vs `:files`.** The
      requirements' "Task shape" clause names `{:doc :files :task}` while all
      existing tasks in `bb.edn` (and design/plan) use `{:doc :requires :task}`.
      Almost certainly the requirement text is stale, but Step 2.3 should
      proceed with the actual precedent keys and note the requirement-text
      discrepancy rather than inventing a `:files` key.
      *Resolved 2026-12-12: confirmed — existing tasks in `bb.edn` use
      `{:doc :requires :task}`; requirements' Task-shape clause corrected to
      match.*

- [x] **DS4 — Specify the I/O-error stderr message format.** The design's
      "Reporting" section defines only two offending-file formats (missing /
      surplus trailing newlines), but plan Step 2.3 and D7 require `run` to
      also report per-file I/O-error outcomes. Add a third message format to
      design.md Reporting (e.g. `trailing-newline: error   <path>`, or include
      the exception message) so Step 2.1/2.3 don't each invent one.
      *Resolved 2026-12-12: third format defined in plan Step 2.3 —*
      `trailing-newline: I/O error   <path>  <exception message>` *(from*
      `(ex-message e)`*), for outcome entries with `:error? true` (D7). Recorded
      in plan.md rather than design.md because design.md was read-only for this
      follow-up pass; the plan is the sole authority Steps 2.1/2.3 implement.*

- [x] **DS5 — Align plan.md steps with steps.md.** `steps.md` carries a
      Step 2.4 (deps.edn `:test` alias, T2) that has no corresponding step
      section in plan.md; it appears only under decision T2 and the
      verification line. Add a Step 2.4 description to plan.md Slice 2 (or an
      explicit cross-reference) so the two files agree on the step set.
      *Resolved 2026-12-12: plan.md Slice 2 gained a "Step 2.4 — `:test` alias
      in `deps.edn` (T2)" section (same commit-separation rationale as here);
      steps.md 2.4 cross-references it.*

- [x] **DS6 — Define the exit predicate in terms of outcome data.** Plan Step
      2.1 says "exit 1 iff any offending file or I/O error" but never states
      whether a *repaired* file counts as "offending". D5 (fix mode exits
      non-zero after repairs) implies yes, and this is the contract of the T1
      seam that Step 2.2's integration tests must assert. Specify it explicitly
      in the outcome-seam description — e.g. exit condition = any outcome with
      status `:needs-append`/`:needs-trim` (in either mode) or `:error? true` —
      so Steps 2.1–2.3 implement one shared definition rather than each
      re-deriving it from prose.
      *Resolved 2026-12-12: exit predicate defined once, in the design's
      Outcome data shape (T1) section and mirrored in plan Step 2.1 / steps.md
      2.1–2.3: `(some :error? outcomes)` or any outcome with status
      `:needs-append`/`:needs-trim` — i.e. a repaired file counts as offending
      (consistent with D5). Note: exit predicate uses `:status`, not
      `:action`; `:action :repaired` is report-only.*

- [x] **DS7 — Specify all-paths-missing and explicit-path-does-not-exist
      behaviour.** Design ("File discovery") states default paths empty after
      `fs/exists?` filtering → print message, exit 0; no plan step or test
      covers this (Step 2.2 covers only *some* dirs missing), and the case of
      an explicit path argument that does not exist is unspecified — check what
      `babashka.fs/walk-files` does with a non-existent directory/file path
      (error vs empty) and decide: skip silently, error, or exit 0. Add the
      chosen behaviour to plan Step 2.1/2.3 and a test case to Step 2.2.
      *Resolved 2026-12-12 (empirically verified on bb 1.13.231):*
      - `babashka.fs/walk-files` does **not exist** in current Babashka
        (`fs/walk-file-tree` is the walker; visitor-based, and lazy seqing a
        single-arg call throws `ArityException`). Design/plan reference to
        `walk-files` is stale; corrected to `walk-file-tree`.
      - A non-existent (or file) path passed to `walk-file-tree` yields an
        exception via the visitor's `:visit-file-failed`; plan decision: wrap
        each walk in `(try ... (catch Exception e outcome {:error? true}))` —
        explicit paths that don't exist produce one D7 error outcome (reported,
        non-zero exit), not a crash and not silent skip.
      - All default paths missing after `fs/exists?` filter → "No paths to
        check." message, exit 0 (`file-lengths` precedent). Added to plan Step
        2.1/2.3 and steps.md 2.1/2.2 test cases.*

- [x] **DS8 — Make the test invocation actually runnable.** Plan Step 2.4 /
      decision T2 claim "`clojure -M:test` runs the suite", but a `:test` deps
      alias with only `:extra-paths` and `:extra-deps` executes nothing on its
      own (no main, no runner; repo has no existing test task). Specify the
      concrete invocation before implementing Step 2.4 — options: add
      `:main-opts` with a test-runner dep (e.g. `cognitect/test-runner`), an
      explicit `-e "(require ...) (run-tests)"` command recorded in the step,
      or run the suite via bb instead of CLI. Update Step 2.4's verification
      line to match.
      *Resolved 2026-12-12: chose `:main-opts ["-m" "cognitect.test-runner"]`
      with `:extra-deps {com.cognitect/test-runner {:git/sha
      "f7ef16dc3b8332bc02ae094745e0ec8ee363c02d"}}`, recording the exact
      invocation in plan Step 2.4 [coordinates substituted per 12.10: the
      committed alias uses `io.github.cognitect-labs/test-runner {:git/tag
      "v0.5.1" :git/sha "dfb30dd"}`]. Note: user-level `~/.clojure/deps.edn`
      already defines a bare `:test` alias (`{:extra-paths ["test"]}`); a
      project-level alias of the same name wins via normal alias merging, but
      the project alias must declare `:main-opts`/`:extra-deps` itself. Also
      verified: `clojure -M:test` on this repo currently has no `babashka.fs`
      on the classpath (project deps.edn `:deps {}`), so Step 2.4's alias must
      add `org.clojure/clojure` **and** the task namespace's runtime deps
      (`babashka/fs`) to run tests that require them.*

- [x] **DS9 — Settle the outcome entry shape: fix-mode `:status` semantics,
      walk-failure fields, and offending-vs-all-files inclusion.** Merge of
      plan-review sub-agent findings. Pin down, once, in design "Outcome data
      shape" + plan Step 2.1: (a) `:status` is the *pre-repair* classification
      (the DS6 predicate relies on this — a repaired file keeps
      `:needs-append`/`:needs-trim` and gains `:action :repaired`); (b) what an
      I/O/walk-failure entry carries when there are no bytes to classify
      (`:status` nil-tolerated is already noted in implementation.md, but the
      design doesn't say it — and there is no field carrying the exception
      message that plan Step 2.3's `(ex-message e)` report line needs; either
      add a `:message` field or state where the message comes from); (c) which
      statuses appear in outcomes at all — design implies `{:path :status ...}`
      for every file, but Step 2.2 asserts binary/empty are "absent from
      outcomes"; pick one (e.g. only offending/error/repaired entries appear,
      or all do and reporting filters) and align Steps 2.1/2.2/2.3 and the
      tests.
      *Resolved 2026-12-12 (all three settled once in plan Step 2.1; design.md
      read-only this pass):*
      - *(a)* `:status` is the pre-repair classification; a repaired file keeps
        its `:needs-append`/`:needs-trim` status and gains `:action :repaired`
        — consistent with the DS6 predicate.
      - *(b)* I/O/walk-failure entries carry `:status nil` (nil-tolerated, as
        already noted in implementation.md) plus a new **`:message`** field
        carrying `(ex-message e)`; plan Step 2.3's I/O-error report line reads
        `:message` instead of re-catching at report time. Outcome shape is now
        `{:path :status :action :error? :message}` (`:message` nil except on
        error entries).
      - *(c)* Only **interesting** entries appear in outcomes: statuses
        `:needs-append`, `:needs-trim`, and error entries. `{:ok}`, `{:empty}`,
        and `{:binary}` files produce no entry — consistent with Step 2.2's
        "binary/empty absent from outcomes" assertion, and requiring the same
        for `:ok` (a repaired file is present; a compliant file never is).
        Check reporting, fix reporting, the exit predicate, and the tests all
        consume this one list; no reporting-side filtering needed.*

- [x] **DS10 — Fix-mode output: repaired-file line format and write-failure
      case.** Design Reporting says fix mode "prints what it changed" but only
      three formats exist (check-mode missing/surplus wording + I/O error).
      Specify whether fix mode reuses the offender wordings or has distinct
      "fixed" lines, and pin the outcome for a *failed write* after a
      successful classify/trim (does the entry keep `:status :needs-*` with
      `:error? true`, print one line or two?). Steps 2.1 and 2.3 should not
      each invent an answer.
      *Resolved 2026-12-12 (recorded in plan Step 2.3; design.md read-only this
      pass):*
      - Fix mode **reuses the check-mode offender wordings** verbatim for
        repaired files — no distinct "fixed" lines. One line per interesting
        outcome, same three formats as DS4/Step 2.3; `:action :repaired` is
        not printed (fix mode reporting = "print every non-error entry using
        the offender wording"), so Steps 2.1/2.3 share one formatter.
      - A *failed write* after successful classify/trim yields **one** outcome
        entry for that file: `:status` keeps the pre-repair classification
        (`:needs-append`/`:needs-trim`, per DS9a), with `:error? true` and a
        `:message`; it prints exactly one I/O-error line, not two. In practice
        a write failure replaces the repair entirely (the corrected bytes were
        never written); the entry's status remains meaningful for the exit
        predicate either way.*

- [x] **DS11 — Resolve stale design.md text against DS-resolved decisions.**
      Three spots where design.md contradicts plan/steps/implementation.md:
      (a) D4/"File discovery"/R6-table still name `babashka.fs/walk-files`,
      which DS7 verified does not exist — annotate the design or accept plan
      Step 2.1 as sole authority; (b) design "Exit codes" is self-contradictory
      ("both modes exit 1 iff offending… fix mode *additionally* exits 1") —
      restate it with the DS6 single predicate; (c) DS6's resolution note says
      the predicate is "defined once, in the design's Outcome data shape" but
      the design has no such predicate — either add it to the design or correct
      the cross-reference.
      *Resolved 2026-12-12: this follow-up pass keeps design.md read-only per
      its own task instructions, so resolution is by annotation rather than
      edit — the stale design text is explicitly superseded in plan Step 2.1,
      which now states it is the sole authority for walker mechanics and the
      exit predicate:*
      - *(a)* plan Step 2.1 already records `walk-files` as stale; DS13 above
        adds the current, verified walker API (option keys, 2-arg hooks), making
        design D4's function name purely historical. No further action needed
        before implementation; a future design.md revision should replace
        `walk-files` mentions with `walk-file-tree`.
      - *(b)/(c)* The DS6 single predicate is stated once, in plan Step 2.1
        (mirrored by Steps 2.2/2.3 and steps.md), overriding the design's
        self-contradictory "Exit codes" paragraph. DS6's resolution note is
        corrected here (it claimed the design carried the predicate; it does
        not — plan Step 2.1 does). Implementation proceeds from plan Step 2.1.*

- [x] **DS12 — Decide `corrected-bytes` trim algorithm and boundary test
      cases.** Design's "slice from 0 to (len − trailing-newline-count + 1)"
      leaves the trailing-run count computation unstated; a single
      strip-all-trailing-`\n`s-then-append-one-`\n` covers `:needs-append` and
      `:needs-trim` in one path with no per-status branch. Decide which, and
      add to Step 1.1's edge cases: all-newlines input (`"\n\n"` → `"\n"`), the
      NUL-window boundary index (inside/outside of first 8192 bytes — say which
      exact index is binary), and confirm CRLF EOF behaviour (`\r\n\r\n` trims
      one LF, leaving `\r\n`) with a test fixture.
      *Resolved 2026-12-12 (recorded in plan Step 1.1):*
      - Algorithm: **strip the trailing run of `\n` bytes and append exactly
        one `\n`** — no per-status branch; the same path serves `:needs-append`
        and `:needs-trim`. Verified against the design's stated CRLF behaviour:
        for `"a\r\n\r\n"` strip-all appends `"a\r" + "\n"` = `"a\r\n"`, i.e. it
        does leave one LF after a surviving CR, matching the design Trade-offs
        note ("trims the extra LF, leaving `\r\\n`") exactly — so no special
        CRLF case is needed and the design's slice-formula ambiguity is moot.
      - Boundary pins for Step 1.1 fixtures: NUL window = **byte indices 0–8191
        inclusive**; a NUL at index 8191 → `{:binary}`, a file whose first NUL
        sits at index 8192 classifies on its last byte normally. All-newlines
        input: `"\n\n"` → corrected `"\n"`; `"\n"` alone → `{:ok}` (unchanged);
        `"a\nb\n\n\n\n"` → corrected `"a\nb\n"`. CRLF fixture: bytes `"a\r\n\r\n"`
        classify `{:needs-trim}`, correct to `"a\r\n"`.*

- [x] **DS13 — Choose the missing-path mechanism: explicit `fs/exists?` check
      vs visitor failure path.** Plan Step 2.1 relies on
      `walk-file-tree`'s `:visit-file-failed`/exception path to yield D7 error
      outcomes; implementation.md's DS7 verification found bb sci may swallow
      visitor exceptions and recommends an explicit per-path existence check.
      Pick one mechanism and state it in plan Step 2.1 (the existence-check
      option is also simpler: `file-seq`/explicit walk needs no failure
      callbacks). Related unstated cases to pin while deciding: a path that is
      a regular file rather than a directory; whether symlinked dirs are
      followed (`fs/regular-file?` follows links by default, so dangling
      symlinks would be silently dropped — tension with the no-silent-skip
      stance); where the default-paths `fs/exists?` filter lives (plan Step 2.1
      `default-paths` vs Step 2.3 `run` both describe it) and whether
      `parse-opts` returns unfiltered defaults.
      *Resolved 2026-12-12 after fresh empirical verification on bb 1.13.231
      (walker option/arity facts below supersede parts of the DS7
      implementation.md note):*
      - **Mechanism chosen: hybrid.** Per path argument, an explicit
        `(fs/exists? p)` check first — missing → one D7 error outcome with a
        fixed message; never rely on walker failure hooks for existence. Then
        `walk-file-tree` without `:visit-file-failed` (hooks add no value once
        existence is pre-checked). The DS7-era worry that bb sci swallows
        visitor exceptions is **disproven**: a real, current hook signature is
        used and failures are delivered/propagated correctly — but the
        explicit check remains the single mechanism so behaviour does not depend
        on undocumented sci error propagation.
      - *Walker API facts (verified):* `walk-file-tree`'s visitor option keys
        are **`:pre-visit-dir [dir attrs]`, `:post-visit-dir [dir ex]`,
        `:visit-file [file attrs]`, `:visit-file-failed [file ex]`** — each hook
        takes **2 args** (1-arg hooks throw `ArityException`) and must return
        `:continue`/`:skip-subtree`/`:skip-siblings`/`:terminate` or the walk
        throws; plan/steps previously said `{:visit-file #(...)}` (1 arg),
        which is wrong. Plan Step 2.1 now uses a 2-arg `:visit-file`.
      - *Regular file as path argument:* `walk-file-tree` visits it via
        `:visit-file` (verified) — no special case; the `fs/regular-file?`
        filter admits it and it is checked/fixed like any file.
      - *Symlinked directories:* default walk does **not** descend into a
        symlinked dir — the link arrives at `:visit-file` with
        `(fs/regular-file?) false`, so default behaviour silently drops it.
        Decision: pass **`:follow-links true`** (verified: walker then treats
        it as a dir and descends) [amended by 13.3 — re-verified in this
        environment the descent claim is wrong; the link entry itself reaches
        the hook and is skipped; flag retained as harmless, see
        implementation.md], keeping file symlinks handled by the
        regular-file filter/read-through semantics per design File discovery.
        Dangling symlinked dirs cannot reach `fs/exists?`-style handling of a
        *directory* target; an explicit-path dangling link is instead caught by
        read failure → D7 error outcome (not silent).
      - *Default-paths filter placement:* lives in **Step 2.1's factored
        function**, not in `run`. `parse-opts` (Step 1.2) returns unfiltered
        paths plus a flag distinguishing defaults from explicit args — simplest
        shape: `{:fix bool :paths [...] :defaults? bool}` where `:defaults?` is
        true iff no path arg was given. Explicit paths are **never** filtered
        (missing/explicit → D7 error); only the default `["src" "test"]` set is
        `fs/exists?`-filtered, and "all missing" is detected by the factored
        function returning empty outcomes with `:defaults? true`, letting `run`
        print "No paths to check." + exit 0. Plan Steps 2.1/2.3 updated.*

- [x] **DS14 — Reorder or unblock: test runner (Step 2.4) vs test gates
      (Steps 1.3/2.2).** Steps 1.3 ("all green before commit") and 2.2 have no
      runnable suite until Step 2.4 adds the `:test` alias — but 2.4's
      prerequisites say "none, can land before or after", contradicting those
      gates. Either move 2.4 before Slice 1's test commit, or record an interim
      invocation (e.g. `bb -e "(require 'clojure.test …)"` or per-file run) for
      the 1.3/2.2 green checks. Also fix the stale first entry in
      implementation.md ("must add … `org.clojure/clojure`" — superseded by
      DS8/plan Step 2.4's runner alias), and drop the "project deps or the
      alias" either/or in plan/steps 2.4 (plan prefers project `:deps`; make it
      the single choice).
      *Resolved 2026-12-12:*
      - Chosen option: **record an interim invocation** rather than reorder —
        Step 2.4's `deps.edn` alias still lands as its own commit, and Steps
        1.3/2.2 green-checks use a bb one-liner that needs no `deps.edn` change.
        Verified on this machine (bb 1.13.231): `clojure.test` **is** available
        in bb (`(require '[clojure.test])` resolves; a test file calling
        `(run-tests)` runs and reports). Interim command recorded in plan
        Step 1.3:
        `bb --classpath src -e "(require (quote [hugoduncan.bb-task-lib.trailing-newline-test :as t])) (#'t/run-tests)"`
        (Slice 2 adds `(require '[babashka.fs])`, built into bb). Once Step 2.4
        lands, the normal gate is `clojure -M:test`.
      - The stale implementation.md claim ("Step 2.4 must add `org.clojure/
        clojure`") is corrected with a supersession note appended to
        implementation.md (DS8/plan Step 2.4 chose the cognitect test-runner
        alias instead).
      - Plan/steps 2.4's "project deps or the alias" either/or removed: single
        choice = **`babashka/fs {:mvn/version "0.5.34"}` added to project
        `:deps`** (Slice 2 code needs it under bb regardless); the `:test`
        alias carries only `:extra-paths`, the test-runner dep, and
        `:main-opts`.*

## Third plan-review pass (2026-12-12) — new actionable findings

Third review round (parallel sub-agents: design coverage, under-specified
behaviour, incidental complexity; findings merged and de-duplicated against
DS1–DS14). New items below.

### Slice 1

- [x] **DS15 — `corrected-bytes` strip-all-`\n` algorithm contradicts the CRLF
      fixture (blocking).** Plan Step 1.1 pinned both the DS12 algorithm and a
      CRLF fixture; execution showed `"a\r\n\r\n"` is left unchanged and
      classifies `{:ok}`, not `{:needs-trim}`. Decide one of: (a) CR-aware trim
      + amend classify rule 4; (b) drop the CRLF claims (CRLF out of scope per
      requirements — simplest). Affects: plan.md Step 1.1, steps.md 1.1/1.3,
      DS12 resolution.
      *Resolved 2026-12-12 (plan.md Steps 1.1/1.3 + steps.md 1.1/1.3 updated):*
      Chose **(b) — drop the CRLF claims; CR-aware trimming is out of scope**
      (CRLF handling appears nowhere in the requirements, and (a) would amend
      design classify rule 4, which this pass keeps read-only). The DS12 CRLF
      resolution is corrected: `"a\r\n\r\n"` classifies `{:ok}` per rule 4
      (second-to-last byte is CR) and strip-all-`\n`-then-append-one leaves it
      unchanged — correctly so, since it already ends in exactly one `\n`. The
      fixture list now pins only plain-LF cases; no CRLF behaviour is promised.
      Design's Trade-offs CRLF note remains stale (read-only this pass),
      superseded by plan Step 1.1.*

- [x] **DS16 — Pin `classify` for all-newlines input and add the fixture.**
      DS12 pins `"\n\n"` → corrected `"\n"` but neither plan Step 1.1's
      fixture list nor any step states its status (`{:needs-trim}` per design
      rule 4 — second-to-last of a length-2 input is `\n`; note the length-1
      guard, `"\n"` alone → `{:ok}`). An implementer following the fixtures
      literally will not test this. Also pin that when the trailing run equals
      the whole file (all newlines), the strip yields zero bytes and the result
      is a single `\n` — no negative-length slice. Affects: plan.md Step 1.1,
      steps.md 1.1/1.3 fixture lists.
      *Resolved 2026-12-12 (plan Step 1.1 + steps.md 1.1/1.3 updated):* all-newlines
      fixtures now carry their statuses explicitly — `"\n\n"` → `{:needs-trim}`,
      corrected `"\n"`; `"\n"` alone → `{:ok}` unchanged (length-1 guard: rule 4's
      second-to-last check is not evaluated); `"a\nb\n\n\n\n"` → `{:needs-trim}`,
      corrected `"a\nb\n"`. Pinned that when the trailing run equals the whole
      file the strip yields zero bytes and the result is a single `\n` (no
      negative-length slice). Note the CRLF fixture removal from DS15 applies:
      only plain-LF fixtures remain.*

### Slice 2

- [x] **DS17 — "No paths to check." misfires on clean default scans
      (blocking).** Steps 2.3 define `run` printing "No paths to check." +
      exit 0 when the factored function returns empty outcomes with
      `:defaults? true`. But per DS9c, compliant/empty/binary files also
      produce no entries — so a normal clean check of existing `src/`+`test/`
      (a fully compliant repo; the common case) prints "No paths to check.",
      contradicting AC2's "exits 0 silently" and misreporting why. The seam as
      specified cannot distinguish "defaults all filtered away" from "scanned,
      nothing offending". Fix: make the factored function return carry
      post-filter path survival (e.g. `{:outcomes [...] :no-paths? bool}` or a
      scanned-count), keyed only when the `fs/exists?` filter emptied the
      defaults — not the parse-level `:defaults?` flag; Step 2.3 keys the
      message off that. Add a Step 2.2 test case: default dirs exist, all files
      compliant → empty outcomes and exit 0 via the normal predicate. Affects:
      plan.md Steps 2.1/2.3, steps.md 2.1–2.3.
      *Resolved 2026-12-12 (plan Steps 2.1/2.3 + steps.md 2.1–2.3 updated):* the
      factored function now returns `{:outcomes [...] :no-paths? bool}`;
      `:no-paths?` is true only when default-path filtering left nothing to
      scan (defaults were requested and every default path failed `fs/exists?`)
      — never when a scan simply found nothing offending. Step 2.3 keys
      "No paths to check." off `:no-paths?`, not off empty outcomes or
      `:defaults?`. Step 2.2 gains the test case: existing default dirs with all
      files compliant → empty outcomes, `:no-paths?` false, exit-0 via the normal
      predicate.*

- [x] **DS18 — Interim bb test invocation has the wrong classpath (blocking
      gate).** Steps 1.3/2.2 and DS14 prescribe `bb --classpath src -e "(require
      ... trailing-newline-test ...)"`, but the test namespace lives under
      `test/`, which is not on the classpath — the require fails. This is the
      only green-check for Steps 1.3/2.2 until 2.4 lands, so the gate is dead
      as written. Correct to `bb --classpath src:test -e ...` in plan Step 1.3,
      steps.md 1.3/2.2, and DS14's note; verify the run-tests form exits
      non-zero on failure (or wrap with an explicit exit). Affects: plan.md
      Step 1.3 (+ Steps 2.2/2.4 references), steps.md 1.3/2.2, DS14.
      *Resolved 2026-12-12 (plan Step 1.3 + steps.md 1.3/2.2, DS14 note updated):*
      interim command corrected to `bb --classpath src:test -e ...` (test namespace
      lives under `test/`). Verified on bb 1.13.231: `clojure.test/run-tests`
      returns a map with `:fail`/`:error`; wrapping in
      `(System/exit (if (or (pos? (:fail r)) (pos? (:error r))) 1 0))` exits
      non-zero on failure — the recorded invocation includes this exit wrapper.*

- [x] **DS19 — Pin walker-hook exception flow: where the per-file try/catch
      lives.** Step 2.1 pins the 2-arg `:visit-file` hook and its required
      return values but not what happens when a file's classify/read/act throws
      inside the hook (the natural implementation point). Whether an escaping
      exception aborts the walk or is delivered elsewhere changes the blast
      radius of one bad file. Pin: catch per file **inside** `:visit-file`,
      record the D7 error outcome, always return `:continue`; state what the
      outer `(try ... catch Exception e)` around the walk then actually covers
      (walker-internal failures only). Add a Step 2.1/2.2 fixture: an
      unreadable file flanked by two violating files — both violators must
      appear in outcomes (proves the scan continues). Affects: plan.md Step
      2.1, steps.md 2.1. (DS13 covered hook arity/returns, not exception flow.)
      *Resolved 2026-12-12 (plan Step 2.1 + steps.md 2.1 updated):* the per-file
      `(try ...)` lives **inside** `:visit-file`: classify/read/act for one file is
      fully caught, a D7 error outcome recorded for it, and the hook always returns
      `:continue` — so one bad file can never abort the walk or poison the others.
      The outer `(try ... catch Exception e)` around the whole `walk-file-tree` call
      covers only walker-internal failures (mid-walk I/O error, hook bugs) and yields
      a single error outcome for the path argument; per-file outcomes are never produced
      there. Step 2.1/2.2 fixture added: an unreadable file flanked by two violating
      files — both violators must appear in outcomes (proves the scan continues).*

- [x] **DS20 — Decide how the D7 read/write-failure test induces failure
      portably.** Steps 2.1/2.2 require a unit test where an unreadable/
      unwritable file yields `{:error? true}`, but no step says how the test
      makes I/O fail portably; chmod-000 fixtures are root-sensitive (CI
      containers) and platform-sensitive. The only concretely implementable D7
      path today is missing-explicit-path (via the `fs/exists?` pre-check,
      already tested in 2.2). Decide one and record it: (a) declare
      permission-based failures untested glue under D6's rationale — the
      `{:error? true}` shape is fully exercised by the missing-path case and
      catch blocks are thin per-file wrappers; or (b) specify a portable,
      mock-free failure trigger with the exact fixture. Affects: plan.md Steps
      2.1/2.2, steps.md 2.1/2.2.
      *Resolved 2026-12-12 (plan Steps 2.1/2.2 + steps.md updated):* chose **(a)** —
      permission-based read/write failures are declared untested glue under D6's
      rationale: the `{:error? true}` outcome shape and its reporting/exit wiring are
      fully exercised by the missing-explicit-path case (already tested in 2.2), and
      per-file catch blocks are thin wrappers verified only to compile and spot-eval.
      No chmod-000 or platform-specific fixtures are mandated; an optional manual
      smoke check may be done locally but no step gate depends on it. Steps.md
      2.1/2.2 wording updated accordingly.*

- [x] **DS21 — Simplify the outcome shape or pin `:action`'s values.** The DS9
      shape `{:path :status :action :error? :message}` expresses error-ness
      three redundant ways (`:error? true`, `:status nil` sentinel, non-nil
      `:message`) while `:action` is never printed (`:repaired`) and `:reported`
      appears nowhere. Two review lenses independently proposed collapsing to a
      single discriminator — e.g. `{:path :status :message}` with
      `:status ∈ {:needs-append :needs-trim :io-error}` — after which reporting
      dispatches on one field and the DS6 predicate is exactly `(seq outcomes)`
      (given DS9c's only-interesting-entries guarantee). This re-shapes, not
      reopens, DS9's decisions. At minimum: drop `:action` (or pin its values),
      state that the exit predicate equals `(some identity outcomes)`, and note
      tests must compare outcomes order-independently (walk order is
      filesystem-dependent — see DS23). Affects: plan.md Step 2.1 (+ Steps
      2.2/2.3 references), steps.md 2.1.

- [x] **DS22 — Fix steps.md 2.3 operation order.** steps.md 2.3 reads "parse →
      if empty outcomes and `:defaults? true` … exit 0 → act → stderr report",
      placing the emptiness check before the factored function's output exists.
      plan.md 2.3 has the correct order (call once, branch on result). Align
      steps.md wording — matters more once DS17 changes what distinguishes the
      empty case. Affects: steps.md 2.3.
      *Resolved 2026-12-12 (steps.md 2.3 updated):* rewritten to plan's order — parse →
      call the Step 2.1 factored function once → branch on its `{:outcomes :no-paths?}`
      result (`:no-paths?` true → "No paths to check." + exit 0; else report each outcome
      and exit via the DS6 predicate). The emptiness/defaults-style pre-check is gone,
      subsumed by DS17's `:no-paths?`.*


- [x] **DS23 — Pin outcome ordering policy.** `walk-file-tree` order is
      filesystem-dependent and precedent `file-lengths` sorts output; the plan
      never says whether outcomes are sorted (e.g. by path) before reporting or
      whether tests may assume any order. Without a pin, Step 2.2's list
      comparisons are flake bait. One sentence in Step 2.1 ("outcomes in walk
      order; reporting and tests must not assume order" — or "sorted by path")
      closes it. Affects: plan.md Steps 2.1/2.2, steps.md 2.1/2.2.
      *Resolved 2026-12-12 (plan Steps 2.1/2.2 + steps.md updated):* **outcomes are
      sorted by `:path`** before being returned from the factored function — deterministic
      output for both reporting and tests, matching the `file-lengths` precedent of
      presenting sorted results. One sentence added to Step 2.1; Step 2.2 list comparisons
      may then assume order.*


- [x] **DS24 — Accept flag-typo-as-missing-path explicitly (one sentence).**
      `--fix=src/foo.clj` is treated as a path per precedent, fails the
      existence pre-check, and silently yields check mode plus an error line
      for a path literally named `--fix=...`. The behaviour is
      precedent-consistent, but Step 2.3 should state it is accepted and pin
      that missing-path errors use a fixed message (DS13 already implies), so
      the implementer makes no further invention. Affects: plan.md Steps
      2.1/2.3, steps.md 2.3.
      *Resolved 2026-12-12 (plan Steps 2.1/2.3 + steps.md 2.3 updated):* one sentence
      added — a typo'd flag such as `--fix=src/foo.clj` is accepted as a path argument per
      precedent, fails the existence pre-check, and yields check mode plus one I/O-error
      line for the literal string; **missing-path errors use the fixed message "no such
      file or directory"** (already implied by DS9b) so the implementer invents nothing.*


- [x] **DS25 — Decide duplicate path arguments.** The same explicit path passed
      twice is walked twice: check mode emits duplicate stderr lines; fix mode
      silently dedupes via `{:ok}` on the second visit (DS9c side effect). Pin
      either "deduplicate path args before walking" or "duplicates accepted,
      repeated reporting allowed". Affects: plan.md Steps 1.2/2.1, steps.md
      1.2/2.1.
      *Resolved 2026-12-12 (plan Steps 1.2/2.1 + steps.md updated):* **duplicates are
      deduplicated** — explicit path arguments keep first-given order but later repeats are
      dropped (`(distinct)` over explicit args only; defaults unaffected). Avoids duplicate
      stderr lines in check mode and the asymmetry with fix mode's silent second-visit
      `{:ok}`. No dedicated test beyond a parse edge case.*


- [x] **DS26 — Justify or delete Step 2.4's test-runner machinery.** The
      `:test` alias (cognitect/test-runner pinned to a git SHA), the
      `babashka/fs` project-dep addition, and the user-level alias-merging
      caveat exist only to run tests whose interim bb one-liner already works.
      The repo has no Clojure test tradition and the plan never argues why
      cognitect/test-runner beats a bb invocation. Either record the explicit
      justification (e.g. project-wide runner future) or make the bb gate
      permanent and delete Step 2.4 + its `:deps` change. Affects: plan.md Step
      2.4 / decision T2, steps.md 2.4.
      *Resolved 2026-12-12 (plan Step 2.4 + T2 justification added):* **kept, with the
      justification recorded** rather than deleted: `clojure -M:test` gives a standard,
      runner-backed suite command for this project's future Clojure work and keeps test
      tooling out of the shipped bb task surface; deleting it would leave every gate
      permanently dependent on an ad-hoc bb one-liner. The justification is now written into
      T2. `babashka/fs` still goes in project `:deps` (Slice 2 code needs it under bb
      regardless). Step 2.4 remains its own commit.*


- [x] **DS27 — Trim duplicated manual verification between Steps 2.1 and 2.3.**
      Both Check lines require temp-dir/scratch-file fix-and-idempotence runs;
      the automated tests (Steps 1.3/2.2) already cover it at the T1 seam. Keep
      one end-to-end smoke run in Step 2.3 (exercises untested `run` glue) and
      reduce Step 2.1's check to "compiles + spot-eval". Affects: plan.md Steps
      2.1/2.3 Check lines, steps.md 2.1/2.3.
      *Resolved 2026-12-12 (plan Steps 2.1/2.3 + steps.md updated):* Step 2.1's Check
      reduced to "namespace compiles; spot-evaluate the factored function on a scratch
      directory"; the single end-to-end smoke run (both modes on a scratch file, fix-mode
      idempotence) stays in Step 2.3, where it exercises `run` glue that no automated test
      covers. Fix-and-idempotence verification at the walk+act layer lives only in Steps
      1.3/2.2's automated tests.*


## Implementation notes for later steps

- T1's outcome function should return per-file structured data (path, status,
  action taken) so check-mode reporting, fix-mode reporting, exit-code policy
  (DS1), and I/O-error cases (DS2) all derive from one shape — avoids a second
  parallel result path if DS1/DS2 change decisions.
- Step 2.4 (`deps.edn` `:test` alias, T2) touches a shared project file; keep
  it as its own commit so the task's core namespace remains revertable
  independently of test tooling changes.
- When implementing D7 error entries in Step 2.1, catch I/O exceptions around
  read and write separately per file — a failed read must still yield an
  outcome (so check mode reports it) without attempting the fix-mode write.