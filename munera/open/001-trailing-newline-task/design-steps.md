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