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

## 7. Assessment — Blocking and Material

- [x] Blocking `review-task-implementation-01` — Refuse filter-only remotes and promisor pack markers before discovery.
- [x] Blocking `task-test-review-01` — Exercise missing Git with and without a clone, retaining Git-free bypass.
- [x] Material `review-task-implementation-02` — Diagnose missing Git with installation and PATH advice.
- [x] Material `code-shaper-U4-01` — Separate the Git prerequisite from uncertain checkout observations.
- [x] Material `review-task-implementation-03` — Ignore unknown keys regardless of options comparator.
- [x] Material `code-shaper-U4-02` — Check prohibited metadata during the non-following walk.
- [x] Material `review-task-implementation-04` — Reject forbidden HTTP controls; preserve fallback and binding.
- [x] Material `code-shaper-U5-01` — Bound reason and value characters while retaining tabs.
- [x] Material `task-test-review-02` — Reject Linux tool lookups and inspections on both socket outcomes.
- [x] Material `test-shaper-U7-01` — Observe no administration during real rootless API probes.

## 8. Assessment — Advisory

- [x] Advisory `code-shaper-U1-01` — Collect recognised entries before keyword lookup.
- [x] Advisory `review-task-implementation-06` — Exclude descendant lookups through objects and info links.
- [x] Advisory `review-task-implementation-11` — Forbid even ignored commands with a valid runtime directory.
- [x] Advisory `task-test-review-04` — Accept explicit :native as well as omission.
- [x] Advisory `review-task-implementation-13` — Check corrective meaning and confidentiality, not prose.
- [x] Advisory `task-test-review-03` — Require the actual offending option before observations.
- [x] Advisory `test-shaper-U1-01` — Match invalid inputs to their own guidance.
- [x] Advisory `test-shaper-U8-01` — Reject swapped task diagnostics.
- [x] Advisory `task-test-review-05` — Distinguish independent bypass flags and consumed separators.
- [x] Advisory `test-shaper-U2-01` — Contrast -W -- -l with an actual delimiter.
- [x] Advisory `code-shaper-U2-01` — Explain short flag operands and verify -qW -l.
- [x] Advisory `test-shaper-U2-02` — Launch malformed bypasses without host bindings.
- [x] Advisory `review-task-implementation-07` — Verify pull and scalar overrides independently.
- [x] Advisory `task-test-review-06` — Keep pull and socket settings on isolated network override.
- [x] Advisory `test-shaper-U3-01` — Verify pull alone retains socket suppression.
- [x] Advisory `test-shaper-U3-02` — Check isolated CLI contributions with literal argv.
- [x] Advisory `task-test-review-07` — Keep original Zulu spelling and order.
- [x] Advisory `test-shaper-U3-03` — Sort Zulu before alpha, not by folded labels.
- [x] Advisory `code-shaper-U3-01` — Share effective architecture selection in request building.
- [x] Advisory `code-shaper-U8-01` — Gate host detection on the shared architecture decision.
- [x] Advisory `code-shaper-U9-01` — Preserve architecture precedence through wrapper dispatch.
- [x] Advisory `code-shaper-U10-01` — Preserve native and explicit architecture workflow requests.
- [x] Advisory `review-task-implementation-08` — Refuse a redirected GIT_INDEX_FILE.
- [x] Advisory `task-test-review-08` — Verify external index and linked objects with snapshots.
- [x] Advisory `test-shaper-U4-01` — Exercise selection of origin/.git/index.
- [x] Advisory `test-shaper-U4-03` — Refuse an independent refs/heads/redirect link.
- [x] Advisory `code-shaper-U4-03` — Check index path independently of Git directory selection.
- [x] Advisory `task-test-review-09` — Verify prefix-only executable lookup on bypass and refusal.
- [x] Advisory `test-shaper-U4-02` — Forbid discovery lookups on checkout refusal.
- [x] Advisory `test-shaper-U8-02` — Assert complete lookup lists before launch.
- [x] Advisory `test-shaper-U9-01` — Reject lookup of opaque prefix arguments.
- [x] Advisory `review-task-implementation-09` — Bound retained command output during inspection.
- [x] Advisory `code-shaper-U5-02` — Drain both streams and reap sustained writers.
- [x] Advisory `review-task-implementation-10` — Verify exact capture and HTTP limits.
- [x] Advisory `task-test-review-10` — Accept each limit and reject one byte more.
- [x] Advisory `test-shaper-U5-01` — Cover both streams and complete header blocks including CRLF.
- [x] Advisory `test-shaper-U5-02` — Distinguish two-second deadlines from five seconds.
- [x] Advisory `task-test-review-11` — Exclude an omitted inherited sentinel from inspection.
- [x] Advisory `code-shaper-U5-03` — Separate synchronous exchange from socket lifetime and deadline.
- [x] Advisory `task-test-review-12` — Stop at the first of three reachable sockets.
- [x] Advisory `test-shaper-U6-01` — Stop at the XDG socket before a reachable home socket.
- [x] Advisory `review-task-implementation-12` — Check both real remedies on automatic exhaustion.
- [x] Advisory `task-test-review-13` — Verify actionable Docker and machine socket errors.
- [x] Advisory `test-shaper-U6-02` — Check startup, access or configuration guidance for Docker.
- [x] Advisory `test-shaper-U7-02` — Verify both machine failure traces before reset.
- [x] Advisory `task-test-review-14` — Require FreeBSD binding advice without probes.
- [x] Advisory `test-shaper-U10-02` — Check the entire empty-host rootless context trace.
- [x] Advisory `code-shaper-U6-01` — Separate Docker candidate acquisition from ordered pings.
- [x] Advisory `code-shaper-U6-02` — Supply current discovery observations to both paths.
- [x] Advisory `code-shaper-U7-01` — Verify forced and fallback Podman substitutions on both OS paths.
- [x] Advisory `task-test-review-15` — Verify repository cwd, unset host and sentinel.
- [x] Advisory `test-shaper-U8-03` — Compare registration environments alongside argv and streams.
- [x] Advisory `task-test-review-16` — Distinguish start failure from identical escaping wait exception.
- [x] Advisory `test-shaper-U6-03` — Check one bound request per exceptional path.
- [x] Advisory `review-task-implementation-14` — Check bypass host absence independent of map representation.
- [x] Advisory `test-shaper-U10-01` — Fixture only: add independent job emitting native-independent-ok.
- [x] Advisory `review-task-implementation-16` — Distinguish preloading and forced refresh.
- [x] Advisory `review-task-docs-01` — Explain --pull=false without promising offline operation.
- [x] Advisory `review-task-docs-02` — Explain validation before precedence and observations.
- [x] Advisory `review-task-docs-03` — Distinguish scalar and platform precedence.
- [x] Advisory `review-task-docs-04` — Qualify checkout and runtime checks by operation.
- [x] Advisory `review-task-docs-05` — Explain endpoint discovery and Podman prerequisites.
- [x] Advisory `review-task-docs-06` — Explain per-probe deadlines versus launch.
- [x] Advisory `review-task-docs-07` — Explain conservative checkout refusal conditions.
- [x] Advisory `review-task-docs-08` — Explain checkout steps and local source visibility.
- [x] Advisory `review-task-docs-09` — Explain runner-visible Babashka dependencies.
- [x] Advisory `review-task-docs-10` — Document lookup, start, child and wait failures.

