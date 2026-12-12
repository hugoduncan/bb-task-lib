# Plan — Task 001: `:trailing-newline` bb task

## Implementation strategy

Two vertical slices in dependency order. Each slice ends with green tests and a
commit; neither leaves the repo broken.

- **Slice 1 — pure logic**: the `hugoduncan.bb-task-lib.trailing-newline`
  namespace with `classify`, `corrected-bytes`, `parse-opts`, plus their unit
  test cluster. This slice delivers AC1–AC5 as testable evidence (design D6).
- **Slice 2 — wiring**: file discovery and mode behaviour (`run`) in the same
  namespace, the `bb.edn` registration, and the temp-dir integration tests for
  AC6/AC7 (design D6 keeps these at the walk+classify layer, not `run`).

Verification throughout: run the test cluster with
`clojure -M:test`-style invocation or via bb — see Decisions; lint and format
after each slice.

## Steps

### Step 1.1 — Scaffold namespace with pure classification/repair functions

Prerequisites: none.

Create `src/hugoduncan/bb_task_lib/trailing_newline.clj` (namespace alias
`trailing-newline`, matching the task name convention in `bb.edn`) containing:

- `(classify bytes) -> status` — total function, rules in design order:
  empty → binary (NUL probe, first 8192 bytes) → needs-append → needs-trim/ok.
  Implements **D2** (single classify as domain model), **R4** (rule 1),
  **R5/D3** (rule 2), **R1** (rule 3), **R2/R3** (rule 4).
- `(corrected-bytes bytes) -> bytes` — append one `\n` for `:needs-append`;
  slice to exactly one trailing newline for `:needs-trim`; identity otherwise.
  Implements design "Repair" section; idempotence by construction.
