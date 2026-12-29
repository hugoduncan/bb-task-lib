# 007 — Design of `bb act`

[Requirements](requirements.md), [scope](scope.md) and [D1–D14](task-decisions.md)
govern. Keep consumer details outside the library (AGENTS.md).

## Invocation (R1/R9; D1/D5)

Register `hugoduncan.bb-task-lib.act/run` per scope. Pass argv, options
(default `{}`), observation functions and starter to private `run-task`;
`System/exit` with its status. Separate pure settings and request construction
from on-demand read-only discovery and launch.

Before discovery validate all recognised settings, even overridden.
Default only absent keys; ignore unknowns. Reject non-map options, nil, wrong forms
and embedded NUL (including command entries and platform keys/values).
Validation is pure: return normalized settings or a status-2 diagnostic that
`run-task` prints on stderr before any observations. Identify the setting or
argument and required form or NUL removal without echoing values.

## Request (R1/R6–R7; D1/D2/D6)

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

Observe operations and overrides in user argv alone (D11). Use act 0.2.99
root arities, aliases and pflag boundaries; other versions may differ.
Scan across positionals until unconsumed `--`, short clusters left-to-right.
Value flags consume `=value`, remaining short suffix or next token even if
flag-shaped. In short clusters a lone `=` suffix is not an attached empty
value (`-W=` supplies `=`); long `--workflows=` supplies an empty value.
Unknown flags consume no separate value.

Booleans: bare true, `=value` per Go `strconv.ParseBool` (`-h=F`), last
per flag wins. Any boolean conversion failure (even across repeats) or known value
flag exhausting argv skips checkout and daemon checks. Let act diagnose.

Matching scalars (even `-p=false`) suppress task flags. Only `label=image`
with exactly one `=` participates in mapping precedence. Still emit entries
like `--platform=runner=image=extra` without validating images. Compare labels
by Go `strings.ToLower` without rewriting. CLI `-P`/`--platform` occurrences
suppress matches; lexicographically greatest original project label wins ties. Emit surviving
project mappings in original-label sort order.

## Preconditions (R2–R5/R8; D3/D4/D7)

1. Use `:command` (nonempty string vector) or `["act"]`. Check only the first
   executable by path or inherited PATH. If missing, suggest installation or
   correcting `:command`; never substitute (D11). An explicit path does not
   require `PATH` to be present, and lookup does not rewrite the prefix.
2. Skip checkout and daemon checks if any of `--help`, `--version`, `--list`,
   `--graph`, `--validate`, `--bug-report`, `--man-page`, `--list-options` or
   `--dryrun` is true (`push -qh` includes help). Pass explicit hosts unprobed.
