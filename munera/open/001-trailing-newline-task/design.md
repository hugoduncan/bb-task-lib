# Design — Task 001: `:trailing-newline` bb task

## Chosen approach

One new namespace, `hugoduncan.bb-task-lib.trailing-newline`, following the
established gate-task shape (`file-lengths`, `cljfmt`): a private
`parse-opts` loop over `*command-line-args*`, pure logic functions that operate
on byte arrays, and a thin `run` entry that walks files, classifies them, acts,
reports to stderr, and exits non-zero when check mode finds offenders.

The core of the design is a **pure classification/repair function on file
bytes**, with all I/O (walking, reading, writing) confined to `run`. This makes
every acceptance criterion except AC6/AC7 testable without touching the real
filesystem, and keeps computation and flow control separate per AGENTS.md.

## Data representation: byte arrays, not strings

All logic works on `[B` (byte arrays) obtained via `babashka.fs`/`java.io`
raw-byte reads. Rationale:

- The requirement is stated in terms of **bytes** ("last byte", "trailing
  bytes", "NUL byte") — strings would introduce an encoding layer that the
  requirements do not ask for and that CRLF/latin-1/UTF-8 sources make risky.
- Byte-exact output: fix mode must leave compliant files byte-identical
  (AC2); no decode/re-encode round trip can threaten that invariant.
- Simplicity: one representation, no charset detection. Trade-off: error
  messages show paths, not content, which is all the report needs.

Memory profile: files are read whole (`slurp` into byte array). The task's own
criticality assessment calls this acceptable; pathological multi-GB sources
are out of scope for a repo lint gate. If speed/memory ever matter, `classify`
could inspect only the tail chunk + first 8 KiB; that optimisation is
deliberately not designed now (see Trade-offs).

## Core abstraction: `classify`

```clojure
;; status ∈ {:empty} | {:ok} | {:needs-append} | {:needs-trim} | {:binary}
(classify bytes) -> status
```

Rules, in order:

1. `count(bytes) == 0` → `{:empty}` (R4/AC4: never touched, never reported).
2. contains a NUL byte in the **first 8192 bytes** → `{:binary}`
   (git's heuristic; R5/AC5/decided C7 — heuristic is a design choice, the
   bounded window keeps the check cheap for large binaries). Since files are
   read whole up front, the probe is simply a NUL-byte search confined to the
   first 8192 bytes.
3. last byte ≠ `\n` → `{:needs-append}` (R1/AC1).
4. last byte == `\n` and second-to-last == `\n` → `{:needs-trim}`
   (R3/AC3); otherwise `{:ok}` (R2/AC2).

This total function is the single source of truth for check mode's report,
fix mode's repair decision, and the tests. One rule cluster, one test cluster
(per AGENTS.md small-change shape).

## Repair: `corrected-bytes`

Pure function `(bytes) -> bytes`:

- `{:needs-append}` → `conj` a single `\n`.
- `{:needs-trim}` → strip the entire trailing run of `\n` bytes, then append
  exactly one `\n` (pinned in plan.md Step 1.1, DS12/DS15).
- otherwise unchanged.

Fix mode writes `corrected-bytes` only when classification ≠ `{:ok}` and the
status is actionable; compliant, empty, and binary files are never opened for
writing. This guarantees idempotence (fix∘fix = fix) by construction: after one
fix pass the byte string ends in exactly one `\n` and classifies as `{:ok}`.

## File discovery

Walk each path argument with `babashka.fs/walk-file-tree` and a two-arg
`:visit-file` hook, keeping regular files (`fs/regular-file?`). No external
`find` (unlike `file-lengths`), because R8 forbids shell/tooling dependency;
`walk-file-tree` is pure Babashka. Exact visitor mechanics, per-argument
existence checks, and per-file exception flow are pinned in plan.md Step 2.1
(the sole authority for walker mechanics). Symlinks:
regular-file filtering excludes special files, and the walk follows links per
plan.md Step 2.1 (`:follow-links true`); following file symlinks is not
required by any requirement — treat them as ordinary files (read/write through the path),
which matches `tail -c1` reference idiom behaviour. Trade-off accepted: a
symlinked target outside the tree may be rewritten in fix mode; acceptable for
low-criticality dev tooling with git recovery.

Default paths `["src" "test"]`, filtered with `(filterv #(fs/exists? %))` —
the established pattern (memory: `filter-default-paths.md`; R6/AC6); explicit
path arguments are never filtered and a missing explicit path becomes an error
outcome (plan.md Steps 1.2/2.1). All default paths missing → print "No paths to
check.", exit 0 (matches `file-lengths`/`cljfmt`).

## CLI and modes

- Args: `[--fix] [paths...]`, parsed by a private loop identical in idiom to
  `cljfmt/parse-opts` — `--fix` sets a boolean; anything else is a path.
  Unknown flags starting with `-` are treated as paths (same as precedent
  tasks) rather than adding new validation semantics (project consistency).
- Default mode: check (R7/AC7, decided A2). Check mode never writes.
  - Exit codes: **check mode** exits 1 iff the outcome list contains an
    offender; **fix mode** exits 0 on successful repair and non-zero only for
    problems with the fix itself (I/O-error entries) — matching the cljfmt
    precedent, which always exits 0 after fixing (D5). Compliant/no-op runs
    exit 0. Exit is via `System/exit` like all precedent tasks.

## Reporting

Check mode prints one line per offending file to **stderr** (precedent:
`file-lengths`; C3 makes the stream a choice):

```
trailing-newline: missing final newline   <path>
trailing-newline: surplus trailing newlines  <path>
```

Fix mode prints what it changed, same stream. R9/AC7 satisfied by
non-zero exit + user-visible report; binary and empty files never appear
(R4/R5).

## Ownership of requirements

| Requirement(s) | Covered by |
|---|---|
| R1, AC1 | `classify` rule 3, `corrected-bytes` append case, run wiring |
| R2, AC2 | `classify` rule 4 (`:ok`) — read-only in both modes |
| R3, AC3 | `classify` rule 2nd-to-last check; trim slice |
| R4, AC4 | `classify` rule 1 — empty short-circuits everything |
| R5, AC5 | NUL-probe heuristic (first 8 KiB) → `{:binary}`, skipped |
| R6, AC6 | default paths + `fs/exists?` filter + walk-file-tree |
| R7, AC7 | `--fix` flag; check is the nil-default branch |
| R8 | Babashka-only: byte I/O via JVM/bb builtins, `babashka.fs`, no proc/shell |
| R9, AC(AC1/3 reporting) | stderr report + `System/exit 1` |
| R10 | `bb.edn` entry mirroring `file-lengths` shape: `:doc`, `:requires`, `:task` |

Nothing in the design is uncovered; no requirement lacks a mechanism.

## Tests

Tests live in `test/hugoduncan/bb_task_lib/trailing_newline_test.clj`
(`clojure.test`), per project standards (BDD-style, state-based, no mocks):

- **Pure-function cluster**: table-driven tests of `classify` and
  `corrected-bytes` over byte fixtures covering AC1–AC5 (empty, append, ok,
  double/triple+ newline, NUL-containing bytes). These are the primary
  acceptance evidence.
- **Integration cluster**: AC6/AC7 via a temp directory
  (`babashka.fs/create-temp-dir`) containing representative files; exercise the
  same code path `run` uses (walk + classify + act), asserting file bytes and
  outcome lists — not by invoking `System/exit`. `run` itself remains thin,
  untested glue consistent with precedent tasks.

Private vars are tested via the `#'` idiom (project standard).

## Outcome data shape (T1 seam)

The Slice 2 factored function (paths + opts → outcome data) returns per-file
entries: `{:path :status :error? :message}` where `:status` ∈ `{:needs-append
:needs-trim nil}` is the **pre-repair** classification (nil on error entries),
`:error? true` entries carry a `:message` string, and only interesting entries
appear — `{:ok}`, `{:empty}`, `{:binary}` files produce no entry. This shape
supersedes the earlier sketch with an `:action` field (dropped per DS21).
Check-mode reporting, fix-mode reporting, the exit-code policy, and I/O-error
handling all derive from this one shape. Full semantics pinned in plan.md
Step 2.1 (DS9c).

## Decisions

### Project-wide decisions (inherited from project decisions / precedents)

- **P1 — Task shape**: `bb.edn` map entry `{doc, requires, task}`; namespace in
  `src/hugoduncan/bb_task_lib/`; pure-function module with `run` entry
  (R10, project manifest convention).
- **P2 — Default-path handling**: default `["src" "test"]`, `fs/exists?`
  filter, exit 0 with message when nothing remains (established pattern,
  memory + R6).
- **P3 — Gate-task I/O conventions**: `System/exit`, offending files on stderr
  (`file-lengths` precedent; C3 permits the choice).

### Task decisions (new)

- **D1 — Byte-array representation over strings** (see rationale above):
  byte-exact idempotence, no encoding obligations, matches requirement
  language. Rejected alternative: `slurp` to string with explicit UTF-8; adds
  failure modes for zero benefit.
- **D2 — Single total `classify` function as the domain model** over scattered
  predicates in the walker: one rule cluster, directly testable, forces
  check/fix to agree by construction.
- **D3 — Binary heuristic = NUL byte within first 8 KiB** (git's approach).
  Alternatives considered: try-decode-as-UTF-8 (rejects valid latin-1 sources
  unnecessarily), full-file scan (wasted work on large binaries),
  extension allowlist (violates project-neutral, no embedded knowledge).
- **D4 — Walk via `babashka.fs/walk-file-tree`, not external `find`**: R8
  rules out shell tools even though `file-lengths` uses them; walk-file-tree
  is the same capability in-library.
- **D5 — Fix mode exits 0 on successful repair**: non-zero is reserved for
  problems with the fix itself (I/O errors, per D7). Matches the cljfmt
  precedent (verified empirically: `cljfmt fix` exits 0 after reformatting);
  check mode remains the CI signal. Supersedes the earlier decision to exit
  non-zero after repair — rejected for inconsistency with every other gate
  task in this repo.
- **D7 — I/O errors are reported, not silent**: a read/write failure on a
  file produces an outcome entry with `:error? true`, is reported to stderr
  like an offender, and causes non-zero exit (satisfies the residual C6
  obligation "not silently successful" with minimal machinery; no retry or
  partial-rollback logic — git recovery covers fix-mode damage). Alternatives
  rejected: swallowing errors (violates C6), propagating exceptions out of the
  factored seam (untestable, kills `run` mid-scan).
- **D6 — Tests target `classify`/`corrected-bytes` + a temp-dir integration
  path rather than driving `run` end-to-end**: `run` calls `System/exit`, which
  kills the test JVM; testing the logic cluster covers AC1–AC5 exactly, and
  AC6/AC7's discovery/mode wiring is covered at the same layer minus glue.

## Trade-offs (explicit)

- **Whole-file read vs tail-only optimisation**: chose simplicity (single pass,
  trivially correct) over memory efficiency; requirements' criticality note
  justifies it. A later tail-window optimisation would not change any interface
  above (`classify` could accept a lazy head/tail supplier without breaking its
  contract).
- **Fix mode exit code** (D5): a script chaining check→fix loses the
  "there were problems" signal from fix's exit code; accepted in favour of
  consistency with cljfmt precedent. The stderr report still names every
  repaired file.
- **No CRLF awareness**: out of scope per requirements; the trailing-repair
  rule is "strip the entire trailing run of `\n`, append exactly one" — it is
  not CR-aware and makes no CRLF promise. `"a\r\n\r\n"` already ends in
  exactly one `\n`, classifies `{:ok}`, and is returned unchanged (correct;
  supersedes the earlier claim that it trims to `"a\r\n"`, verified by
  execution per DS15). Stated so behaviour is not ambiguous even though
  untested by acceptance criteria.

## Open questions (non-blocking)

- How the test suite is invoked in this repo (no existing test task or runner).
  This affects only the plan's verification step, not the design; assuming
  `clojure.test` run via bb/CLI is acceptable for now.

## Superseded wording notes

Recorded so stale passages above need not be re-derived against the code:

- The memory-profile paragraph says files are read whole (`slurp` into byte
  array); the implementation reads whole bytes via `babashka.fs/read-all-bytes`
  (whole-file reads remain as designed; only the named mechanism differs — see
  steps.md 8.3's performance ruling).
- The Reporting block's column-aligned example differs from the actual output,
  which uses single-space separators pinned in plan Step 2.3 and implemented in
  `run`; plan Step 2.1's sole-authority declaration (DS11) covers reporting
  formats as well as walker mechanics.
- The Core abstraction sketch shows status maps (`{:ok}` etc.); the
  implementation returns bare keywords (`:ok` etc.) — same supersession pattern
  as the map-literal environment finding recorded in implementation.md.
