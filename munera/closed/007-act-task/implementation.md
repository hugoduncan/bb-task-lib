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

### 5.3 — Apple silicon Podman matrix

Used macOS arm64, act 0.2.99, Podman client 6.2.1 and rootless Linux
arm64 server 5.8.2. Started the existing Podman machine and stopped it
again afterward. Used a disposable ordinary clone of `2bddad5` with the
fixture workflows installed as `.github/workflows/{matrix,failure}.yml`.
The local registration set `:runtime :podman` and the absolute act command;
all runner options were defaults. `DOCKER_HOST` and `XDG_CONFIG_HOME` were
unset. No `.actrc` in the clone or home and no `~/.config/act/actrc`.
Execution selected the inspected machine socket and the cached arm64
`ghcr.io/catthehacker/ubuntu:act-24.04` image on `bridge`.

All invocations used `bb --config matrix.edn act` with stdin closed:

| Additional arguments | Expected and observed |
|---|---|
| `-W .github/workflows/matrix.yml -l` | 0; listed both jobs; `podman events --since <before> --until <after> --stream=false` returned no events. |
| `-W .github/workflows/matrix.yml` | 0 without a prompt; both jobs succeeded. |
| `-W .github/workflows/matrix.yml -j verify` | 0; dependency emitted `native-need-ok`, then verify reported the revision and edit. |
| `-W .github/workflows/failure.yml` | Nonzero (1); printed `native-deliberate-failure` and act reported the step's exit 23. |
| `-W .github/workflows/matrix.yml` in linked worktree | 1; stderr explained the linked worktree limitation and advised a regular clone with the intended edits. A recording executable wrapper was not invoked. |

Both successful executions reported HEAD
`fc358bdf40c148ca308717be3ac920830bdc4a6e` and `native-local-edit`, matching
the host clone. The linked fixture had the same HEAD and edit. Checksum
snapshots of the clone's `.git` files (including linked metadata), the
linked `.git` pointer and both edited files compared equal before and after.

The first draft lacked a checkout step: act ran the job but did not copy
source. The final fixture uses native local checkout and makes a missing or
wrong edit fail. Reviewed fixtures and the mock-free request test; no
production change was needed. `bb test`: 86 tests, 646 assertions, no
failures or errors. Targeted cljfmt and clj-kondo passed.

Linux Docker is unverified: the host is macOS with no Docker CLI, and the
available stopped Lima VM is not configured for Docker. The combined
obligation stays open; repeat the same fixtures on Linux Docker.

### 6.2 — Library documentation

