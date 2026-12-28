# 007 — Design of `bb act`

[Requirements](requirements.md), [scope](scope.md) and [D1–D10](task-decisions.md)
govern. Keep consumer details outside the library (AGENTS.md).

## One invocation (R1, R9; D1, D5)

Register `hugoduncan.bb-task-lib.act/run` per scope. Pass argv, options
(default `{}`), observation functions and starter to private `run-task`;
`System/exit` with its status. Separate pure settings and request construction
from on-demand read-only discovery and launch.

Before discovery validate the map and all recognised settings, even overridden.
Default only absent keys; ignore unknowns. Reject nil, wrong forms and embedded
NUL (unrepresentable in argv/environment), including command entries and
platform keys/values. Return 2; on stderr name the setting or options argument
and specify the required form or NUL removal without echoing values.

## Request (R1, R6–R7; D1, D2, D6)

From the project root, use one flat vector without a shell: fixed prefix,
surviving task flags, then original argv unchanged (order, duplicates,
empty strings). Act owns implicit push, events, workflows, `.actrc` and CLI
errors. Attach variable values with `=` to prevent generated trust switches
like `--trust-project-actrc`.

| Setting | Task contribution unless overridden |
|---|---|
| `:platforms` string→string map | Replace `{"ubuntu-latest" "ghcr.io/catthehacker/ubuntu:act-24.04"}` entirely. Emit `--platform=label=image` per surviving entry; `{}` delegates even prompts (D8). |
| `:architecture` | `--container-architecture=VALUE` (nonblank string verbatim). Detect only for unsuppressed `:native` (default): aarch64/arm64 → linux/arm64, amd64/x86_64 → linux/amd64, otherwise omit. Reject other keywords. |
| `:network` string | `--network=VALUE` (default `bridge`). |
| `:pull?` boolean | `--pull=false` by default, `--pull=true` if enabled. |
| `:mount-daemon-socket?` boolean | Default `--container-daemon-socket -`; true removes suppression without choosing a mount. |

Observe user argv for overrides and operation using act 0.2.99 root arities,
aliases and pflag boundaries. Other versions remain eligible but changed
semantics can defeat observation. Prefix responsibility is [open](design-steps.md).
Scan across positionals until unconsumed `--`, short clusters left-to-right.
Value flags consume `=value`, remaining short suffix or next token even if
flag-shaped (`-W -l`). Unknown flags consume no separate value.

Booleans: bare means true; `=value` follows Go `strconv.ParseBool`
(including `-h=F`). Last per flag wins unless any observed conversion fails.
Even across repeats, failure skips checkout and daemon checks; let act diagnose.

Matching scalars (even `-p=false`) suppress task flags. Project and repeated
`-P`/`--platform` values establish mappings only with exactly one `=`. Compare
labels by Go `strings.ToLower` without rewriting values or validating images.
CLI suppresses matching mappings; lexicographically greatest original project
label wins ties.

## Preconditions (R2–R5, R8; D3, D4, D7)

1. Preserve explicit `:command` (nonempty vector of strings). Check executable
   by path or PATH; never substitute. Apply [mise dispatch](task-decisions.md#mise-dispatch)
   throughout, verifying pins for both `x` and `exec`.

   Otherwise select the first usable PATH act, resolving mise shims in order;
   skip unresolved shims. Only after exhausting PATH use
   `mise latest --installed act` then version-specific lookup. Launch the
   resolved binary. Empty results mean unavailable. Never retry. For missing
   or unconfirmed executables suggest installation or correcting `:command`.
2. Skip checkout and daemon checks if any of `--help`, `--version`, `--list`,
   `--graph`, `--validate`, `--bug-report`, `--man-page`, `--list-options` or
   `--dryrun` is true (`push -qh` includes help). Pass explicit hosts unprobed.
3. For execution let act copy the edited tree. Compare effective Git selection
   (`GIT_DIR`, parent discovery even without root `.git`) to default discovery in
   that copy without host overrides. Require identical repository and worktree:
   internal `other/.git` instead of root `.git` fails even at identical HEAD.
   Delegate confirmed absence on both sides. Refuse mismatch, external,
   indirect (including linked worktrees and dangling links), unreadable or
   uncertain metadata before launch. Explain; suggest a regular clone with
   intended edits. Never rewrite metadata or reconstruct workspaces.
4. Nonblank `:docker-host` string wins. Otherwise `:runtime` defaults to
   `:auto`: bind nonempty inherited `DOCKER_HOST` (even whitespace), else
   try Docker before Podman. Explicit `:docker` or `:podman` ignores inherited
   host and discovers only that runtime. Reject other runtimes. Never probe
   bindings. Act must receive bound or discovered `DOCKER_HOST` unchanged,
   including through mise.
5. Use the [ordered Docker candidates](task-decisions.md#docker-candidates).
   Missing child prerequisites mean unavailable. Never manage credentials.
6. Podman needs no Docker CLI. Linux: `unix://$XDG_RUNTIME_DIR/podman/podman.sock`.
   Diagnose missing or relative `XDG_RUNTIME_DIR`; advise an absolute runtime
   directory. macOS: inspect `{{.State}}` separately; only for `running` prefix
   scope's inspected absolute socket path with `unix://`. Only confirmed stopped
   gets exactly R4's two lines; starting/unknown means ordinary unavailability.

Endpoint discovery requires a Docker API ping with act's prospective connection
settings; socket activation is permitted (D9). Bound probe waits only.
Close connections, terminate stalled probes and reap privately. Errors,
nonzero exits, malformed results and timeouts mean unavailable. Exhaustion,
missing tools and checkout refusals give stderr and status 1. Distinguish
installation/startup from socket access/configuration; give R9 remedies
including `systemctl --user start podman.socket` for unavailable Linux Podman.
Never run remedies, change contexts or switch after selection.

## Launch and evidence (R9–R10; D5)

Preserve unrelated variables; change child environments only. Call
`launch/exit-status` once with the request (`:cmd`, `:inherit true`,
child environment), prefix executable name and supplied starter
(`babashka.process/process`). Only start exceptions yield `Could not run …` and 1. Wait exceptions escape;
streams and status pass unchanged, including wrapper failures.

- `bb test`: cover R1–R9 branches, competing endpoints and forbidden calls.
  Test pure transformations; inject observations and starters. Stall a controlled
  probe subprocess; verify bounded termination, reaping and private streams.
  Simulate both mise spellings, missing pins with PATH act, conflicting env and
  enabled auto-install, updates and dependency preparation; assert none run.
  Check explicit and discovered hosts at fake act.
- Consumer: compare `(run)` and `(run {})` using `bb act --help` with fake
  PATH act, no host or services. Separately test execution with synthetic
  `:docker-host` in an ordinary clone. Compare literal argv, environment,
  stdin, raw stdout/stderr and statuses including 7.
- Meet all three [implementation obligations](implementation.md) separately.
  Exercise a real `needs` edge on both runtimes. Record native configuration
  for default R8 revision/edit checks and verify intact host edits after
  execution and linked refusal. Preserve checkout flags; never inject them.
  Adoption requires an ordinary clone and library revision containing the
  task; Aitiograph's independent `verify` cannot demonstrate dependencies.
  Mark unavailable environments unverified. Document possible image prompts
  after replacement, socket activation and exclusion of edits even on success
  by native checkout overrides (CLI or `.actrc`) or workflow changes.
