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
- `(corrected-bytes bytes) -> bytes` — **strip the entire trailing run of `\n`
  bytes, then append exactly one `\n`**; identity otherwise (design-steps DS12;
  corrected per DS15: this is **not** CR-aware and makes no CRLF promise — for
  `"a\r\n\r\n"` the file already ends in exactly one `\n`, classifies `{:ok}`,
  and is returned unchanged, which is correct). Implements design "Repair"
  section; idempotence by construction. The design's Trade-offs note claiming
  `"a\r\n\r\n"` → `"a\r\n"` is stale/superseded by this step.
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
  binary (D3 boundary — DS12 pin: window is indices **0–8191 inclusive**, so a
  NUL at index 8191 is binary, one first appearing at index 8192 is not);
  empty file containing no newline stays `{:empty}` not `{:needs-append}` (R4
  precedence)
- all-newlines inputs (DS16 — statuses pinned): `"\n\n"` → `{:needs-trim}`,
  corrected `"\n"` (trailing run equals the whole file: strip yields zero bytes,
  result is a single `\n` — no negative-length slice); `"\n"` alone → `{:ok}`,
  unchanged (length-1 guard: rule 4's second-to-last check not evaluated);
  `"a\nb\n\n\n\n"` → `{:needs-trim}`, corrected `"a\nb\n"`

Acceptance tests unblocked: AC1–AC5 (as pure-function evidence).

### Step 1.2 — CLI option parsing

Prerequisites: none (can land with or before 1.1, but keep in same slice/commit
for coherence).

Private `parse-opts` loop over args → `{:fix boolean? :paths [...] :defaults?
boolean?}`, idiom identical to `cljfmt/parse-opts`; unknown `-` flags treated as
paths (precedent consistency). Defaults: `fix=false` (check mode, R7/A2), paths
`["src" "test"]` with `defaults?=true` (R6); any explicit path argument sets
`:paths` to just those args and `:defaults? false`. Explicit path arguments are
**deduplicated, first-given order preserved** (`(distinct)` over explicit args;
defaults unaffected — DS25: avoids duplicate stderr lines in check mode and the
asymmetry with fix mode's second-visit `{:ok}`). **`parse-opts` never filters** —
the `fs/exists?` filtering of default paths lives in Step 2.1's factored
function, which uses `:defaults?` to decide whether missing paths are an error
or filtered (DS13). Implements **A2**, **R6** defaults half, **R7**.

Edge cases requiring unit tests:
- no args → check mode, default paths, `:defaults? true`
- `--fix` alone → fix mode, default paths, `:defaults? true`
- mixed `--fix src a/b.clj` → fix mode, explicit paths replace defaults,
  `:defaults? false`
- unknown `-x` flag treated as path (precedent behaviour)
- duplicate explicit paths (`src src`) → one entry, order preserved (DS25)

### Step 1.3 — Unit test cluster for the pure functions

Prerequisites: 1.1, 1.2.

Create `test/hugoduncan/bb_task_lib/trailing_newline_test.clj` (`clojure.test`,
BDD-style per project standards; private vars via `#'`). Table-driven over the
byte fixtures listed in Steps 1.1/1.2. Verify: all tests pass before commit.

Interim test invocation (DS14 — `deps.edn` Step 2.4 has not landed yet;
`clojure -M:test` is not available): run under bb directly (`clojure.test` and
`babashka.fs` are both bb builtins, verified on bb 1.13.231). **Classpath must
include `test`** (DS18 — the test namespace lives there) and the exit wrapper
makes the gate fail non-zero on test failures:

```
bb --classpath src:test -e "(require (quote [hugoduncan.bb-task-lib.trailing-newline-test :as t])) (let [r (#'t/run-tests)] (System/exit (if (or (pos? (:fail r)) (pos? (:error r))) 1 0)))"
```

### Step 2.1 — File discovery, read/write helpers, and mode logic

Prerequisites: Slice 1 committed.

Extend the namespace with the I/O layer confined here (design "File
discovery"/"Reporting"):

This step is the **sole authority for walker mechanics and the exit predicate**,
superseding the design's stale text (`walk-files`, self-contradictory "Exit
codes" paragraph — design-steps DS11).

- `default-paths` → `(filterv #(fs/exists? %))` over `["src" "test"]`, applied
  **only when `:defaults? true`** (P2 pattern; R6 second half; DS13 — explicit
  paths are never filtered, so a missing explicit path becomes an error outcome
  below). The factored function returns **`{:outcomes [...] :no-paths? bool}`**
  (DS17): `:no-paths?` is true **only when defaults were requested and every
  default path failed the `fs/exists?` filter** — never when a scan simply found
  nothing offending; printing "No paths to check." and exiting 0 keys off
  `:no-paths?` in `run` (`file-lengths` precedent, DS7/DS13/DS17).
- Walk: `babashka.fs/walk-file-tree` per path argument with **`:follow-links
  true`** (so symlinked directories are descended, not silently dropped — DS13;
  [amended by 13.3 — re-verified in this environment the flag never achieves
  dir-symlink descent; retained as harmless, see implementation.md])
  and a 2-arg `:visit-file` hook collecting files where `(fs/regular-file? f)`
  is true. Verified on bb 1.13.231: the visitor keys are `:pre-visit-dir`,
  `:post-visit-dir`, `:visit-file`, `:visit-file-failed`; **every hook takes two
  args** (`[file attrs]`) and must return `:continue`/`:skip-subtree`/
  `:skip-siblings`/`:terminate`. A regular file passed as the path argument is
  itself delivered to `:visit-file` (no special case). Do not seq the return
  value; always pass an options map with hooks.
- Missing-path mechanism (**DS13**): explicit per-argument `(fs/exists? p)`
  check *before* walking — a missing path yields one D7 error outcome with the
  fixed message **"no such file or directory"** (DS24 — also covers typo'd flags
  like `--fix=src/foo.clj`, which are accepted as literal paths per precedent),
  without depending on walker failure hooks (bb sci's handling of exceptions
  thrown inside hooks is not contractually stable). No `:visit-file-failed` hook
  is used. **Per-file exception flow (DS19):** each file's classify/read/act runs
  inside a `(try ...)` *within* `:visit-file` — an exception yields one D7 error
  outcome for that file and the hook always returns `:continue`, so one bad file
  can never abort the walk. The outer `(try ... catch Exception e)` around the
  whole `walk-file-tree` call covers only walker-internal failures (mid-walk I/O
  error, hook bugs) and yields a single error outcome for the path argument; per-file
  outcomes are never produced there.
- Read whole file as `[B]`; classify; act:
  - check mode: record offending files as outcomes
  - fix mode: for actionable statuses write `corrected-bytes`; compliant/empty/
    binary files never opened for writing (design guarantee)
- Per-file outcome entries **`{:path :status :error? :message}`** (DS9 reshaped
  per DS21 — `:action` dropped; the design "Outcome data shape" predates this):
  one shape drives check reporting, fix reporting, exit policy, and I/O-error
  handling. Semantics pinned once here:
  - `:status ∈ {:needs-append :needs-trim nil}` — the **pre-repair**
    classification; a repaired file keeps its pre-repair status (nil only on
    error entries). DS9a's `:action :repaired` field is dropped (`:repaired` was
    report-only per DS10 and the exit predicate never reads it).
  - Error/walk-failure entries carry `:status nil`, `:error? true`, and a
    **`:message`** string (from `(ex-message e)` where an exception exists, else
    the fixed "no such file or directory"); `:message` is non-nil exactly when
    `:error? true`, nil on all other entries (DS9b).
  - **Only interesting entries appear**: statuses `:needs-append`, `:needs-trim`
    (check mode) or repaired files' pre-repair status (fix mode), plus error
    entries. `{:ok}`, `{:empty}`, `{:binary}` files produce **no** entry —
    reporting and tests consume the list directly, no filtering side (DS9c). A
    failed write after successful classify keeps the pre-repair status with
    `:error? true` and prints one I/O-error line, not two (DS10).
  - **Outcomes are sorted by `:path`** before being returned from the factored
    function (DS23 — deterministic reporting and tests; matches `file-lengths`
    presenting sorted results). Tests may assume order.
- I/O-error handling (**D7**): read/write failures produce an outcome entry as
  above — reported to stderr by `run` like an offender; no exception escapes
  the factored function. Catch read and write separately per file: a failed
  read must not attempt the fix-mode write (implementation notes).
- Exit-code policy (**DS6**, single definition — Steps 2.1–2.3 share it):
  **check mode** exits 1 iff `(some identity outcomes)` (given DS9c's
  only-interesting-entries guarantee, any entry is an offender); **fix mode**
  exits non-zero only when some entry has `:error? true` — a *repaired* file
  does not cause failure (D5 as revised per cljfmt precedent: fix exits 0 on
  successful repair; non-zero reserved for problems with the fix itself, D7).
  `System/exit` per P3.

Edge cases requiring unit tests (via a factored function that returns the
`{:outcomes :no-paths?}` map and does not call `System/exit` — D6):
- temp dir with mixed fixtures: violating file fixed to exactly one `\n`;
  compliant file byte-identical after fix pass; double-run of fix is
  idempotent (no re-write); binary file untouched and unreported; an unreadable
  or unwritable file yields `{:error? true}` outcome data — **note (DS20):**
  permission-based failures are declared untested glue under D6's rationale
  (the `{:error? true}` shape is fully exercised by the missing-path case in
  Step 2.2; catch blocks are thin per-file wrappers verified to compile and
  spot-eval only); no chmod-000 or platform-specific fixtures are mandated.

Acceptance tests unblocked: AC1–AC5 end-to-end at the walk+classify+act layer,
plus D5 exit-condition data (check fails on offenders; fix succeeds after
repair; fix fails only on I/O-error entries).

### Step 2.2 — Integration test cluster (temp-dir) for AC6/AC7

Prerequisites: 2.1.

Tests using `fs/create-temp-dir` fixtures covering:
- missing default dirs are silently filtered; only existing dirs scanned
  (AC6, R6); **all** default paths missing → empty outcome list, `:no-paths?`
  true, and a not-offending signal (exit-0 data) (DS7/DS17)
- **clean-scan case (DS17):** default dirs exist but every file compliant →
  empty outcomes, `:no-paths?` **false**, exit 0 via the normal DS6 predicate —
  no "No paths to check." message path
- an explicit path argument that does not exist yields one `{:error? true}`
  outcome and is treated as offending by the DS6 exit predicate (DS7/D7)
- default mode without `--fix` reports violators and signals failure via
  outcome data (AC7, R7); fix-mode run that repairs files yields **exit-0
  data** — no entry has `:error? true`, even though repaired files appear in
  outcomes for reporting (D5 as revised per cljfmt precedent)
- binary and empty files absent from outcomes in both modes (AC4/AC5 wiring)
  — also assert `:ok` files produce no entry (DS9c)
- **scan continues past a bad file (DS19):** an unreadable file flanked by two
  violating files → both violators appear in outcomes. If inducing a portable
  read failure is impractical, cover with the missing-path case plus a spot-eval
  of the in-hook catch (DS20's untested-glue ruling applies to permission-based
  triggers)
- outcome lists are compared as sorted-by-`:path` sequences (DS23)

Interim test invocation: same bb one-liner as Step 1.3 until Step 2.4 lands
(DS14).

### Step 2.3 — `run` entry and `bb.edn` registration

Prerequisites: 2.1, 2.2.

Add thin `run` glue, in this order (DS22): parse opts → **call** the Step 2.1
factored function once → branch on its result map: if `:no-paths?` is true, print
"No paths to check." and exit 0; otherwise report every outcome to stderr with
the three line formats defined below, then `System/exit` using the single DS6 exit
predicate defined in Step 2.1 (check: `(some identity outcomes)`; fix:
`(some #(true? (:error? %)) outcomes)` — per D5 as revised/DS9c). A typo'd flag such as `--fix=src/foo.clj` is accepted as a literal
path (check mode plus one I/O-error line for the string; fixed message — DS24).
Because outcomes carry only interesting entries (DS9c), reporting is a straight
map over the outcome list — one line per entry, no filtering — and **fix mode
reuses the check-mode offender wordings verbatim** for repaired files (DS10):

```
trailing-newline: missing final newline     <path>
trailing-newline: surplus trailing newlines <path>
trailing-newline: I/O error                 <path>  <message>
```

The first two lines are selected by `:status`; the I/O-error line by
`:error? true` (D7), printing the outcome's **`:message`** field (populated at
catch time from `(ex-message e)`, or a fixed message — DS9b); no re-catching at
report time. Register in `bb.edn` mirroring the `file-lengths` shape
(`:doc`, `:requires`, `:task`) — R10/P1. Note: requirements' Task-shape clause
originally said `:files`; corrected to `:requires` per actual precedent keys
(design-steps DS3). Doc one-liner: "Check or fix missing/surplus trailing
newlines (defaults to check on src/ + test/)".

Verification (DS27 — the only end-to-end manual run in the plan; Step 2.1's
check is compile + spot-eval only): smoke runs of both modes against a scratch
file; `bb trailing-newline --fix` idempotence; lint (`bb clj-kondo`) and format
(`bb cljfmt`) clean.

### Step 2.4 — `:test` alias in `deps.edn` (T2)

Prerequisites: none strictly — Steps 1.3/2.2 use the interim bb invocation
(Steps 1.3/2.2, DS14), so this alias is not a gate for earlier steps; kept as
its own commit since it touches a shared project file.

Add a `:test` alias to `deps.edn` that is **actually runnable** (DS8 — an
alias with only `:extra-paths`/`:extra-deps` executes nothing):

```edn
:test {:extra-paths ["test"]
       :extra-deps {io.github.cognitect-labs/test-runner
                    {:git/tag "v0.5.1" :git/sha "dfb30dd"}}
       :main-opts ["-m" "cognitect.test-runner"]}
```

This supersedes the earlier T2 sketch (`:extra-paths` + `org.clojure/clojure`
only): the runner is what makes `clojure -M:test` do anything. Dependency
placement (**DS14 — single choice**): add **`babashka/fs {:mvn/version
"0.5.34"}` to project `:deps`** (not the alias's `:extra-deps`) — Slice 2 code
requires it under bb regardless, so the project-level declaration is the one
home; verified this repo's plain classpath currently has no `babashka.fs`.
Caveat: the user-level `~/.clojure/deps.edn` defines a bare `:test` alias;
project-level alias merging wins, but the project alias must carry its own
`:main-opts` (it does).

Acceptance tests unblocked: none directly — it makes Steps 1.3/2.2's test files
runnable as a suite from a single command (`clojure -M:test`).

Verification: `clojure -M:test` exits successfully and reports the full test
counts (once Slice 1/2 test files exist); exit code is non-zero when any test
fails (cognitect/test-runner property).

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
- **T2 — Test invocation** (revised per DS8): no test task exists in this
  repo. Plan uses `clojure -M:test` after adding a `:test` alias to `deps.edn`
  with `:extra-paths ["test"]`, the cognitect test-runner dependency (`io.github.cognitect-labs/test-runner`, per Step 2.4's corrected coordinates), and
  `:main-opts ["-m" "cognitect.test-runner"]` (a bare extra-paths/extra-deps
  alias runs nothing — verified). An alternative would be a bb task, but a deps
  alias keeps test tooling out of the shipped task surface. Steps 1.3/2.2 use
  an interim bb one-liner (DS14, corrected per DS18) until this lands;
  `babashka/fs` goes in project `:deps`, not the alias (DS14). The design's open
  question on test invocation is now settled by Step 2.4. **Justification for
  keeping this machinery (DS26):** `clojure -M:test` gives a standard,
  runner-backed suite command for this project's future Clojure work; deleting
  the alias would leave every gate permanently dependent on an ad-hoc bb
  one-liner. The repo has no Clojure test tradition yet, which is precisely why
  establishing the conventional alias now (as its own revertable commit) beats
  codifying the one-liner.

## Simplicity review notes (plan self-review)

- No new abstractions beyond the design's two pure functions plus one seam for
  testability (T1); no polymorphism, no config layer, no shared parser
  extraction (explicitly out of scope per requirements).
- Byte arrays retained throughout (D1); no string round-trip anywhere.