## 9. Held — Advisory (locations at 6d26cb1)

- [x] Advisory `review-task-implementation-05`: D12 accepted. Numeric operands retain execution checks; regression cases cover both reported options.
- [ ] Advisory `review-task-implementation-15` — plan.md:87–92, fixtures/native.yml:12–18,
  implementation.md:180–184,257–261 lack committed marker baselines; historical
  disposable clones cannot supply them. Next step 5.3 on Apple silicon Podman
  and Linux Docker: append `git show HEAD:marker.txt` (must differ from
  `native-local-edit`), host working marker and unrestricted and `-j verify`
  outputs (all three `native-local-edit`), matching HEAD and intact snapshots.
- [ ] Advisory `task-test-review-17` — matching edits alone in implementation.md:180–184,257–261
  do not distinguish committed content from an edit (plan.md:87–92,
  fixtures/native.yml:12–18). Historical baselines cannot be inferred. Next
  step 5.3 on Apple silicon Podman and Linux Docker: append `git show HEAD:marker.txt`
  distinct from `native-local-edit`, host working marker and both unrestricted
  and `-j verify` runner markers equal to that edit, matching HEAD and unchanged snapshots.
- [ ] Advisory `test-shaper-U10-01` (native execution only) — fixtures/native.yml:3–18,
  steps.md:90–96 and implementation.md:175–176,252–253 previously had only
  prerequisite and verify, so exclusion is unproven. Next step 5.3 on Apple
  silicon Podman and Linux Docker: run `-W .github/workflows/matrix.yml`
  with and without `-j verify`. Require `native-independent-ok` only without
  selection; both must show `native-need-ok`, matching host and runner HEAD
  and `native-local-edit`. Append real outcomes or mark unavailable platforms
  unverified; fixture structure and argv tests cannot establish this.