Reviewed [library README](../../../README.md#local-github-actions) against
D8–D11 and the task registration. In a disposable consumer with copied
`src` and the native matrix fixture installed as `ci.yml`, used the README
registration verbatim. With act 0.2.99 on PATH, fresh HOME and XDG config,
unset `DOCKER_HOST`, closed stdin and the Podman machine stopped,
`bb act -l` listed `prerequisite` and `verify` and exited 0, as expected.
The mock-free unit test verifies the documented Podman/amd64 registration
produces the expected runner arguments on arm64. Reviewed the test and
examples; no production changes. `bb test`: 87 tests, 647 assertions, no
failures or errors. Targeted cljfmt and clj-kondo passed.

The Linux Docker matrix (5.3) remains unverified; `limactl list` still
shows only the stopped non-Docker VM and the host has no Docker CLI.
Aitiograph adoption and external guidance remain open.

### 6.2 — Project Tooling Setup guidance

COMMIT: bf32a20 Recommend bb act where the project provides it

In Project Tooling Setup, updated `README.md` § Code Projects and
`skills/act/SKILL.md` § act to prefer `bb act` where registered and retain
native `act` as the fallback. Reviewed both documents against the
[library README](../../../README.md#local-github-actions) and D8–D11.
`lychee --offline --include-fragments README.md skills/act/SKILL.md` and
`git diff --check` passed, as did the consumer repository's commit hooks.
With native act 0.2.99, a disposable registered consumer and the push
matrix fixture installed as `.github/workflows/ci.yml`, the documented
`bb act push -l` command exited 0 and listed `prerequisite` and `verify`
as expected, even with `DOCKER_HOST=unix:///nonexistent-act.sock`, fresh
HOME and XDG configuration, and closed stdin. The workflow execution
example uses the same form exercised in § 5.3, with an explicit `push`
event and a `ci.yml` workflow path. No production behavior changed or new
unit case was needed for these documentation changes. `bb test`: 87 tests,
647 assertions, no failures or errors.

- EVIDENCE_OBLIGATION MET: Verify the library README guidance and the bb act recommendations in the Project Tooling Setup README and act skill. Evidence: implementation.md § 6.2 — Library documentation and Project Tooling Setup guidance.

### 5.3 — Linux Docker matrix

Used a disposable Ubuntu 26.04 arm64 Lima Docker VM with Docker client and
rootless server 29.10.2, act 0.2.99 and Babashka 1.13.232. Used an ordinary
clone of a fixture Git repository seeded from library `f48f52c`, installing
the same matrix and failure workflows as on Podman. Used the repository
registration unchanged (auto runtime), no inherited host or context
override, and no project, home or XDG actrc. Act reported the rootless
context host `unix:///run/user/501/docker.sock` and daemon socket `-`.
The cached `ghcr.io/catthehacker/ubuntu:act-24.04` ran on `linux/arm64`
with `bridge` networking and `forcePull=false`.

All commands used `bb act` with closed stdin:

| Arguments | Expected and observed |
|---|---|
| `-W .github/workflows/matrix.yml -l` | 0; listed `prerequisite` and `verify`. `docker events --since <before> --until <after>` was empty. |
| `-W .github/workflows/matrix.yml` | 0; no prompt; both jobs ran successfully. |
| `-W .github/workflows/matrix.yml -j verify` | 0; prerequisite emitted `native-need-ok` before verify reported HEAD and edit. |
| `-W .github/workflows/failure.yml` | 1; emitted `native-deliberate-failure` and reported step exit 23. |
| `-W .github/workflows/matrix.yml` in the linked worktree | 1; advised a regular clone with the intended edits; a recording PATH wrapper did not launch. |

Both successful runs printed HEAD `6b8084a96e282909f2521af4f0f53bbe5ff3eb08`
and `native-local-edit`, matching the host clone. The linked worktree was
created at the same HEAD with the same edit. Before and after checksums
matched for clone `.git` files (including linked metadata), the linked
`.git` pointer and both edited files. The unchanged fixtures cover the
required runner behavior; no production changes were needed.

Added and reviewed a mock-free selection assertion for an empty inherited
host and a reachable rootless Docker context in auto mode. `bb test`: 87
tests, 648 assertions, no failures or errors. Targeted cljfmt and clj-kondo
passed.

- EVIDENCE_OBLIGATION MET: Record real act results on Linux Docker and Apple silicon Podman for listing without runner startup, success, deliberate failure, selected job with dependencies and R8 clone and linked-worktree Git, revision, edit and refusal checks. Evidence: implementation.md § 5.3 — Apple silicon Podman matrix and Linux Docker matrix.

### 6.1 — Aitiograph adoption

Used an ordinary clone of Aitiograph `b4f0656` on `master` and applied
[the registration patch](fixtures/aitiograph-act.patch) to its `bb.edn`
(replay with `git apply --unidiff-zero`).
Extracted `git archive 69b660b src deps.edn` into `local-bb-task-lib/`
inside the clone, so native checkout made the same relative `:local/root`
resolvable on the host and in the runners. The published library revision
in Aitiograph's original config does not contain `act`. The patch is for
local verification, not a permanent upstream dependency pin; the original
Aitiograph worktree and its pre-existing edits were not touched.

On macOS arm64, used bb 1.13.232, act 0.2.99 on PATH and Podman 6.2.1
forwarding `unix:///var/run/docker.sock`. Used the default settings with
unset `DOCKER_HOST`, isolated XDG config and closed stdin. Neither workflow
was modified.

| Command | Expected and observed (all exited 0) |
|---|---|
| `bb act -l` | Listed CI `verify` and API reference `check`. |
| `bb act push` | Both jobs ran and passed. |
| `bb act pull_request` | Both jobs ran and passed. |
| `bb act -j verify` | Only `verify` ran and passed. |
| `bb act -W .github/workflows/api-docs.yml` | Only `check` ran and passed. |

Act reported success for `bb api-docs --check`, all tracked-file hooks,
the Babashka store suite and JVM example/property tests in the applicable
runs. Reviewed the registration and its formatting and lint checks passed.
Extended the mock-free command assertion to also cover workflow-only
selection with the event implicit. No library production changes.
`bb test`: 87 tests, 649 assertions, no failures or errors. Targeted
cljfmt and clj-kondo checks passed.

- EVIDENCE_OBLIGATION MET: Verify Aitiograph registration, the five specified commands and both quality checks and API reference workflow passes. Evidence: implementation.md § 6.1 — Aitiograph adoption.

### Assessment corrections — substantive batch (base 6d26cb1)

Verified the fixes in steps.md §§7–8 with isolated bb consumers, disposable
Git clones, synthetic discovery and local Unix listeners. Command capture now
drains bounded pipes, not temporary files. At 5,000 ms instead of 2,000 ms,
only the Git and silent-peer timing assertions failed in the negative check.
Equivalent host advice passed; misrouted, incomplete and disclosing advice failed.
Compared README with act 0.2.99 --help, launch behavior and §§5.2–6.2 above.
Parsed native.yml: only the independent job and marker were added; no native
run. Numeric scope and future matrix evidence remain held in §9. No duplicate
exit-7 Docker fixture (rejected test-shaper-U5-03).

Focused `bb test --nses` (act, probe, invocation, launch): 51 tests / 740
assertions. Full `bb test`: 93 / 991. Zero failures or errors. Targeted
cljfmt, clj-kondo and `git diff --check` passed.

### Assessment corrections — mechanical batch on 25d9e8a

Verified case labels, shared probes with Linux rejections intact, contiguous
imports, the renamed checkout helper versus injected callback, configuration
branches and observation aliases. All five README comments start in column 40.
Focused act, probe, invocation and launch suites passed (51 tests / 740
assertions); full `bb test` passed (93 / 991), zero failures or errors.
Targeted cljfmt, clj-kondo and diff checks passed. No additional holds.

### §9 — Enhanced native matrix (5.3 rerun)

Apple silicon, already-running Podman, act 0.2.99: used a disposable clone
with current `src` copied locally and stdin closed. Host `git rev-parse HEAD`
returned `7e3f0d3dfb1c2902d591b78c0f03060b2c608e9c`; `git show HEAD:marker.txt`
returned `native-baseline`, working `cat marker.txt` returned `native-local-edit`.

`bb --config matrix.edn act -W .github/workflows/matrix.yml` and its
`-j verify` variant both exited 0 and printed `native-need-ok`,
`native-head=7e3f0d3dfb1c2902d591b78c0f03060b2c608e9c` and
`native-edit=native-local-edit`. Only the unrestricted run printed
`native-independent-ok`. After each run SHA-256 snapshots matched the
pre-run clone `.git` files, linked `.git` pointer and both working markers.

Linux Docker unavailable: `limactl list` showed only stopped `fslice-test`;
no host Docker CLI. No services or VMs started. All three holds remain
open pending the enhanced Linux Docker runs.

### Returned corrections after 7a83ec6

§7–8 checked items reflect implementation, not independent clearance.
Implementation-01/06 and code-shaper-U4-02: complete non-following walk before
canonical Git lookups; cover case variants and retain link controls.
Implementation-13 and task-test-review-03: strengthened identity, rejected-value
and equivalent advice controls. Added D12 regression cases without scanner changes.
Full bb test: 98 tests, 952 assertions, zero failures/errors. Independent recheck pending.

### Assessment at d8c7fbf — substantive corrections (§11)

Focused `bb test --nses` (act, probe, invocation, launch) passed 56 tests /
782 assertions; `bb test` passed 98 / 1033, no failures or errors. Targeted
cljfmt, clj-kondo and diff checks passed. Compared the README against the
settings, scanner, discovery, checkout and dispatch cases. Temporary controls
accepted equivalent diagnostic wording and dotted paths, rejected wrong
subjects, choices, disclosures and missing remedies. Local listeners verified
HTTP limits, closure and fallback without installed runtimes.

Git 2.98.0 and Apple Git 2.54.0 still treated the clone as bare with only
the three config overrides. Added `GIT_WORK_TREE` pointing at that same clone
in the fixture: all five effective paths matched, independent discovery failed.
Closed fixture input for `pack-objects` after it waited for EOF. In disposable
copies, omitting the clean comparison, inheriting readable stdin, keeping a
second overflow byte and requiring `pack-` each broke the intended check.
§12 records the open cleanup decision, Linux evidence and independent recheck;
no native run or independent clearance claimed.

### Mechanical corrections on 6c1bcb5 (§13)

Focused act, probe, invocation and launch suites passed 54 tests / 760
assertions. `bb test` passed 96 / 1011, zero failures or errors. Removing
the two helper-only tests accounted for 22 assertions. Checked case contexts,
8 KiB including CRLF, literal socket unit (rejected `podmanXsocket`), and
positive and negative runner diagnostics on both operations. Targeted cljfmt,
clj-kondo and diff checks passed. Compared the state summary to §9 evidence;
only the D12 reference ranges changed in scope and design. §12 remains open.

### After 2f2d93a — D13/D14

Git probes now disable Trace2 normal, event and perf destinations explicitly.
Four configured-target snapshot contrasts failed without the fix and passed
with it. Replaced diagnostic interpreters with direct expectations. Existing
untimed wait retains cleanup ownership; ordinary reaping tests passed, no
exceptional OS delay simulated. bb test: 97 tests, 891 assertions, zero failures
or errors. Linux evidence and independent recheck remain open.

### §§9, 12 — Enhanced Linux Docker matrix passed

Seeded a disposable ordinary clone from library `c2dd555a5c59444e67ce849e4758c9752a47725c`
with `fixtures/native.yml` installed as `.github/workflows/matrix.yml`.
Lima `fslice-test`, Linux arm64, bb 1.13.229, act 0.2.99, temporary rootful
Docker 29.10.2 (not the earlier rootless server), cached
`ghcr.io/catthehacker/ubuntu:act-24.04`. Unchanged auto registration, fresh
HOME, no Docker overrides, `unix:///var/run/docker.sock`, stdin closed.

Host `git rev-parse HEAD`: `7032fa7a7d635f824bbe70ffc2988fae01cadded`;
`git show HEAD:marker.txt`: `native-baseline`; `cat marker.txt`: `native-local-edit`.
The detached linked worktree had the same HEAD and edit.

`bb act -W .github/workflows/matrix.yml` and its `-j verify` variant each
exited 0. Both emitted `native-need-ok` before verify printed
`native-head=7032fa7a7d635f824bbe70ffc2988fae01cadded` and
`native-edit=native-local-edit`. Only unrestricted emitted `native-independent-ok`.

Before and after each run, SHA-256 manifests of all clone `.git` files
(including linked metadata), the linked `.git` pointer and both working
markers compared byte-identical. All three manifest SHA-256 values were
`15539bd86f66f52b30e84d3335792c1ca78273676bcc3773e5525368b153f24a`.
Stopped the daemon, removed temporary files and confirmed Lima `Stopped`.

### Closure — independent §14 review of c2dd555
Git trace controls, D13 and D14 cleared; bb test passed 97 tests / 891 assertions. No blocking regressions. Enhanced Linux evidence completes acceptance.
