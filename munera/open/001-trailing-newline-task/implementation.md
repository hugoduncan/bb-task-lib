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
- Plan-review follow-ups DS4/DS5 resolved 2026-12-12:
  - DS4: the I/O-error stderr format is now specified in plan Step 2.3 (design.md
    was read-only for this pass): `trailing-newline: I/O error   <path>  <exception
    message>` using `(ex-message e)`, emitted for outcome entries with
    `:error? true`. Step 2.1 needs no reporting change — it only produces the
    outcome data; formatting lives solely in `run` (Step 2.3).
  - DS5: plan.md Slice 2 gained a Step 2.4 section matching steps.md 2.4; the
    two files now agree on the step set 1.1–1.3, 2.1–2.4.