## 10. Assessment — Mechanical

- [x] Mechanical `test-shaper-U1-02` — Label non-map and nested NUL cases.
- [x] Mechanical `test-shaper-U4-04` — Label both root link destinations.
- [x] Mechanical `test-shaper-U5-05` — Distinguish malformed and inaccessible Docker candidates.
- [x] Mechanical `test-shaper-U6-04` — Label explicit and inherited binding cases.
- [x] Mechanical `test-shaper-U6-05` — Label absent and empty host discovery.
- [x] Mechanical `test-shaper-U7-03` — Identify each machine state for error and trace checks.
- [x] Mechanical `test-shaper-U5-04` — Reuse the shared probe configuration.
- [x] Mechanical `code-shaper-U5-04` — Move runtime-probes before Docker context coverage.
- [x] Mechanical `code-shaper-U6-04` — Eliminate duplicate Docker test observations.
- [x] Mechanical `code-shaper-U4-04` — Use if for the two configuration branches.
- [x] Mechanical `code-shaper-U4-05` — Rename the private checkout-refusal-reason helper.
- [x] Mechanical `code-shaper-U6-03` — Name bound-host and alias injected callbacks.
- [x] Mechanical `review-task-implementation-17` — Remove the extra Java import blank line.
- [x] Mechanical `task-test-review-18` — Keep Java imports contiguous.
- [x] Mechanical `test-shaper-U5-06` — Align ProcessHandle and java.net imports.
- [x] Mechanical `review-task-docs-11` — Align the workflow example comment.

## 11. Assessment at d8c7fbf — substantive corrections

