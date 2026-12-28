# 007 — Run the current project's workflows locally

[Scope](scope.md) and [accepted decisions](task-decisions.md) govern all cases.
Developers and agents need a project-neutral adapter, not a workflow interpreter,
credential manager, service manager or replacement for hosted CI.

## R1 — Invocation (D1, D5)

Support the scope's registration with `hugoduncan.bb-task-lib.act/run` taking
no arguments or one options map. Execute from the consuming project root.
Preserve every argument in order, including identical repetitions and argument
boundaries, without shell interpolation. Leave native configuration, validation and job dependencies to act.

Acceptance: no options and `{}` behave alike. Empty argv, `-j verify` and
`-W .github/workflows/ci.yml` leave the event implicit (native push). Explicit
`push`, `pull_request -l` and other events pass unchanged. Verify a path with
spaces and shell metacharacters remains one literal argument.

## R2 — Executable (D3, D7, D11)

Use act on inherited PATH only when `:command` is omitted. Otherwise require a
nonempty string vector as an opaque executable prefix. Reject invalid shapes
including `[]` under R9. Wrapper arguments may select a version, not supply act
options. Consumers must preserve argument boundaries, operation, flag parsing
and environment through wrappers and shims. Never initiate installation.

Acceptance: preserve the prefix verbatim. Missing executables require installation
or configuration guidance, never fallback. Compare PATH, explicit path and a
transparent wrapper: same listing prerequisites, CLI overrides and native
malformed-boolean diagnostics. Only invocation arguments inform these checks.

## R3 — Runtime selection (D3, D7, D9)

For execution use the explicit `:docker-host` first. Reject nil, empty or
blank explicit values and nonstrings under R9 without discovery. Otherwise `:auto`
(default `:runtime`) honors any nonempty DOCKER_HOST (even whitespace).
If unset or empty, auto tries available Docker before
Podman. Explicit `:docker` or `:podman` selects only that runtime’s endpoint
discovery path. Apply endpoint
changes to children only. Never change contexts or administer services or machines.
Probes and execution may trigger configured socket activation.

Acceptance: verify precedence with competing endpoints, Docker unavailable,
and both unavailable. With a working local daemon, verify that an
empty inherited host permits discovery but an empty project host fails. An unreachable chosen host or unavailable explicit runtime
never causes fallback. `--help`, `-l` and `pull_request -l` reach act without a
running service. `-n` reaches act without additional daemon prerequisites.

## R4 — macOS Podman (D3)

Use the machine inspect command in scope without requiring Docker CLI.

Acceptance: an absolute socket path from a running machine yields `unix://` followed by that path in
child DOCKER_HOST. A stopped machine produces the exact two lines in scope;
no machine is created, started, stopped or reconfigured.

## R5 — Linux Podman (D3, D9)

Support rootless Podman without Docker CLI.

Acceptance: resolve `$XDG_RUNTIME_DIR/podman/podman.sock` as a Unix endpoint. Accept a listening socket that activates the service on demand. Verify no
administrative commands are issued. When unavailable suggest
`systemctl --user start podman.socket` without running it.

## R6 — Runner defaults (D1, D2, D6)

Default image selection must not prompt without `.actrc` (D8).

Acceptance: default argv includes the specified Ubuntu 24.04 mapping, bridge
network, `--pull=false` and `--container-daemon-socket -`. Check all four host
aliases in scope and omission for unknown hosts under `:native`. On Apple silicon, `"linux/amd64"` selects only that architecture. Forward even
unfamiliar nonblank strings unchanged. Reject blank strings, keywords other
than `:native` and other types under R9. A project network string,
`:pull? true` and `:mount-daemon-socket? true` respectively change the network,
enable pulling and remove task-imposed socket suppression.

## R7 — Overrides (D1, D2, D8)

CLI beats project options which beat defaults. Omit conflicting task arguments;
never rewrite user arguments. Project `:platforms` replaces the string-to-string
map; CLI overrides only corresponding labels.

Acceptance: check separate and equals forms for architecture and network,
`--pull`, `--pull=false`, explicit daemon socket and repeated `-P` mappings.
Verify no competing defaults, unrelated labels retained, and `{}` as the
platform map suppresses all task mappings.
With `{}`, preserve CLI mappings if supplied; otherwise allow act to prompt
when native configuration provides none.

## R8 — Source fidelity (D4, D10)

Use the current checkout including local edits. Never modify Git metadata or
substitute source. Preserve `--no-skip-checkout` when supplied and never inject
it. Native checkout overrides (CLI or configuration) and workflow-directed
source changes are outside the runner content guarantee.

Acceptance: under controlled default settings exercise a workflow reading an uncommitted change and running Git
inside the runner. Check revision and edited content against an ordinary clone
and a linked worktree. If the linked checkout cannot be supported, refuse with
a nonzero status, explain the limitation and suggest a regular clone with the
intended edits. Verify edits remain intact.

## R9 — Failures and lifecycle (D5)

Report setup failures on stderr with nonzero status. Distinguish invalid task
configuration, missing executable, unavailable runtime and unavailable Podman
socket. Identify the offending setting and explain how to correct it. For missing or
unavailable prerequisites give an installation, configuration or startup remedy
including the platform-specific guidance in R4–R5 where applicable.

Acceptance: reject unsupported runtime values and wrong option types before
launch. Exercise each missing prerequisite. Apply task 006's launch rule from
scope: failed start gives status 1; wait exceptions propagate. Inherit stdin,
stdout and stderr. Verify exact child output and status for success and failure, without retries or reclassification.

## R10 — Evidence and adoption (D5)

Acceptance: cover R1–R9 adapter behavior with `bb test` without installed act or
services. Separately record real Linux Docker and Apple silicon Podman results:
list without runner startup, success, deliberate failure, selected job with
dependencies and R8 checks. Complete the five Aitiograph commands, both workflow
passes and all three documentation updates in scope. Report unavailable environments as unverified, not passes.
Record native configuration conditions for source checks. Document possible
image prompts after replacement, socket activation and how native checkout
options (including in `.actrc`) can exclude edits from a successful run.
