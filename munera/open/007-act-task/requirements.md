# 007 — Run the current project's workflows locally

[Scope](scope.md) and [accepted decisions](task-decisions.md) govern all cases.
Developers and agents need a project-neutral adapter, not a workflow interpreter,
credential manager, service manager or replacement for hosted CI.

## R1 — Invocation (D1, D5)

Support the scope's registration with `hugoduncan.bb-task-lib.act/run` taking
no arguments or one options map. Execute from the consuming project root.
Preserve user argv as an ordered sequence of distinct values without shell
interpolation. Leave native configuration, validation and job dependencies to act.

Acceptance: no options and `{}` behave alike. Empty argv, `-j verify` and
`-W .github/workflows/ci.yml` leave the event implicit (native push). Explicit
`push`, `pull_request -l` and other events pass unchanged. Verify a path with
spaces and shell metacharacters remains one literal argument. No `:default-event`.

## R2 — Executable (D3)

Use an explicit nonempty `:command` vector of strings as a fixed prefix; otherwise
prefer act on PATH then an already installed act via mise. Never initiate installation.

Acceptance: with both available choose PATH; without PATH act use installed mise
act. Preserve the pinned command example in scope verbatim. A broken explicit
command never selects another executable. Missing prerequisites follow R9.

## R3 — Runtime selection (D3)

For execution use the explicit `:docker-host` string first. Otherwise `:auto`
(default `:runtime`) honors DOCKER_HOST, then tries available Docker before
Podman. Explicit `:docker` or `:podman` selects only that runtime. Apply endpoint
changes to children only. Do not change contexts or service state.

Acceptance: verify precedence with competing endpoints, Docker unavailable,
and both unavailable. An unreachable chosen host or unavailable explicit runtime
never causes fallback. `--help`, `-l` and `pull_request -l` reach act without a
running service. `-n` reaches act without additional daemon prerequisites.

## R4 — macOS Podman (D3)

Use the machine inspect command in scope without requiring Docker CLI.

Acceptance: an absolute socket path yields `unix://` followed by that path in
child DOCKER_HOST. A stopped machine produces the exact two lines in scope;
no machine is created, started, stopped or reconfigured.

## R5 — Linux Podman (D3)

Support rootless Podman without Docker CLI.

Acceptance: resolve `$XDG_RUNTIME_DIR/podman/podman.sock` as a Unix endpoint;
an explicit socket wins. When the service is unavailable suggest
`systemctl --user start podman.socket` without running it.

## R6 — Runner defaults (D1, D2)

Supply the scope's runner settings non-interactively without `.actrc`.

Acceptance: default argv includes the specified Ubuntu 24.04 mapping, bridge
network, `--pull=false` and `--container-daemon-socket -`. Check all four host
aliases in scope and omission for unknown hosts under `:native`. Explicit
architecture strings or keywords allow emulation. A project network string,
`:pull? true` and `:mount-daemon-socket? true` respectively change the network,
enable pulling and remove task-imposed socket suppression.

## R7 — Overrides (D1, D2)

CLI beats project options which beat defaults. Omit conflicting task arguments;
never rewrite user arguments. Project `:platforms` replaces the string-to-string
map; CLI overrides only corresponding labels.

Acceptance: check separate and equals forms for architecture and network,
`--pull`, `--pull=false`, explicit daemon socket and repeated `-P` mappings.
Verify no competing defaults, unrelated labels retained, and `{}` as the
platform map suppresses all task mappings.

## R8 — Source fidelity (D4)

Use the current checkout including local edits. Never modify Git metadata or
reconstruct the workspace to accommodate an external gitdir.

Acceptance: exercise a workflow reading an uncommitted change and running Git
inside the runner. Check revision and edited content against an ordinary clone
and a linked worktree. If the linked checkout cannot be supported, refuse with
a nonzero status, explain the limitation and suggest a regular clone with the
intended edits. Never silently run another revision. Verify edits remain intact.

## R9 — Failures and lifecycle (D5)

Report setup failures on stderr with nonzero status. Distinguish invalid task
configuration, missing executable, unavailable runtime and unavailable Podman
socket. Give the offending setting or installation, configuration or startup remedy.

Acceptance: reject unsupported runtime values and wrong option types before
launch. Exercise each missing prerequisite. Apply task 006's launch rule from
scope: failed start gives status 1; wait exceptions propagate. Inherit stdin,
stdout and stderr. Verify exact child output and status for success and failure
(including status 7), without retries or reclassification.

## R10 — Evidence and adoption (D5)

Acceptance: cover R1–R9 adapter behavior with `bb test` without installed act or
services. Separately record real Linux Docker and Apple silicon Podman results:
list without runner startup, success, deliberate failure, selected job with
dependencies and R8 checks. Complete the five Aitiograph commands, both workflow
passes and all three documentation updates in scope. Keep consumer details out
of library logic. Report unavailable environments as unverified, not passes.
