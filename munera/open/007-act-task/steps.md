# 007 — Implementation checklist

Use [plan.md](plan.md) for dependencies and files and [design.md](design.md)
for exact cases. Run `bb test` for each code slice. Append results to
[implementation.md](implementation.md). For each cited EVIDENCE_OBLIGATION
(original line numbers below), record conditions, commands, expected versus
observed behavior and status or document references. Check the item and
append MET pointing to the evidence only when verified. Record unavailable
checks as unverified with the reason; continue independent work.

## 1. Invocation and defaults

- [x] **1.1** Validate options and argv before any observations. Test every
  known setting including overridden invalid values, non-map, nil, `[]`
  command, blank host, invalid runtime alongside valid host, architecture
  keywords other than `:native`, wrong types and nested NUL. Check status 2,
  corrective diagnostic without values, ignored unknown keys and absence defaults.
  Verify stderr routing through the orchestrator in 4.1.
- [x] **1.2** Scan user argv alone per design Request. Test all bypass flags,
  `pull_request -l`, `push -qh`, `-h=F`, bad booleans even across repeats,
  lone `-W` and `--network`. Contrast execution for `-W -l`, `-l --list=false`
  and `-- -l --pull`. Cover short suffixes, unknowns and consumed `-W --pull`.
- [x] **1.3** Assert exact prefix, task flags and unchanged argv for implicit
  push (empty, `-j verify`, `-W .github/workflows/ci.yml`), explicit events, duplicates and empty arguments.
  Check design defaults, all host aliases and unknown, explicit emulation and
  unfamiliar strings, pull/mount switches, network and safe `=` attachment.
  Test separate/equals overrides, `--pull`, `--pull=false`, `-p=false`,
  daemon socket, consumed and post-`--` flags. Check map replacement including
  `{}`, repeated CLI mappings, surviving labels, ties, `İ` vs `i`, extra `=`
  and preservation without injection of `--no-skip-checkout`.

## 2. Checkout

- [x] **2.1** Implement and test the relocation check. Accept a symbolic-HEAD
  clone and delegate confirmed absence. Refuse parent discovery, different
  `GIT_DIR` at identical HEAD, linked gitfiles, redirected/dangling links,
  absolute `core.worktree` naming today's root, external common directory or
  objects and uncertain reads. Verify edits and metadata unchanged.

## 3. Runtime discovery

- [x] **3.1** Implement selection. Test explicit host over all alternatives, nonempty auto binding
  including whitespace, empty/unset inheritance, forced runtime isolation,
  Docker first, Podman fallback and exhaustion. No probing bindings or
  switching selected endpoints. Check context inspection without inherited
  host, Unix-only candidates and ordered no-tool sockets with invalid bases.
- [x] **3.2** Implement bounded discovery commands and API ping. Use controlled
  tools and Unix listeners for valid, malformed, failed and stalled probes.
  Verify fallback only where permitted, private streams, termination, reaping
  and peer closure with independent test deadlines and unconditional cleanup.
  Reuse the bounded command runner for read-only Git observations and test a
  stalled Git command as an uncertain checkout, before the launch wiring.
- [x] **3.3** Implement and test both Podman paths without Docker CLI. Assert exact
  macOS state then path inspections, running absolute endpoint, stopped R4
  lines versus transitional state. Check Linux rootless listener, invalid
  runtime directory, inaccessible socket, R5 advice and no administration.

## 4. Launch and subprocess proof

- [x] **4.1** Wire `run-task`, including the OS name for Podman discovery. Assert status 2, corrective stderr and zero
  observations or launches on invalid input. Verify the prefix-only executable
  check and the 1.2 cases through a fake starter. Verify bypass
  without Git/runtime probes (explicit host passed), and observe host architecture
  only for unsuppressed `:native`. Verify refusal before daemon
  work, actionable status 1 setup errors and no launch on refusal. Verify one
  `launch/exit-status` call with prefix name, `:inherit true`, exact start
  diagnostic and status 1 versus escaping wait exception and unchanged child
  failure. Check no retries even for an unreachable bound host.
- [x] **4.2** Register both arities via `run` and the repository task. Compare
  repo and consumer `(act/run)`/`(act/run {})` via `bb act --help` with fake PATH act
  without host. Exercise clone execution, literal spaces/metacharacters,
  explicit/inherited/discovered child hosts, unrelated environment, stdin,
  raw stdout/stderr and statuses 0 and 7. Test missing commands, no fallback.
- [x] **4.3** Distinguish PATH, explicit path and wrapper consuming its own
  `--` by records. Compare daemon-free listing, architecture override and fake
  `--help=bad` bytes/status. Check one failing wrapper call, exact missing-tool
  stderr and 127. Record full suite totals.

## 5. Native evidence

- [x] **5.1** EVIDENCE_OBLIGATION (implementation.md:4, R2): compare real
  `--help=bad` stderr and status against native act and across all three
  dispatches using the same binary, invocation, directory and environment.
- [x] **5.2** EVIDENCE_OBLIGATION (implementation.md:5, R3): with a working
  local daemon in auto mode, trace discovery and successful execution with
  empty inherited `DOCKER_HOST`; show empty explicit `:docker-host` gives
  status 2 before discovery or act. Use the same real observation functions
  and starter with call recording around them in `run-task`; capture the
  discovered host at launch. A passing job alone may reflect native discovery.
- [x] **5.3** EVIDENCE_OBLIGATION (implementation.md:1, R8/R10): on Linux
  Docker and Apple silicon Podman record versions, native configuration,
  listing without runner starts (check runtime events), noninteractive default
  success without `.actrc`, deliberate failure and selected job plus `needs`
  execution (check both jobs’ markers). Compare runner Git revision and edit with clone; verify linked
  refusal before launch, nonzero status, regular-clone advice and intact
  host edits and metadata in both layouts.

  - [x] Apple silicon Podman matrix; see implementation.md § 5.3.
  - [x] Linux Docker matrix; see implementation.md § 5.3.

## 6. Adoption and documentation

- [x] **6.1** EVIDENCE_OBLIGATION (implementation.md:2, R10): register in
  Aitiograph `bb.edn` in an ordinary clone with this library resolvable on
  host and in runners. Record `bb act -l`, `bb act push`, `bb act pull_request`,
  `bb act -j verify`, `bb act -W .github/workflows/api-docs.yml` and verify
  both quality checks and API reference workflows actually ran and passed.
- [x] **6.2** EVIDENCE_OBLIGATION (implementation.md:3, R10): update and
  verify library `README.md` prerequisites, registration, examples, runtime
  selection, overrides, worktree limitations, remedies and design guidance
  for D8–D11. Check examples against the task. Add and verify the `bb act`
  recommendation where provided in Project Tooling Setup README and act skill.
  Cite all three locations.

  - [x] Library README guidance and registration smoke check.
  - [x] Project Tooling Setup README and act skill recommendation and verification.
