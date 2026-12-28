# 007 — Design of `bb act`

[Requirements](requirements.md), [scope](scope.md) and [D1–D7](task-decisions.md)
govern. No new project policy: keep consumer details outside the library
(AGENTS.md) and reuse task 006 for launch. The choices below are local to act.

## One invocation (R1, R9; D1, D5)

Register `hugoduncan.bb-task-lib.act/run` as in scope. `run` supplies the
arguments, host observations and process starter to private `run-task`, then
calls `System/exit` with its result. No options means `{}`. Separate pure
settings and request construction from read-only discovery and launch.
A fixed alias cannot honour per-label overrides.

Treat project settings as unvalidated, argv as opaque data and probe results
as fallible. Before discovery check the map and every supplied setting below,
even if overridden. Default only absent keys. Reject invalid configuration
(including explicit nil) with status 2 on stderr naming the key and expected
form. Ignore unknown keys. Leave native validation and `.actrc` to act.

## Request (R1, R6–R7; D1, D2, D6)

Build one flat vector: fixed prefix, surviving task flags, then **all** original
strings in order, including duplicates and empty strings. No shell, event
insertion or workflow inspection. Act owns implicit push, events, configuration,
job dependencies and CLI errors.

| Setting | Task contribution unless overridden |
|---|---|
| `:platforms` string→string map | One `-P label=image` per entry. Replace, never merge, the default `{"ubuntu-latest" "ghcr.io/catthehacker/ubuntu:act-24.04"}`. `{}` contributes nothing. |
| `:architecture` | `--container-architecture` with any nonblank string verbatim. Only `:native` (default) reads host architecture: aarch64/arm64 → linux/arm64, amd64/x86_64 → linux/amd64, otherwise omit. Reject other keywords. |
| `:network` string | `--network` with that value (default `bridge`). |
| `:pull?` boolean | `--pull=false` by default, `--pull=true` if enabled. |
| `:mount-daemon-socket?` boolean | Default `--container-daemon-socket -`; true removes suppression without choosing a mount. |

Scan once to the option terminator `--`. Skip values of known flags
(`-W -l` is not listing). Do not parse events. Recognise separate and
`=` values, short aliases and attached short values. Collect scalar occurrences
(including `-p`, `--pull` and false) and labels from repeated `-P`/`--platform`
values split at the first `=`. Suppress only matching contributions. Use the last
boolean for each operation flag. Assume unknown flags consume no separate value.
Time and space are linear in argv and mappings. Never buffer child streams.

## Preconditions (R2–R5, R8; D3, D4, D7)

1. A present `:command` must be a nonempty vector of strings. Preserve
   `["mise" "x" "act@0.2.99" "--" "act"]` unchanged. Otherwise prefer PATH
   act, then resolve an installed binary via `mise latest --installed act`
   and version-specific `mise which`. Disable mise auto-install for probes,
   shims and launches; allow installed-version shim fallback only for
   implicit lookup. Trust project wrappers not to install. Never retry
   a chosen prefix. If absent, suggest installing act or configuring `:command`.
2. Informational flags (`--help`, `--list`, `--version`, `--graph` etc.) and
   `--dryrun`, including short forms, skip checkout and daemon checks even
   after an event. Pass explicit host settings through without probing.
3. For execution stay at the project root; let act copy the current tree,
   not a committed snapshot. Refuse linked worktrees before launch: a `.git`
   file points to metadata the runner cannot rely on. On indirection or
   unreadable metadata explain this and suggest a regular clone with the
   intended edits. Never rewrite Git metadata or reconstruct a workspace.
   Leave missing `.git` to act. Assume native flags and workflows do not
   themselves substitute another checkout.
4. `:docker-host` (nonblank string) wins. Otherwise `:runtime` defaults to
   `:auto`, where any nonempty inherited `DOCKER_HOST`, even whitespace,
   binds. Pass binding values unchanged to act for connection; never discover
   alternatives. Unset or empty permits auto discovery. Explicit `:docker` or
   `:podman` ignores inherited host and probes only that runtime. Reject other
   runtimes. Change `DOCKER_HOST` only for children.
5. Auto tries Docker first, then Podman only if Docker is unavailable.
   Inspect the active Docker context without inherited host interference;
   absent context tooling, try `/var/run/docker.sock`. Check availability
   by Docker API ping, not CLI or socket presence. Podman needs no Docker CLI.
   For Linux Podman use `unix://$XDG_RUNTIME_DIR/podman/podman.sock` with an absolute
   runtime directory. For macOS Podman inspect `{{.State}}` for `running` separately,
   then prefix the absolute result of
   `podman machine inspect --format '{{.ConnectionInfo.PodmanSocket.Path}}'`
   with `unix://`. A stopped machine can still report a path. If stopped,
   print only:

   ```text
   Podman machine is not running.
   Start it with: podman machine start
   ```

Bound probe waits, close connections and reap probes privately. Probe errors,
nonzero exits, malformed results and timeouts mean unavailable. Exhausted
discovery, missing tools and refused checkouts give stderr and status 1. Distinguish
runtime installation/startup from socket access/configuration. Name the
prerequisite and advise starting the runtime, checking socket access or
configuring `:docker-host` as applicable. Suggest
`systemctl --user start podman.socket` for Linux Podman. Never run remedies,
change contexts or switch after selection.

## Launch and evidence (R9–R10; D5)

Call `launch/exit-status` once with the request (`:cmd`, `:inherit true`, child
environment), prefix executable as diagnostic name and supplied starter
(`babashka.process/process`). Only start exceptions yield `Could not run …`
and 1. Wait exceptions escape; child output and status pass unchanged,
including wrapper failures.

- `bb test`: inject observations and starters for every branch above, including
  competing endpoints and forbidden calls. Check empty argv, `-j verify`,
  `-W` with spaces and metacharacters, `pull_request -l`, repeated labels,
  false flags, unknown hosts and invalid types. Use fake executables through
  `bb act` to compare literal argv, environment, stdin, raw stdout/stderr and
  statuses (including 7).
- Separately verify real runners, consumer adoption and documentation per
  [implementation.md](implementation.md). Compare runner Git revision and
  edited content with the clone; confirm linked refusal preserves edits.
  On Linux Docker and Apple silicon Podman check listing without runner
  startup, success, deliberate failure and a job with dependencies. Require
  the five consumer commands, both workflow passes and three documentation
  checks in [scope](scope.md#evidence-and-adoption).
  Unavailable environments remain unverified. All three obligations are due
  at implementation, none at design.

Nonblocking: choose latest among inactive mise installations; leave the
probe timeout value to planning. Neither rule affects the child wait.

Ready to plan.