- Raw-byte reading helper is *not* in this step (belongs to Slice 2's I/O);
  functions accept `[B` directly, keeping them pure per the design.

Namespace alias decision: **`:as trailing-newline`** — consistent with
existing tasks (`file-lengths`, `clj-kondo`) which alias by task name.

Edge cases requiring unit tests (design Tests → pure-function cluster):
- empty bytes → `{:empty}`, corrected = unchanged
- `"a\nb"` (no final newline) → `{:needs-append}`, corrected appends one `\n`
  (AC1)
- `"a\nb\n"` → `{:ok}`, corrected byte-identical (AC2)
- `"a\nb\n\n"` and `"a\nb\n\n\n\n"` → `{:needs-trim}`, corrected = `"a\nb\n"`
  (AC3)
- bytes containing NUL → `{:binary}`; NUL beyond first 8192 bytes is *not*
  binary (D3 boundary); empty file containing no newline stays `{:empty}` not
  `{:needs-append}` (R4 precedence)

Acceptance tests unblocked: AC1–AC5 (as pure-function evidence).

### Step 1.2 — CLI option parsing

Prerequisites: none (can land with or before 1.1, but keep in same slice/commit
for coherence).

Private `parse-opts` loop over args → `{:fix boolean? :paths [...]}`, idiom
identical to `cljfmt/parse-opts`; unknown `-` flags treated as paths (precedent
consistency). Defaults: `fix=false` (check mode, R7/A2), paths `["src" "test"]`
(R6). Implements **A2**, **R6** defaults half, **R7**.

Edge cases requiring unit tests:
- no args → check mode, default paths
- `--fix` alone → fix mode, default paths
- mixed `--fix src a/b.clj` → fix mode, explicit paths replace defaults
- unknown `-x` flag treated as path (precedent behaviour)

### Step 1.3 — Unit test cluster for the pure functions

Prerequisites: 1.1, 1.2.

Create `test/hugoduncan/bb_task_lib/trailing_newline_test.clj` (`clojure.test`,
BDD-style per project standards; private vars via `#'`). Table-driven over the
byte fixtures listed in Steps 1.1/1.2. Verify: all tests pass before commit.

### Step 2.1 — File discovery, read/write helpers, and mode logic

Prerequisites: Slice 1 committed.

Extend the namespace with the I/O layer confined here (design "File
discovery"/"Reporting"):

- `default-paths` → `(filterv #(fs/exists? %))` over `["src" "test"]`
  (P2 pattern; R6 second half).
- Walk: `babashka.fs/walk-files`, keep `fs/regular-file?` (D4 — no external
  `find`).
- Read whole file as `[B]`; classify; act:
  - check mode: collect offending `(path, reason)` pairs
  - fix mode: for actionable statuses write `corrected-bytes`; compliant/empty/
    binary files never opened for writing (design guarantee)
- Per-file outcome entries `{:path :status :action :error?}` (design "Outcome
  data shape"): one shape drives check reporting, fix reporting, exit policy,
  and I/O-error handling.
- I/O-error handling (**D7**): read/write failures produce an outcome entry
  with `:error? true` — reported to stderr by `run` like an offender; no
  exception escapes the factored function.
- Exit-code policy: exit 1 iff any offending file or I/O error at scan time
  (both modes; **D5/D7**); `System/exit` per P3.

Edge cases requiring unit tests (via a `check-paths`/`act-on-files` function
that returns outcome data, factored so it does not call `System/exit` — D6):
- temp dir with mixed fixtures: violating file fixed to exactly one `\n`;
  compliant file byte-identical after fix pass; double-run of fix is
  idempotent (no re-write); binary file untouched and unreported; unreadable
  or unwritable file yields `{:error? true}` outcome and non-zero exit signal
  data (D7).

Acceptance tests unblocked: AC1–AC5 end-to-end at the walk+classify+act layer,
plus D5 exit-condition data.

### Step 2.2 — Integration test cluster (temp-dir) for AC6/AC7

Prerequisites: 2.1.

Tests using `fs/create-temp-dir` fixtures covering:
- missing default dirs are silently filtered; only existing dirs scanned
  (AC6, R6)
- default mode without `--fix` reports violators and signals failure via
  outcome data (AC7, R7)
- binary and empty files absent from outcomes in both modes (AC4/AC5 wiring)

### Step 2.3 — `run` entry and `bb.edn` registration

Prerequisites: 2.1, 2.2.

Add thin `run` glue: parse opts → walk → classify/act → report offending files
and I/O errors to stderr with the message formats defined here and in the design
(R9, P3, D7) → `System/exit`. The three report line formats are (design-steps
DS4 — recorded here because design.md is not edited at plan-review time; the
design "Reporting" section carries only the first two):

```
trailing-newline: missing final newline     <path>
trailing-newline: surplus trailing newlines <path>
trailing-newline: I/O error                 <path>  <exception message>
```

The I/O-error line is produced for outcome entries with `:error? true` (D7);
the exception message comes from the caught exception (`(ex-message e)`). Register in `bb.edn` mirroring the `file-lengths` shape
(`:doc`, `:requires`, `:task`) — R10/P1. Note: requirements' Task-shape clause
originally said `:files`; corrected to `:requires` per actual precedent keys
(design-steps DS3). Doc one-liner: "Check or fix missing/surplus trailing
newlines (defaults to check on src/ + test/)".

Verification: manual smoke runs of both modes against a scratch file;
`bb trailing-newline --fix` idempotence; lint (`bb clj-kondo`) and format
(`bb cljfmt`) clean.

### Step 2.4 — `:test` alias in `deps.edn` (T2)

Prerequisites: none strictly (can land before or after the Slice 2 code steps);
kept as its own commit per design-steps implementation notes since it touches a
shared project file.

Add a minimal `:test` alias to `deps.edn`: `{:extra-paths ["test"] :extra-deps
{org.clojure/clojure "..."}}` (exact clojure version aligned with existing
dependencies in `:paths`/`:deps`). This is the same change described under
decision **T2** and referenced by steps.md 2.4; no other files are touched.

Acceptance tests unblocked: none directly — it makes Steps 1.3/2.2's test files
runnable as a suite from a single command (`clojure -M:test`).

Verification: `clojure -M:test` runs the suite and exits successfully (once
Slice 1/2 test files exist).

## Decisions affecting requirements or later implementation

### Inherited project decisions (no new commitment needed)

- **P1** task shape / manifest registration (R10).
- **P2** default-path filtering with `fs/exists?` (memory: filter-default-paths).
- **P3** gate-task conventions: stderr report, `System/exit`.
- Design decisions **D1–D6** are inherited by the plan as-is.

### New task-execution decisions

- **T1 — Factored outcome function instead of testing `run`**: Slice 2 exposes
  a testable function (paths+opts → outcomes) that `run` wraps with reporting
  and `System/exit`. This sharpens D6 into a concrete seam: the same walk/act
  code is tested; only unreproducible glue (exit, stderr) stays untested,
  matching precedent. Alternative — capturing `System/exit` via security
  manager or subclassing — adds machinery with no behavioural gain.
- **T2 — Test invocation**: no test task exists in this repo. Plan uses
  `clojure -M:test` after adding a minimal `:test` alias to `deps.edn`
  (extra-paths `["test"]` + `org.clojure/clojure` dependency). This is the
  smallest change that makes the design's test file runnable; an alternative
  would be a bb task, but a deps alias keeps test tooling out of the shipped
  task surface. Flagged in open questions below — the design called this
  non-blocking.

## Simplicity review notes (plan self-review)

- No new abstractions beyond the design's two pure functions plus one seam for
  testability (T1); no polymorphism, no config layer, no shared parser
  extraction (explicitly out of scope per requirements).
- Byte arrays retained throughout (D1); no string round-trip anywhere.