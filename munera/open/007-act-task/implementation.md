- EVIDENCE_OBLIGATION (due: implementation): Record real act results on Linux Docker and Apple silicon Podman for listing without runner startup, success, deliberate failure, selected job with dependencies and R8 clone and linked-worktree Git, revision, edit and refusal checks. Mark unavailable environments unverified. Source: requirements.md R8, R10; scope.md Evidence and adoption.
- EVIDENCE_OBLIGATION (due: implementation): Verify Aitiograph registration, the five specified commands and both quality checks and API reference workflow passes. Source: scope.md Evidence and adoption; requirements.md R10.
- EVIDENCE_OBLIGATION (due: implementation): Verify the library README guidance and the bb act recommendations in the Project Tooling Setup README and act skill. Source: scope.md Evidence and adoption; requirements.md R10.
- EVIDENCE_OBLIGATION (due: implementation): Compare native malformed-boolean diagnostics and status across PATH, explicit path and transparent wrapper using the same act and invocation. Source: requirements.md R2 acceptance.
- EVIDENCE_OBLIGATION (due: implementation): With a working local daemon in auto mode, demonstrate discovery with empty inherited DOCKER_HOST and rejection before discovery with empty explicit :docker-host. Source: requirements.md R3 acceptance.
- EVIDENCE_OBLIGATION PLANNED: Record real act results on Linux Docker and Apple silicon Podman for listing without runner startup, success, deliberate failure, selected job with dependencies and R8 clone and linked-worktree Git, revision, edit and refusal checks. Mark unavailable environments unverified. Step: steps.md 5.3.
- EVIDENCE_OBLIGATION PLANNED: Verify Aitiograph registration, the five specified commands and both quality checks and API reference workflow passes. Step: steps.md 6.1.
- EVIDENCE_OBLIGATION PLANNED: Verify the library README guidance and the bb act recommendations in the Project Tooling Setup README and act skill. Step: steps.md 6.2.
- EVIDENCE_OBLIGATION PLANNED: Compare native malformed-boolean diagnostics and status across PATH, explicit path and transparent wrapper using the same act and invocation. Step: steps.md 5.1.
- EVIDENCE_OBLIGATION PLANNED: With a working local daemon in auto mode, demonstrate discovery with empty inherited DOCKER_HOST and rejection before discovery with empty explicit :docker-host. Step: steps.md 5.2.

## Step 1.1 — Invocation validation

- `bb test --nses hugoduncan.bb-task-lib.act-test`: 3 tests, 43 assertions; `bb test`: 48 tests, 301 assertions. Both passed without act or services.
- `cljfmt check` passed on both changed Clojure files. `clj-kondo --lint` reported no errors and one unused-private-var warning for `validate-invocation`; recheck when 4.1 wires its production caller. No subprocess acceptance tests are unblocked yet.

## Step 1.2 — User argument scan

- Checked flag arities against act v0.2.99 and short attachment boundaries against pflag. Reviewed code and mock-free tests; added a regression assertion distinguishing short and long empty attachments.
- Focused `bb test --nses hugoduncan.bb-task-lib.act-test`: 6 tests, 76 assertions; `bb test`: 51 tests, 334 assertions. Both passed. `cljfmt check` passed; `clj-kondo --lint` reported no errors and two unused-private-var warnings. Recheck as the request builder and orchestrator gain production callers (1.3 and 4.1). Subprocess acceptance remains in 4.1–4.3.

## Step 1.3 — Literal command construction

- Reviewed the builder and mock-free tests; simplified platform selection to normalize each project mapping once. Exact command vectors exercise the validator, scanner and builder together. Subprocess acceptance still requires task wiring in 4.1–4.3.
- Focused `bb test --nses hugoduncan.bb-task-lib.act-test`: 10 tests, 98 assertions. Full `bb test`: 55 tests, 356 assertions. Both passed. `cljfmt check` and `git diff --check` passed. `clj-kondo --lint` found no errors and three unused-private-var warnings for the entry points awaiting 4.1.

## Step 2.1 — Checkout relocation

- Real Git fixtures verified refusal and unchanged host metadata and edits;
  a relocated ordinary clone kept its revision and edited content. This does
  not substitute for the runner evidence in 5.3.
- Code and test review tightened `core.worktree` validation to avoid lexical
  normalization across potentially redirected components and checked that
  fixture snapshots include top-level Git files.
- `bb test --nses hugoduncan.bb-task-lib.act-probe-test`: 5 tests, 51 assertions;
  `bb test`: 60 tests, 407 assertions. Both passed. `cljfmt check` and
  `git diff --check` passed; clj-kondo found no errors and four unused private
  entry points awaiting 4.1.

## Step 3.1 — Runtime selection

- Reviewed the selection code and synthetic observation tests against R3.
  Exact probe traces verify that bindings skip discovery and a failed Docker
  context never triggers default Docker socket probes.
- Focused `bb test --nses hugoduncan.bb-task-lib.act-test`: 14 tests, 124 assertions;
  full `bb test`: 64 tests, 433 assertions. Both passed. `clj-kondo` found no
  errors and five unused private entry points awaiting 4.1. Real probe tests
  are next in 3.2; no task entry point is exposed yet.

### 3.2 — Bounded probes

`bb test`: 68 tests, 456 assertions, no failures or errors. Controlled
commands and Unix listeners verified context selection, private command
output, Git timeout and reaping, and peer closure after a silent ping.
Targeted formatting and `git diff --check` passed. Targeted clj-kondo had
no errors; six private helpers remain unused in production until launch
wiring. Native daemon evidence remains open.

