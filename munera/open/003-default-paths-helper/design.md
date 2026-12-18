# Design — Task 003: Extract a shared default-paths helper

## Chosen approach

Two mechanisms, both small:

1. **One helper function** in a new namespace
   `hugoduncan.bb-task-lib.default-paths`: resolves effective paths from
   explicit (positional) paths and default paths. It is the single owner of
   the "explicit override, defaults filtered by existence" convention (R1).
2. **A one-argument arity on each task's `run`**: `(run opts)` accepts an
   optional opts map with `:default-paths`; `(run)` keeps today's behaviour
   with built-in defaults `["src" "test"]`. Consumers supply project context
   from their own `bb.edn` (R2, per the requirements-questions answer).

Each task's duplicated default-path logic (`format-paths`/`lint-paths` in
`cljfmt`/`clj-kondo`, the inline default branch of `parse-opts` and the
`filterv` in `file-lengths`, the inline filter loop in `trailing-newline`)
is deleted and replaced by a call to the helper (R7).

Alternatives considered and rejected:

- **A shared CLI parser** — explicitly out of scope (Scope); the tasks'
  parsers differ meaningfully (subcommands, tool options) and unifying them
  is a much larger change.
- **Resolving defaults through a new CLI flag (`--default-paths`)** —
  rejected by the requirements question: project context arrives via the
  consumer's `bb.edn` opts map; flags are for user invocation (R2).
- **Keeping existence filtering of explicit paths and only centralising it**
  — contradicts R5, which makes all four tasks consistent in never
  filtering explicit paths.

## Concepts and ownership

- **`default-paths/resolve-paths`** owns the path-resolution convention
  (R1, AC1–AC3). It knows nothing about tasks, options, printing or exit
  codes; its only side effect is `fs/exists?` on default paths.
- **Each task's `run` opts map** owns project-context injection of defaults
  (R2). The task merges: `:default-paths` given → replace built-in
  `["src" "test"]`; absent → use `["src" "test"]`.
- **Each task's arg parser** owns explicit path collection (unchanged, minus
  the removed `--src`/`--test` cases in cljfmt/clj-kondo per R4) and the
  "No paths to …" message plus `System/exit` (R6). The helper never prints
  or exits, so all of that stays in `run`.

## Helper: interface and semantics

```clojure
(ns hugoduncan.bb-task-lib.default-paths
  (:require [babashka.fs :as fs]))

(defn resolve-paths
  "Resolve effective paths. Explicit paths, when present, are returned
  unchanged (order preserved, never filtered). Otherwise defaults are
  returned filtered by existence. Returns {:paths [...] :no-paths? bool};
  :no-paths? is true only when defaults were used and none exist."
  [explicit defaults]
  (if (seq explicit)
    {:paths     (vec explicit)
     :no-paths? false}
    (let [existing (filterv #(fs/exists? %) defaults)]
      {:paths     existing
       :no-paths? (empty? existing)})))
```

Data values:

