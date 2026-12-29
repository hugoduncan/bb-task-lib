# 007 — Plan for `bb act`

Follow [steps.md](steps.md) in order. Build and test each decision before
exposing `run`. [Design](design.md) defines exact flags, observation order,
diagnostics and statuses. Keep consumer names and workflows out of library code.

## Artifacts and verification

Under `src/hugoduncan/bb_task_lib/`, add `act.clj` (`hugoduncan.bb-task-lib.act`,
alias `act`). Keep settings, argv analysis, read-only observations, request
construction and orchestration separate and internal. Reuse `launch` unchanged.
Under the matching `test/` path add `act_test.clj` (`act-test`) for decisions
and injected observations, `act_probe_test.clj` (`act-probe-test`) for real
local fixtures and `act_invocation_test.clj` (`act-invocation-test`) for bb
subprocesses. Test namespace suffixes double as aliases under the same prefix.

For slices 1–4 run affected tests then `bb test` without act or services.
Use private vars as in `lychee_test.clj`; record calls, including their order,
and fail on forbidden observations. Only subprocess tests invoke `run`.

## 1. Decide what act receives

Start in `act.clj` and `act_test.clj`. Validate independently of precedence; exercise the pure validation result in
1.1 and stderr routing through `run-task` in 4.1.
Then scan invocation tokens once for prerequisites and conflicting defaults,
not for events. Use a small table checked against act 0.2.99 root flags, not
runtime help. Preserve repeated flag values for platform precedence. Keep
conversion failure distinct from final boolean state.
Build the literal vector from these facts, validated settings and optional
host architecture. Compare whole vectors: a consumed flag can otherwise
both suppress a default and bypass execution checks. For label collisions
use simple code-point lowercase, not locale-sensitive whole-string folding.
Keep the builder pure: pass in the host architecture from orchestration only
when an unsuppressed `:native` setting needs it.

## 2. Protect the source before execution

For execution identified in 1, implement [checkout identity](task-decisions.md#checkout-identity)
in `act.clj`. Compare effective Git paths with an independent inspection of
the root and its metadata. Repeating Git discovery with a clean environment
still finds parents and follows redirections. Inspect path types before
resolving links; check config origins, worktree paths, common directory and
object dependencies for relocation. Distinguish absent repositories from
failed observations. Exercise disposable repositories in `act_probe_test.clj`;
compare host metadata and edits before/after, not just HEAD. Copy a fixture
clone to a second path to verify relocation independently of act and defer
runner-level proof to 5.3. Reuse the process deadline from 3.2 for Git reads
before wiring the checkout check in 4.1.

## 3. Choose one reachable endpoint or honor a binding

Use the settings from 1; wire after 2 in slice 4. In `act.clj` and
`act_test.clj` prove selection with competing observations before connecting
real probes. Keep tool lookup, context inspection, API ping and Podman
discovery as explicit observation boundaries. Selection returns one host or
setup advice; auto exhaustion retains advice from both runtimes. Implement [Docker candidates](task-decisions.md#docker-candidates)
and both Podman paths. Distinguish absent tooling from failed inspection,
and unavailable runtimes from socket failures. Preserve child settings when
pinging discovered sockets; a socket file or successful connect alone is not
an API response. Test real process and Unix socket lifetimes in
`act_probe_test.clj`. Reuse the bounded command runner for Git and context
inspection, and for Podman machine inspection in 3.3. Exercise both OS paths
with a controlled OS name, a Podman command fixture and local Unix listeners.
Bind the production OS name to the discovery callback when wiring 4.1.
Verify cleanup with test
deadlines independent of the production deadline. Do not bound the act child.

## 4. Register and launch once

Join 1–3 in private `run-task` in design order. Test its early returns and
launch boundary in `act_test.clj`, including an absolute-path subprocess
without `PATH`, before adding both `run` arities and the
[scope registration](scope.md#consumer-boundary) to `bb.edn`. Verify actual
wiring in `act_invocation_test.clj`: start bb by absolute path, use isolated
PATH tools, temporary consumers and a synthetic endpoint. Use copied `src`
with relative `:paths` for the consumer fixtures so registration does not
require resolving dependencies through external tools. Record cwd, NUL-separated arguments,
selected environment and stdin separately from output. Missing records must
show the subprocess failure, not a fixture read error. For 4.3 use separate
fixture executable paths to detect unintended fallback, and append wrapper
records so a retry cannot overwrite evidence of the first call.

## 5. Check native behavior

After 4, use a controlled ordinary clone and known act binary. Separate
parser equivalence and host selection from the two-platform workflow matrix.
Use a tracked edit with a unique marker and a workflow that reports Git HEAD
and marker inside the runner. A green job alone proves neither. Use the [matrix workflow](fixtures/native.yml) with its real `needs` edge
and the separate [failure workflow](fixtures/failure.yml). In the fixture
clone, commit `marker.txt` with baseline content, then change it without
committing to `native-local-edit`. Compare the printed runner HEAD with
`git rev-parse HEAD` on the host.

## 6. Adoption and guidance

After 4, verify the consumer and documentation independently of the fixture
runs. Confirm access to the external projects and library resolution before
claiming adoption. Record file locations, revisions and results; a prior
clean-clone report cannot substitute for runs with this task. For local
adoption before a published library revision is available, use a relative
library snapshot inside the clone so act copies it into runners. Verify the
library registration example in a disposable consumer independently of
the external guidance updates.

## Coverage and evidence

| [Acceptance](requirements.md) and [decisions](task-decisions.md) | Steps |
|---|---|
| R1 invocation; D1, D5 | 1.2–1.3, 4.1–4.2 |
| R2 executable; D3, D7, D11 | 1.1–1.2, 4.1–4.3, 5.1 |
| R3 selection and bypass; D3, D7, D9; Docker candidates | 1.1–1.2, 3.1–3.3, 4.1–4.2, 5.2 |
| R4–R5 Podman; D3, D9 | 3.2–3.3, 5.3 |
| R6–R7 defaults and overrides; D1, D2, D6, D8 | 1.1–1.3, 4.3, 5.3 |
| R8 checkout identity; D4, D10 | 1.3, 2.1, 4.1, 5.3 |
| R9 failures and lifecycle; D5 | 1.1, 2.1, 3.1–3.3, 4.1–4.3 |
| R10 automated, real and adoption evidence; D5 | 1–4, 5, 6 respectively |

No acceptance criterion is deferred. No evidence is due at plan. The five
[implementation obligations](implementation.md) map individually to 5.1–6.2.
External access is not assumed. Keep unavailable checks unverified and open.