### 3.3 — Podman discovery

Controlled command and Unix socket fixtures verified both OS paths without
Docker or Podman installed, including exact stopped-machine advice and
state-before-path inspection. Real machine and runner behavior remains
unverified in 5.3; the public task is not wired yet.

`bb test`: 71 tests, 478 assertions, no failures or errors. Reviewed code and
tests and added a running-machine case with an inaccessible socket. Targeted
formatting and `git diff --check` passed. Targeted clj-kondo reported no errors
and seven unused private entry points awaiting 4.1.

### 4.1 — Launch wiring

`bb test`: 77 tests, 525 assertions, no failures or errors. Reviewed code
and tests and added a real absolute-path subprocess case after finding that
lookup was previously skipped when PATH was absent. Targeted formatting and
`git diff --check` passed. Targeted clj-kondo found no errors; the two private
entry points are awaiting the public adapter in 4.2. No native act or daemon
verification was attempted in this slice.

### 4.2 — Public entry point and registration

Reviewed the adapter and mock-free unit and subprocess tests. Isolated Git
configuration and kept child records optional so launch failures surface as
assertion failures rather than missing-file errors. `bb test`: 82 tests,
570 assertions, no failures or errors. Targeted cljfmt and clj-kondo checks
and `git diff --check` passed. The synthetic socket result does not close the
native empty-host obligation in 5.2.

### 4.3 — Executable dispatch

Reviewed the mock-free unit and subprocess tests; added child environment
assertions to check the wrapper preserves an unset `DOCKER_HOST` and an
unrelated variable. No production changes were needed. Focused unit and
invocation suites passed (23 tests/179 assertions and 6 tests/116 assertions).
`bb test`: 85 tests, 644 assertions, no failures or errors. Targeted cljfmt,
clj-kondo and `git diff --check` passed. The malformed-boolean output here
came from a fixture; native equivalence remains open in 5.1.

### 5.1 — Native malformed-boolean equivalence

On macOS arm64 in a disposable ordinary clone of `e340793`, used one local
act 0.2.99 binary (`$(mise where act@0.2.99)/act`) with its directory first
on PATH, empty temporary HOME and XDG config, and unset `DOCKER_HOST`.
From the same directory and environment, appended `--help=bad` to each of:

- `"$bin"` (native baseline)
- `bb act` (repository registration, PATH)
- `bb --config dispatch.edn explicit` (`:command [absolute-act-path]`)
- `bb --config dispatch.edn wrapped` (`:command [wrapper absolute-act-path "--"]`;
  wrapper consumed its delimiter and `exec`'d that binary with unchanged argv)

Expected the same nonzero status and diagnostic bytes as native in every
case. All four exited 1 with empty stdout. `cmp` matched stdout and stderr
for each task dispatch against native. Each stderr was 102 bytes, including
its trailing newline:

```text
Error: invalid argument "bad" for "-h, --help" flag: strconv.ParseBool: parsing "bad": invalid syntax
```

No production change was needed. Reviewed the mock-free unit regression
that a malformed `--pull` still bypasses execution checks even when
followed by a valid value. `bb test`: 85 tests, 645 assertions, no failures
or errors. Targeted cljfmt, clj-kondo and `git diff --check` passed.

- EVIDENCE_OBLIGATION MET: Compare native malformed-boolean diagnostics and status across PATH, explicit path and transparent wrapper using the same act and invocation. Evidence: implementation.md § 5.1 — Native malformed-boolean equivalence.

### 5.2 — Native empty-host selection

On macOS arm64, started the existing rootless Podman 6.2.1 machine, which
forwarded its local API on `/var/run/docker.sock`; stopped it after the
check. Used act 0.2.99 and a disposable ordinary clone of `1988f19`.
Ran `DOCKER_HOST= XDG_CONFIG_HOME="$root/config" bb -cp src "$root/trace.clj" "$bin"`
with a fresh config directory. The trace harness forwarded calls to the
real `local-observations` functions and `babashka.process/process`, recording
results and launch host without replacing them. Both calls to `run-task`
used `-W .github/workflows/empty-host.yml -j empty-host` with a local
`docker.io/library/debian:bookworm-slim` runner mapping and a single
`echo empty-host-runner-ok` step.

- Auto (no project host): expected discovery and one successful launch.
  Observed inherited `""`, accepted checkout, no `docker` executable, a
  successful API ping at `unix:///var/run/docker.sock` and one launch with
  that exact host. Act reported the same host; the job printed
  `empty-host-runner-ok` and returned 0. This exercised the no-Docker-CLI
  socket path against Podman forwarding, not Podman machine discovery.
- Explicit `:docker-host ""`: expected validation before any observations
  or launch. Observed status 2, `Set :docker-host to a nonblank string.` on
  stderr and an empty call trace.

Refined and reviewed the mock-free validation test to use execution argv
for the explicit empty host. No production change was needed. `bb test`:
85 tests, 645 assertions, no failures or errors. Targeted cljfmt and
clj-kondo passed. The two-platform matrix in 5.3 remains open.

- EVIDENCE_OBLIGATION MET: With a working local daemon in auto mode, demonstrate discovery with empty inherited DOCKER_HOST and rejection before discovery with empty explicit :docker-host. Evidence: implementation.md § 5.2 — Native empty-host selection.