- [x] Blocking `review-task-implementation-U4-01` — Refuse custom-basename promisor packs before discovery; verify real archive pack, index and marker.
- [x] Material `review-task-implementation-U4-02` — Strip Git tracing only for observations; verify snapshots, mismatches and child environment.
- [x] Material `review-task-implementation-U5-01` — Reject invalid and conflicting HTTP content lengths before binding.
- [x] Material `task-test-review-U4-01` — Contrast matching effective paths with failed isolated checkout discovery.
- [x] Advisory `test-shaper-U4-01` — Prove the isolated comparison independently necessary.
- [x] Advisory `review-task-implementation-U1-01` — Accept punctuation around complete setting keywords.
- [x] Advisory `test-shaper-U1-01` — Distinguish setting subjects from allowed values.
- [x] Advisory `task-test-review-U1-01` — Allow boolean choices without permitting input disclosure.
- [x] Advisory `test-shaper-U1-02` — Discriminate boolean guidance from quoted, raw and numeric echoes.
- [x] Advisory `test-shaper-U1-03` — Reject later non-string command and platform entries.
- [x] Advisory `code-shaper-U1-01` — Keep nested NUL traversal with validation.
- [x] Advisory `U1-CS-01` — Supply collection string extractors and retain a scalar default.
- [x] Advisory `task-test-review-U2-01` — Distinguish accepted 1 from malformed boolean conversion.
- [x] Advisory `test-shaper-U2-01` — Contrast True and false in both repeat orders.
- [x] Advisory `task-test-review-U2-02` — Prove cache port consumes -l.
- [x] Advisory `test-shaper-U2-02` — Contrast an appended independent --list.
- [x] Advisory `code-shaper-U2-02` — Separate boolean arity and enforce the bypass subset.
- [x] Advisory `review-task-implementation-U3-01` — Suppress enabled project pulling with --pull=false.
- [x] Advisory `test-shaper-U3-02` — Check both false spellings against true.
- [x] Advisory `task-test-review-U3-01` — Give attached --platform an independent match.
- [x] Advisory `test-shaper-U3-01` — Give separate -P an independent match.
- [x] Advisory `code-shaper-U3-02` — Extract simple code-point lowercase from mapping eligibility.
- [x] Advisory `task-test-review-U4-02` — Refuse alternate objects despite matching paths.
- [x] Advisory `test-shaper-U4-02` — Exercise canonical http-alternates unconditionally.
- [x] Advisory `code-shaper-U4-06` — Handle absent path/config observations without exceptions.
- [x] Advisory `code-shaper-U4-07` — Isolate the single non-following walk before canonical lookups.
- [x] Advisory `task-test-review-U5-01` — Supply readable input to the enclosing process.
- [x] Advisory `task-test-review-U5-02` — Capture both full streams in one command.
- [x] Advisory `test-shaper-U5-01` — Distinguish independent budgets from a shared limit.
- [x] Advisory `review-task-implementation-U5-02` — Check only the overflow retention ceiling.
- [x] Advisory `task-test-review-U5-03` — Permit detection without storing the extra byte.
- [x] Advisory `task-test-review-U5-04` — Observe real automatic fallback with controlled tooling and two Unix listeners.
- [x] Advisory `code-shaper-U5-06` — Check the terminator locally and convert the completed block once.
- [x] Advisory `review-task-implementation-U6-01` — Exhaust Docker with invalid socket bases.
- [x] Advisory `task-test-review-U6-01` — Verify only the system socket is tried.
- [x] Advisory `test-shaper-U6-01` — Remove early success masking invalid bases.
- [x] Advisory `code-shaper-U6-05` — Check the complete invalid-base trace and advice.
- [x] Advisory `task-test-review-U6-02` — Separate available Docker tooling from nil inspection.
- [x] Advisory `test-shaper-U6-03` — Verify no ping after unavailable inspection.
- [x] Advisory `review-task-implementation-U6-02` — Allow reordered, multiline Docker guidance.
- [x] Advisory `test-shaper-U6-02` — Reject Podman-only guidance mentioning :docker-host.
- [x] Advisory `review-task-implementation-U7-01` — Check Podman tooling and machine guidance by meaning.
- [x] Advisory `task-test-review-U7-02` — Require an actionable indeterminate-state remedy.
- [x] Advisory `test-shaper-U7-01` — Reject stopped advice for unconfirmed states.
- [x] Advisory `code-shaper-U7-02` — Ignore plausible state or path from unsuccessful inspection.
- [x] Advisory `test-shaper-U8-01` — Record missing lookup on push and bypass before prerequisites.
- [x] Advisory `task-test-review-U8-01` — Refuse checkout even with a bound host.
- [x] Advisory `review-task-implementation-U8-01` — Accept equivalent missing-program diagnoses.
- [x] Advisory `review-task-implementation-U9-01` — Preserve actionable missing executable guidance in dispatch.
- [x] Advisory `task-test-review-U8-02` — Check named executable, absence and remedy independently.
- [x] Advisory `task-test-review-U9-02` — Keep dotted paths intact in the missing-program diagnosis.
- [x] Advisory `test-shaper-U8-02` — Reject incomplete or wrong runner identities.
- [x] Advisory `test-shaper-U9-01` — Do not identify the missing executable from the remedy.
- [x] Advisory `code-shaper-U8-02` — Extract pure request assembly while retaining lazy observation and single launch.
- [x] Advisory `review-task-docs-12` / `U1-review-task-docs-01` — Explain recognised keywords, ignored keys and omission versus nil.
- [x] Advisory `review-task-docs-13` / `U1-review-task-docs-02` / `U9-01` — Explain collection shapes and path or PATH lookup.
- [x] Advisory `review-task-docs-14` / `U3-01` — Explain eligible mappings, simple lowercase, ties and literal emission.
- [x] Advisory `review-task-docs-15` / `U3-02` / `U11-02` (initial) — Distinguish removing suppression from choosing a mount.
- [x] Advisory `review-task-docs-16` / `U4-review-task-docs-01` / `U4-review-task-docs-02` — Explain inherited Git selections and filesystem links versus symbolic HEAD.
- [x] Advisory `review-task-implementation-U11-01` / `review-task-docs-17` / `U5-01` / `U11-01` (both examinations) — Qualify deadlines and explain stream and complete-header limits.
- [x] Advisory `review-task-docs-18` / `U6-01` — Explain context exclusivity and no-CLI Docker order.
- [x] Advisory `review-task-docs-19` / `U7-01` — Explain Podman platform limits and explicit bindings.
- [x] Advisory `review-task-docs-20` / `U8-DOC-01` — Distinguish enabled flags from consumed, disabled and post-delimiter tokens.
- [x] Advisory `review-task-docs-21` / `U11-02` (retry) — Explain native numeric validation after adapter setup.

