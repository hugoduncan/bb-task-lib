# Implementation log — Task 004

Append-only.

## 2026-12-24 — Step 1.1

- `start-request` takes `[args opts]` and returns the request. Step 2.1 is
  its first production caller, so clj-kondo reports it as unused until then.
- A test beyond the plan: a version that contains quotes and braces stays one
  string in the EDN (design, EDN text rule).

## 2026-12-24 — Step 2.1

- `run-task` takes `[args opts start-process]`, as in `vale.clj`. Step 3.1's
  `run` is its first production caller. Its unused-private-var warning is the
  only lint warning until then.
- Waiting inside the exception handler, tried as a temporary mutation, makes
  `wait-failure-test` fail.

## 2026-12-24 — Step 3.1

- `run` is registered as `outdated` in `bb.edn`. Lint now reports no warnings.

## 2026-12-24 — Step 3.2

- The fake `clojure` reads its stdin to the end, so each test must give it a
  stdin that closes. The tests always pass one, which can be empty.
- Temporary mutations each made at least one test fail: stdin not inherited, a
  second start, an empty argument dropped, the opts ignored, and the status not
  passed to `System/exit`.
- `bb test` passes: 29 tests, 198 assertions.

## 2026-12-24 — Step 4.1

Babashka 1.13.232, Clojure CLI 1.12.8.1691, Temurin 25.0.5.1, antq 2.11.1276
(the default). Each project was temporary, with a copy of `src` on a relative
`:paths` entry. The outdated dependencies were `org.clojure/data.json` 2.4.0
in `deps.edn` and, for AC7 and AC8, `medley/medley` 1.3.0 in `bb.edn`.

- **AC7 — pass.** `bb outdated`: status 1. The report lists both dependencies
  (latest 2.5.2 and 1.4.0). The SHA-256 of both files is the same before and
  after.
- **AC8 — pass.** `bb outdated --upgrade --force` with stdin from `/dev/null`:
  status 0, no prompt, and both files have the latest versions. `bb outdated`
  then gives status 0 and `All dependencies are up-to-date.`
- **AC9 — pass.** `echo y | bb outdated --upgrade`: antq prompts once and
  changes `data.json` to 2.5.2 in `deps.edn`. Status 0.
- **AC10 — pass.** `deps.edn` also has `no.such.group/nope` 1.0.0, and
  `bb.edn` has no `:deps`. `bb outdated`: status 1. The report shows
  `data.json` with 2.5.2 and `no.such.group/nope` with `Failed to fetch`.

antq writes three `SLF4J` lines to stderr on each run. They are output of the
started program (R4), not of the task.

## 2026-12-24 — Step 4.2

- `bb test` passes: 29 tests, 198 assertions. Lint and format checks pass.
  Slice 4 changed no code.

## 2026-12-24 — Review corrections, stage 1 (Advisory)

- **test-shaper-1, code-shaper-1:** with `run` temporarily throwing before the
  launch, `invocation-test`, `consumer-version-test` and
  `streams-and-status-test` fail and show the status and Babashka's stderr. A
  broken consumer `:requires` makes the consumer tests fail with Babashka's
  error.
- **code-shaper-2:** with only the production default changed, the
  default-version tests fail.
- **review-task-implementation-1, review-task-docs-1, -2, -3, code-shaper-3:**
  texts compared with the scope, R5, `task-decisions.md` and antq's
  `fetch-deps`.
- The temporary changes are restored. `bb test` passes: 29 tests, 198
  assertions. Lint and format checks pass.

## 2026-12-24 — Review corrections, stage 2 (Mechanical)

- **test-shaper-2:** the version literal appears once in the tests. The edit
  was made in stage 1 with code-shaper-2.
- **test-shaper-3:** the fake appends its record directly, without
  descriptor 3.
- `bb test` passes: 29 tests, 198 assertions. Lint and format checks pass.
  Production code is unchanged since `cd4da8b`.
