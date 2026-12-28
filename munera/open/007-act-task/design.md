# 007 — Design of `bb act`

[Requirements](requirements.md), [scope](scope.md) and [D1–D7](task-decisions.md)
govern. Keep consumer details outside the library (AGENTS.md).

## One invocation (R1, R9; D1, D5)

Register `hugoduncan.bb-task-lib.act/run` as in scope. `run` supplies original
argv, project options (omitted → `{}`), host observations and process starter
to private `run-task`, then calls `System/exit` with its result. Separate pure
settings and request construction from read-only discovery and launch.

Before discovery validate the options map and every recognised setting even
if overridden. Default only absent keys; ignore unknown keys. Reject invalid
values including nil with status 2 and stderr naming the key and expected
form. For a non-map name the options argument and require a map.

## Request (R1, R6–R7; D1, D2, D6)

Run from the consuming project root. Build one flat vector: fixed prefix,
surviving task flags, then **all** original strings unchanged in order,
including duplicates and empty strings. No shell.
Act owns events (including implicit push), workflows, `.actrc` and CLI errors.

| Setting | Task contribution unless overridden |
|---|---|
| `:platforms` string→string map | Replace `{"ubuntu-latest" "ghcr.io/catthehacker/ubuntu:act-24.04"}` entirely. Emit `-P label=image` per surviving entry; `{}` contributes nothing. |
| `:architecture` | `--container-architecture` with a nonblank string verbatim. Only `:native` (default) reads host architecture: aarch64/arm64 → linux/arm64, amd64/x86_64 → linux/amd64, otherwise omit. Reject other keywords. |
| `:network` string | `--network` with that value (default `bridge`). |
| `:pull?` boolean | `--pull=false` by default, `--pull=true` if enabled. |
| `:mount-daemon-socket?` boolean | Default `--container-daemon-socket -`; true removes suppression without choosing a mount. |

Overrides and operation classification share act 0.2.99 root flag arities,
aliases and pflag boundaries. Scan across positionals until an unconsumed `--`.
Read short clusters left to right. A value-taking flag consumes `=value`, the
remaining short suffix or the next token even if flag-shaped (`-W -l`). Unknown
flags consume no separate value. Bare booleans mean true; `=value` follows Go
`strconv.ParseBool` (including `-h=F`). Last boolean per flag wins.

Any matching scalar occurrence (including `-p=false`) suppresses its task flag.
Project and repeated `-P`/`--platform` values establish mappings only
with exactly one `=`. Compare labels by Go `strings.ToLower`, without rewriting
values or validating images. CLI suppresses every matching task mapping; among colliding
project keys the lexicographically greatest original label wins regardless of
iteration order. Time and space are linear in argv and mappings.

## Preconditions (R2–R5, R8; D3, D4, D7)

1. Preserve explicit `:command` (nonempty vector of strings). Check its
   executable by path or PATH before launch. For `mise x act@VERSION -- act`
   require an executable from `mise which act --tool act@VERSION` for the
   exact pin and matching resolution inside that prefix before launching
   act. Disabling installation alone permits PATH fallback. Never substitute.
   Trust other wrappers not to install.

   Without `:command` prefer PATH act. Count a mise shim only when its active
   executable resolves; otherwise use `mise latest --installed act` then
   version-specific `mise which`. Empty output means unavailable even on
   success. Launch the resolved binary.

   Disable mise auto-install and shim fallback throughout. Never retry.
   For either path, report missing or unconfirmed executables and suggest
   installation or correcting `:command`.
2. Skip checkout and daemon checks if any of `--help`, `--version`, `--list`,
   `--graph`, `--validate`, `--bug-report`, `--man-page`, `--list-options` or
   `--dryrun` is true (`push -qh` includes help). Pass explicit hosts unprobed.
3. For execution let act copy the edited tree. Check effective Git
   metadata including `GIT_DIR` and parent discovery even without root `.git`.
   Distinguish confirmed absence (delegate to act) from failed observation.
   Refuse external metadata, `.git` indirection (including linked worktrees
   and dangling links) or unreadable/uncertain metadata before launch. Explain
   why and suggest a regular clone with intended edits. Never rewrite metadata
   or reconstruct a workspace.
4. Nonblank string `:docker-host` binds first. Otherwise `:runtime` defaults to
   `:auto`, where nonempty inherited `DOCKER_HOST` (even whitespace) binds.
   Pass bindings unchanged without discovery. Otherwise auto tries available
   Docker before Podman. Explicit `:docker` or `:podman` ignores inherited host
   and discovers only that runtime. Reject other runtimes. Set child
   `DOCKER_HOST` to the bound or selected endpoint.
5. Inspect active Docker context without inherited host interference. Without
   context tooling consider conventional local sockets such as `/var/run/docker.sock`,
   `$XDG_RUNTIME_DIR/docker.sock` and `$HOME/.docker/run/docker.sock` where defined.
   Unsupported transports or missing child prerequisites mean unavailable.
   Context-only TLS credentials cannot establish availability; never manage
   credentials.
6. Podman needs no Docker CLI. On Linux use `unix://$XDG_RUNTIME_DIR/podman/podman.sock`
   with absolute runtime directory. On macOS inspect `{{.State}}` separately;
   only for `running` prefix the absolute socket path from scope's inspect
   command with `unix://`. Only confirmed stopped gets exactly R4's two lines;
   starting or unknown means ordinary unavailability.

For either discovery path, availability requires a Docker API ping using act's
prospective connection settings, subject to the activation decision below.
Bound probe waits, close connections and reap probes privately. Errors, nonzero
exits, malformed results and timeouts mean unavailable. Exhausted discovery,
missing tools and refused checkouts give stderr and status 1. Distinguish runtime
installation/startup from socket access/configuration; give R9 remedies including
`systemctl --user start podman.socket` for Linux Podman. Never run remedies,
change contexts or switch after selection.

## Launch and evidence (R9–R10; D5)

Override only child environments; preserve unrelated variables.
Call `launch/exit-status` once with the request (`:cmd`, `:inherit true`,
child environment), prefix executable as diagnostic name and supplied starter
(`babashka.process/process`). Only start exceptions yield `Could not run …`
and 1. Wait exceptions escape; streams and status pass unchanged, including
wrapper failures.

- `bb test`: cover R1–R9, every branch, competing endpoints and forbidden calls. Test
  pure transformations directly; inject observations and starters at effectful
  boundaries. Run fake executables through `bb act` in a controlled consumer
  directory with `--help` and synthetic `:docker-host` to bypass checkout
  and service checks. Compare literal
  argv, environment, stdin, raw stdout/stderr and statuses including 7.
- Separately meet all three [implementation obligations](implementation.md).
  Exercise an actual `needs` edge on both runtimes; Aitiograph's independent
  `verify` cannot demonstrate dependency execution. Adoption needs an ordinary
  clone and library revision containing the task, separate from linked refusal
  evidence. Unavailable environments remain unverified.

Planning awaits [scope decisions](design-steps.md) on empty platform setup,
socket activation and native checkout substitution. Probe timeouts never limit
the act wait.