## 12. Held — Advisory (locations at d8c7fbf; current status of §9 included)

- [x] `code-shaper-U5-05`: D14 retains synchronous reaping; see implementation log.

Step 5.3 Linux Docker evidence below is blocked: only a stopped `fslice-test`
VM and no host Docker CLI were recorded (`implementation.md:331–347`). Enhanced
Apple silicon Podman passed both contrasts; historical E1 MET at line 269 stands.
For **each** Linux item, append evidence in `implementation.md` from the same
controlled ordinary clone, native configuration and `fixtures/native.yml`:
record `git rev-parse HEAD`, `git show HEAD:marker.txt` distinct from working
`native-local-edit`, then `bb act -W .github/workflows/matrix.yml` and the same
command with `-j verify`. Require exit 0, `native-need-ok`, `native-head=` matching
host HEAD and `native-edit=native-local-edit` in both, `native-independent-ok`
only unrestricted. Compare pre/post clone `.git` files including linked metadata,
linked `.git` pointer and both working markers; all must be unchanged.

- [ ] Advisory `review-task-implementation-U10-01` — `plan.md:87–92`, `fixtures/native.yml:12–18`, `implementation.md:257–261`: historical Linux edit lacks a committed baseline. Record the Linux marker contrast above.
- [ ] Advisory `task-test-review-U10-01` — same plan, fixture and Linux record: matching edits could be committed content. Verify both runners against the distinct committed marker above.
- [ ] Advisory `test-shaper-U10-01` (marker contrast) — `fixtures/native.yml:12–18`, `implementation.md:257–261,331–347`: Podman cannot prove Linux edit fidelity. Append both Linux marker results above.
- [ ] Advisory `review-task-implementation-15` (§9) — `plan.md:87–92`, `implementation.md:180–184,257–261,331–347`: historical baselines cannot be recovered. Supply the remaining enhanced Linux marker observations above.
- [ ] Advisory `task-test-review-17` (§9) — `fixtures/native.yml:12–18`, `implementation.md:257–261,331–347`: historical Linux HEAD and edit alone do not prove copy of uncommitted content. Verify the Linux baseline, edits and snapshots above.
- [ ] Advisory `review-task-implementation-U10-02` — `steps.md:90–96,216–223`, `fixtures/native.yml:3–22`, `implementation.md:251–253`: historical Linux ran a two-job fixture. Verify unrestricted-only independent output in the enhanced Linux pair above.
- [ ] Advisory `task-test-review-U10-02` — `implementation.md:175–176,251–253,331–347`, `fixtures/native.yml:3–22`: running every original job was indistinguishable from selection. Verify the Linux dependency and exclusion contrast above.
- [ ] Advisory `test-shaper-U10-01` (native exclusion, §9) — `act_test.clj:542–552`, `fixtures/native.yml:3–22`, `implementation.md:331–347`: argv and Podman do not prove Linux selection. Record both Linux runs above with the existing needs edge and independent job.
- [ ] Advisory independent recheck (existing record, no new ID) — `implementation.md:349–356`, `steps.md` §§7–8 and `mementum/state.md:77`: implementation checks are not independent clearance. The responsible verification stage must independently check relocation, link and case safety, diagnostic identity, equivalent advice and confidentiality, D12 numeric cases and all current corrections and evidence.

