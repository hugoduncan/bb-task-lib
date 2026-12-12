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
      invocation in plan Step 2.4. Note: user-level `~/.clojure/deps.edn`
      already defines a bare `:test` alias (`{:extra-paths ["test"]}`); a
      project-level alias of the same name wins via normal alias merging, but
      the project alias must declare `:main-opts`/`:extra-deps` itself. Also
      verified: `clojure -M:test` on this repo currently has no `babashka.fs`
      on the classpath (project deps.edn `:deps {}`), so Step 2.4's alias must
      add `org.clojure/clojure` **and** the task namespace's runtime deps
      (`babashka/fs`) to run tests that require them.*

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