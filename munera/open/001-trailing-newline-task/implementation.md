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
    two files now agree on the step set 1.1–1.3, 2.1–2.4.- Plan-review follow-ups DS6–DS8 resolved 2026-12-12 (plan.md + steps.md updated;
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