## 13. Mechanical corrections on 6c1bcb5

- [x] Mechanical `task-test-review-U1-02` — Remove standalone diagnostic helper tests after discrimination checks.
- [x] Mechanical `task-test-review-U4-04` — Remove standalone Git and executable helper controls; retain production-facing tests.
- [x] Mechanical `test-shaper-U1-05` — Label pre-observation validation by argument vector and settings.
- [x] Mechanical `test-shaper-U8-03` — Distinguish invalid host and invalid runtime cases.
- [x] Mechanical `test-shaper-U3-03` — Identify both complete workflow commands by argv.
- [x] Mechanical `test-shaper-U11-01` — Label unrestricted versus selected workflow argv, not native evidence.
- [x] Mechanical `test-shaper-U5-02` — Use concise acceptance and rejection labels for the two header sizes.
- [x] Mechanical `code-shaper-U5-07` — Name the 8192-byte complete-header limit.
- [x] Mechanical `test-shaper-U6-04` — Label four socket partitions by bases and reachability.
- [x] Mechanical `test-shaper-U6-05` — Identify all four Docker replies for selection and peer assertions.
- [x] Mechanical `task-test-review-U7-03` — Require the literal systemd unit separator.
- [x] Mechanical `test-shaper-U7-02` — Reject a wildcard substitute for the dot in podman.socket.
- [x] Mechanical `test-shaper-U9-02` — Check missing-program meaning once, retaining exact identity and corrective advice.
- [x] Mechanical `review-task-implementation-U11-02` — Reconcile enhanced Podman versus pending Linux evidence in state.md.
- [x] Mechanical `code-shaper-U11-01` — Remove stale structural-only assertion and preserve pending recheck.
- [x] Mechanical `review-task-implementation-U11-03` — Update scope and design decision references to include D12.
- [x] Mechanical `code-shaper-U11-02` — Verify the two displayed ranges changed without behaviour or link changes.

## 14. Bounded recheck

D13 supersedes wording-flexibility criteria in §§11,13. Their checks record
implementation, not clearance. Independently verify returned Git U4-02 and
Docker, Podman and executable diagnostics (including mechanical U9-02), D14,
existing guarantees and diff regressions. Block on demonstrated violations or
missing evidence, not stylistic alternatives or speculative extensions.