- `explicit`: a sequence of path strings from the command line. Untrusted;
  arbitrary content, order and cardinality meaningful, depth flat. When
  non-empty it is returned as a vector with unchanged contents and order —
  no dedup, normalisation or validation (the helper's contract is "returned
  unchanged"). Task-specific post-processing that exists today stays in the
  task: `trailing-newline`'s explicit-path dedup by canonical key remains in
  its `check-files`.
- `defaults`: a vector of path strings, either the built-in `["src" "test"]`
  or a consumer's `:default-paths`. Assumed flat strings; not validated.
  Filtered with `fs/exists?`; this is the helper's only side effect and the
  only place existence matters.
- Output `{:paths [...] :no-paths? bool}` satisfies every downstream
  assumption: a non-empty `:paths` is exactly what a task passes to its tool
  or walk; `:no-paths? true` implies `:paths` is empty, and tasks branch on
  `:no-paths?` before printing/exiting. Both collections are tiny (a handful
  of paths) and fully realised; no streaming concerns.

Failure semantics: the helper has no failure paths — `fs/exists?` returns
false rather than throwing for missing paths, and any deeper filesystem
failure is a genuine exception that propagates to `run` unhandled, as today
(the tasks make no recovery claim). Tasks own all user-facing outcomes:
no-paths messages (R6), tool exit codes (out of scope per Scope, including
`file-lengths`' silent pass via `find`, kept deliberately per the
requirements question).

Domain note not imposed by requirements: the helper accepts any sequences;
its defined behaviour covers empty/explicit-only/default-cases. It imposes
no assumption that defaults are distinct, ordered canonically, or relative.

## Per-task integration

All four tasks follow one shape in `run`:

```clojure
(defn run
  ([] (run {}))
  ([{:keys [default-paths] :as _opts}]
   ...parse *command-line-args*...
   (let [{:keys [paths no-paths?]} (resolve-paths parsed-paths
                                                  (or default-paths ["src" "test"]))]
     (when no-paths? (println "<task's own message>") (System/exit 0))
     ...invoke tool/walk with paths...)))
```

- **cljfmt** — delete `--src`/`--test` from `parse-opts`, the `:src?/:test?`
  keys, and `format-paths`; explicit positional args now flow through
  unfiltered (R5). Update the docstring (remove `--src`/`--test`, document
  `:default-paths` via `bb.edn`). R4 needs no special handling: a literal
  `--src` falls into the parser's existing `:else` branch and is passed to
  cljfmt as a positional path (AC7).
- **clj-kondo** — same removal of `--src`/`--test`, `:src?/:test?` and
  `lint-paths`. The helper is invoked only on the lint branch; the
  `--copy-configs` branch ignores paths entirely, as today. That is not a
  gap: `--copy-configs` uses no paths, so `:default-paths` correctly has no
  effect on it; no extra docs or tests _(user, 2026-12-18)_. Docstring
  updated (R4).
- **file-lengths** — `parse-opts` stops choosing defaults inline (`paths`
  becomes explicit-only); `run` calls the helper with `["src" "test"]` or
  `:default-paths`. Existing paths reach `find` unfiltered (R5); the `find`
  handling is otherwise untouched — a missing explicit path yields no output
  and exit 0, kept per the requirements question.
- **trailing-newline** — same shape as the other tasks: `parse-opts`
  returns explicit paths only (no built-in defaults, no `:defaults?` key);
  `run` resolves paths via `effective-paths` (helper call with
  `:default-paths` or `["src" "test"]`), and `check-files` receives the
  already-resolved `{:paths :no-paths?}`, dropping its `:defaults?` branch
  and inline filter loop. The explicit-path dedup by canonical key stays in
  the walk (walk mechanics, not default resolution). Existing tests pinning
  `:paths ["src" "test"] :defaults? true` from `parse-opts`, and
  `check-files` tests passing `:defaults?`, are updated in the same change
  _(user, 2026-12-18)_. Its "No paths to check." message is unchanged (R6).

### Test seam

Each task gets one function covering the join of parsed CLI data and
`run` opts — effectively today's parsing plus one helper call:

```clojure
(defn- effective-paths [parsed-opts {:keys [default-paths]}] ...)
```

returning the same `{:paths :no-paths?}` map. Tests assert on this seam with
the established `@#'ns/fn` access pattern (as in `trailing_newline_test.clj`)
against temp-dir fixtures, covering AC4–AC7 per task without invoking tools
or exiting. cljfmt/clj-kondo tests also pin that `--src` lands in the parsed
paths list (AC7). The helper itself is unit-tested for AC1–AC3.

Why a per-task seam rather than testing `run`: `run` calls `System/exit`;
the seam is the smallest boundary where all of R2–R5, R7 compose observably.

**Accepted coverage gap (user decision, 2026-12-18; final).** Nothing is
tested through `run`, because it calls `System/exit`. The AC4 "only src" and
"neither exists" sub-cases and each task's R6 "No paths to …" message and
exit 0 are therefore not covered at task level; the helper's AC3 test covers
`:no-paths?`. This is settled: reviews must not re-raise it as a finding
(it was raised as TTR-2/TS-2, TTR-1 and RTI-001 and closed by this decision
each time).

## Invariants that must remain true

- Explicit paths are never filtered anywhere (R5); only defaults pass through
  `fs/exists?`.
- Positional paths override `:default-paths` and built-in defaults (R3): the
  helper's explicit branch has priority regardless of opts.
- The helper prints nothing and exits nothing; each task keeps its own no-path
  wording (R1/R6).
- Zero-arg `run` is behaviour-identical to today modulo the two intentional,
  recorded changes: R4 (`--src`/`--test` removal) and R5 (explicit paths not
  dropped).

## Requirements coverage

- **R1** → `resolve-paths`, data-returning, no printing/exiting (only side effect: existence checks); explicit unchanged,
  defaults existence-filtered. AC1–AC3 map to its three branches.
- **R2** → `(run opts)` with `:default-paths` replacing built-in defaults;
  zero-arg keeps `["src" "test"]`.
- **R3** → explicit branch of the helper takes priority over any defaults.
- **R4** → `--src`/`--test` cases deleted from cljfmt/clj-kondo parsers; no
  special handling — unrecognised args already fall through to positional
  paths; docstrings updated (plan-time file edits).
- **R5** → all four tasks pass explicit paths unfiltered; `file-lengths`
  keeps `find`.
- **R6** → messages stay in each task's `run`, guarded by the helper's
  `:no-paths?`.
- **R7** → the duplicated `format-paths`/`lint-paths`/inline default/filter
  logic is removed as described per task.
- **AC4–AC7** → covered by the per-task seam tests and parser assertions
  above.

## Trade-offs

- A new namespace for a single function: accepted; it gives tasks a neutral
  dependency and a natural unit-test home. Alternative (var in an existing
  task ns) would create cross-task coupling.
- `run` with two arities rather than one opts map argument: preserves the
  zero-arg call sites that already exist (`bb.edn`, docs) and keeps R2's
  "zero-arg run keeps defaults" explicit; cost is a tiny amount of arity
  boilerplate per task.
- Duplicating the three-line `or default-paths ["src" "test"]` merge in each
  task instead of sharing it: accepted, because default *values* are
  task-specific today and pulling the merge into the helper would blur its
  single responsibility (R1's wording keeps defaults as input).

Ready to plan.