3. Require [relocatable checkout identity](task-decisions.md#checkout-identity)
   before execution. Explain refusals; suggest a regular clone with intended edits.
   Let act copy edits; never reconstruct workspaces or rewrite Git metadata.
   Compare Git's effective absolute paths (including objects and index) with
   paths from discovery without Git environment overrides or global/system
   configuration. Inspect the copied metadata separately without following links.
   Refuse config includes, promisor object stores and `core.worktree` values
   other than the literal `..` when set in copied configuration. Require Git
   with `rev-parse --path-format=absolute` for execution; bypass does not need Git.
4. Nonblank `:docker-host` string wins. Otherwise `:runtime` defaults to `:auto`:
   bind nonempty inherited `DOCKER_HOST` (even whitespace), else try Docker
   then Podman. Explicit `:docker`/`:podman` ignores inherited host and discovers
   only that runtime. Reject other runtimes. Never probe bindings. Deliver
   bound/discovered `DOCKER_HOST` unchanged to act (D11).
5. Follow [Docker candidate order](task-decisions.md#docker-candidates).
   Inspect the active context with `docker context inspect --format
   "{{.Endpoints.docker.Host}}"`. Remove inherited `DOCKER_HOST` only from
   the inspection environment; ping with the candidate as `DOCKER_HOST` and
   preserve unrelated settings. Never manage credentials.
6. Podman needs no Docker CLI. Linux: `unix://$XDG_RUNTIME_DIR/podman/podman.sock`.
   Diagnose missing or relative `XDG_RUNTIME_DIR`; advise an absolute runtime
   directory. macOS: inspect `{{.State}}` separately; only for `running` prefix
   scope's inspected absolute socket path with `unix://`. Only confirmed stopped
   gets exactly R4's two lines; starting/unknown means ordinary unavailability.
   Pass the host OS name into discovery; Linux does not look up any CLI.
   Other platforms need a binding for Podman.

Discovery requires Docker API ping using prospective act settings (D9).
Use a two-second deadline per command or Unix API probe, not for the act
child. Inspect commands with closed stdin and private output; reject captures
larger than 1 MiB per stream. Reap stalled commands. Ping `HEAD /_ping` over
the selected Unix socket; require complete HTTP 200 headers within 8 KiB and
close the socket on every outcome.
Missing discovery prerequisites, errors, nonzero exits, malformed results
and timeouts disable only the affected path. Exhausted alternatives, missing
selected executable or checkout refusal: stderr, status 1. Give R4/R5/R9
remedies distinguishing installation/startup from socket access/configuration.
Never run remedies, change contexts or switch after selection.

## Launch and evidence (R9–R10; D5)

Preserve unrelated variables; change child environments only. Call
`launch/exit-status` once with request (`:cmd`, `:inherit true`, child environment),
prefix executable name and supplied starter (`babashka.process/process`).
Only start exceptions yield `Could not run …` and 1. Wait exceptions escape;
streams and status pass unchanged, including wrapper failures.

### `bb test` without act or services

Cover R1–R9 branches, competing endpoints and forbidden calls. Test pure
transformations; inject observations and starters.

- Assert zero observations and launches for empty `:docker-host` or invalid
  `:runtime` alongside valid host. Confirm auto discovery with empty inherited host.
- Lone `-W` or `--network` reaches fake act unchanged without checkout/daemon
  checks. `-W -l`, `-l --list=false` and `-- -l --pull` require execution
  checks. Consumed (`-W --pull`) and post-`--` flags retain defaults.
- Include CLI `i` suppressing project `İ` (no combining dot).
- Accept clones with symbolic HEAD; refuse absolute `core.worktree` naming
  the current root or external `commondir` before launch.
- Stall a subprocess and an accepting but silent Unix socket. Verify bounded
  completion, reaping, private streams and connection closure. Give tests
  independent deadlines and unconditional cleanup.
- Compare repository `bb.edn` and consumer `(run)`/`(run {})` via `bb act --help`
  with fake PATH act, no host. Exercise an ordinary clone with synthetic
  `:docker-host`. Compare literal argv, environment, stdin, raw stdout/stderr
  and statuses including 7. Check explicit and inherited bindings at fake act;
  for discovery, use a fixture Docker context and a Unix listener that answers
  the API ping while inherited `DOCKER_HOST` is empty.
- Distinguish PATH, explicit path and transparent wrapper (consuming its own
  `--`) by executable and wrapper records. The wrapper consumes its delimiter
  without shielding the user flags from the adapter’s scan. Compare daemon-free `-l`, CLI architecture
  precedence and fake `--help=bad` diagnostic bytes and status. Separately
  assert one failing wrapper invocation, exact missing-tool stderr and exit 127.

### [Implementation evidence](implementation.md) — unavailable means unverified

- Compare real act `--help=bad` diagnostics/status across those dispatches
  under identical conditions. Repeat both empty-host cases with a working daemon.
- Exercise real `needs` on both runtimes. The fixture uses `actions/checkout`
  so act invokes its native local-copy path; a job with only `run` steps
  does not establish that the source was copied. Record native configuration for
  default R8 revision/edit checks; verify intact host edits after execution
  and linked refusal. Preserve checkout flags; never inject them.
- Adoption requires an ordinary clone and library containing the task,
  resolvable on host and inside runners. Aitiograph’s `verify` lacks `needs`.
- Check README for consumer-owned installation/pinning (D11): wrappers/shims
  must not install, update or embed act options; preserve operation, parsing,
  argv and supplied environment including `DOCKER_HOST`. Document possible
  image prompts after replacement, socket activation and successful runs
  excluding edits through checkout overrides (CLI/`.actrc`) or workflow changes.

Disable trace destinations explicitly for Git probes only. D13 governs diagnostic checks; D14 governs cleanup.
