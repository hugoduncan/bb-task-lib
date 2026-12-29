# 007 — Run GitHub Actions locally with bb act

Developers and coding agents currently need to know how to connect nektos/act
to the local daemon and select a working runner. Give consuming projects one
configuration-free task that runs their existing workflows against the current
checkout. GitHub Actions files remain the only workflow definitions.

## Consumer boundary

```clojure
act
{:doc      "Run GitHub Actions locally: bb act [event] [options]"
 :requires ([hugoduncan.bb-task-lib.act :as act])
 :task     (act/run)}
```

Expose `run` with zero arguments or one options map. Keep discovery, settings,
argument construction and execution internal and separate. From the project
root, rely on native `push` and accept any act event. Forward listing (`-l`), job
and dependency selection (`-j`), workflow (`-W`), dry run (`-n`), `--help`
and other arguments in order, preserving values including spaces without shell
interpolation. Leave native configuration and argument validation to act.
CLI overrides project options, which override defaults; omit conflicting defaults.

## Operating conditions (request R1–R9)

- Use `:command` (opaque string vector) or act on inherited PATH. Document
  D11's consumer responsibilities for wrappers, shims and version selection.
  Never install tools or fall back from an explicit command.
- Support `:runtime` values `:auto` (default), `:docker` and `:podman`.
  Require nonblank explicit `:docker-host` strings. Auto respects nonempty DOCKER_HOST, then prefers
  an available Docker daemon over Podman's Docker-compatible API. Podman needs
  no Docker CLI. Set DOCKER_HOST for the child only.
- On macOS use `podman machine inspect --format '{{.ConnectionInfo.PodmanSocket.Path}}'`
  with `unix://` prefix. For a stopped machine report:
  ```text
  Podman machine is not running.
  Start it with: podman machine start
  ```
  On Linux support `unix://$XDG_RUNTIME_DIR/podman/podman.sock` and suggest
  `systemctl --user start podman.socket` if unavailable. Never manage services or machines.
- Default image selection is noninteractive without `.actrc`. Defaults:
  `:platforms {"ubuntu-latest" "ghcr.io/catthehacker/ubuntu:act-24.04"}`
  (act-latest failed startup), `:network "bridge"`, `:pull? false`,
  `:mount-daemon-socket? false` (`--container-daemon-socket -`). Accept nonblank `:architecture` strings unchanged or the sole keyword
  `:native` (default): aarch64/arm64 → linux/arm64,
  amd64/x86_64 → linux/amd64, unknown → omit. Allow emulation overrides.
- Preserve inherited streams and exact exit status without retries. Use task
  006's `launch/exit-status` (launch.clj and launch_test.clj): only failed
  starts get its diagnostic and status 1, not wait errors or failed jobs.
  Distinguish invalid options, missing act, unavailable runtime and inaccessible
  Podman socket with actionable stderr guidance including installation/configuration.
- Exercise Git inside the runner in clones and linked worktrees. Account for
  external gitdir references, preserve local edits and never change Git metadata
  or substitute another revision. Give actionable errors for unsupported worktrees.

## Evidence and adoption

Cover the above with automated tests (`bb test`), including precedence, discovery,
argument boundaries, missing prerequisites, no runtime administration and status propagation.
With real act, verify listing without runner startup, success, deliberate failure,
selected jobs and Git/worktree behavior. Verify Linux Docker and Apple silicon
Podman. The supplied clean-clone Aitiograph CI result with act 0.2.99 and the
above defaults is a reference, not worktree evidence.

Register in Aitiograph and demonstrate `bb act -l`, `bb act push`, `bb act pull_request`,
`bb act -j verify` and `bb act -W .github/workflows/api-docs.yml`. Both quality
checks and API reference workflows must pass. Per AGENTS.md keep consumer names
and job IDs out of library logic. Document prerequisites, registration, commands,
runtimes, overrides, worktree limitations and troubleshooting in the library README.
Recommend `bb act` where provided in the Project Tooling Setup README and act skill.

Exclude workflow interpretation or ordering, credential and secret management,
hosted CI replacement and guarantees of hosted-runner parity.

## Accepted boundaries

Apply [D1–D14](task-decisions.md). Defer configurable default events. Project
platforms replace defaults; CLI overrides by label. Do not require a daemon
for help or listing, override explicit endpoint choices by fallback, or
reconstruct a checkout. Leave dry-run prerequisites to act.

## Out of scope for the adapter

- Finding, parsing or merging native act configuration sources (including
  `.actrc`), reproducing their precedence or compensating for cleared mappings.
- Integrating with systemd or other service managers, tracking service process
  lifecycles or preventing socket activation during ordinary endpoint use.
- Interpreting workflow definitions, analysing `actions/checkout`, overriding
  native checkout policy or reconstructing Git workspaces.
- Adding policy flags or execution modes to enforce these exclusions.
- Parsing wrapper syntax, detecting embedded act options, proving wrapper
  behaviour or adding a general command composition API.
- Enforcing act versions, maintaining complete versioned CLI grammars,
  generating parsers from help or guaranteeing unknown future semantics.
- Tool-manager integration or abstractions, shim detection, version resolution,
  installs, updates, environment reconstruction, persistent configuration
  changes and cache inspection, invalidation or deletion.
- General Git sanitization or rewriting, diagnostic grammars or test-only APIs,
  background supervision, hard termination deadlines, cleanup options and new
  permanent verification infrastructure.
