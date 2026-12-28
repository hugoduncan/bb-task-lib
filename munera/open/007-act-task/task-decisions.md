# Task decisions — Task 007

Accepted by the requester for this task. These decisions refine the original brief.

- D1. Delegate events (including implicit push), workflow semantics, native
  configuration and CLI validation to act. Defer `:default-event` to avoid
  guessing whether arbitrary option values are events. Inspect only what is
  needed for task defaults and operation prerequisites; no second CLI grammar.
- D2. Replace the entire platform map at the project boundary, including `{}`.
  CLI overrides by label so unrelated mappings survive and native configuration
  remains available without another switch.
- D3. Discover endpoints, not runtime providers. Explicit targets are binding;
  never mask failure by switching targets. Do not gate informational operations
  on services they do not need. Never install or manage prerequisites.
- D4. Prefer actionable refusal to testing the wrong source state. No checkout
  reconstruction, temporary clones, stashing, commits, patch replay, metadata
  copying or rewriting, or workspace synchronization.
- D5. Keep discovery, configuration, command construction and execution separate
  without prescribing components, hooks or a framework. Reuse task 006 for launch;
  no interpretation of child diagnostics or retries. Keep automated tests,
  real runtime verification and consumer adoption distinct and project-neutral.
- D6. Keep native detection separate from act platform identifiers to avoid
  maintaining aliases. Only `:native` requests host detection. Forward nonblank architecture strings unchanged for act to validate. Reject all other forms, including `:amd64` and `:linux/amd64`.
- D7. Distinguish absent settings from invalid explicit choices to prevent
  unintended daemon selection. Reject an explicit `:docker-host` unless it is a nonblank string. In auto mode an unset or empty inherited DOCKER_HOST permits discovery; any nonempty inherited value is binding unless overridden by the project. Never fall back from a selected endpoint.
- D8. Defaults avoid interactive image selection without `.actrc`. Replacing
  platforms delegates runner choice to the consumer and act. Never restore
  cleared mappings: `{}` may permit a prompt, preserving native configuration.
- D9. Probing or using existing endpoints may trigger configured socket
  activation. This permits rootless Podman without managing services. Never
  create, start, stop, enable, disable or reconfigure services or machines.
- D10. Never substitute source in the adapter. Verify revision and edits under
  default local execution; retain linked-worktree refusal. Native checkout
  overrides and workflow-directed source changes belong to act and the workflow,
  not the adapter. A passing job alone cannot establish source fidelity.

## Internal design choices

### Mise dispatch

R2–R3, D3. Use read-only installed-tool queries, not trial launches. For an active
PATH shim, let `mise which act` read tool selection, not hooks or configured
environment. For installed fallback and direct pins, use version-specific
`mise which act --tool act@VERSION`. Verify provider, exact installed version
and executable: even with installation off, a missing pin can run PATH act.

Apply one child-only policy to mise queries and launches, including shims:

- Disable automatic installation (including command-not-found), shim fallback
  and self-update. Run mise offline to suppress pre-launch tool updates; this
  does not disable act's network access. Never invoke a shim for discovery.
- Except for reading active selection above, exclude mise config files
  (`MISE_NO_CONFIG=1`). This also removes lazy tool declarations and automatic
  project dependency providers without inserting `--no-deps` into a fixed
  prefix. Suppress hooks and environment loading throughout (`MISE_NO_HOOKS=1`,
  `MISE_NO_ENV=1`): even without config files, `MISE_ENV_FILE` can replace
  `DOCKER_HOST`. Preserve inherited unrelated variables, not mise additions.
- For a fixed direct mise invocation, confirm the executable mise will dispatch
  under these conditions, not what a child searching PATH would find. Mise
  prefers its tool directories for direct dispatch. Require the verified pin
  for equivalent invocations including both `mise x act@VERSION -- act` and
  `mise exec act@VERSION -- act`. For an explicit shim, carry its verified
  active version into isolated dispatch (e.g. `MISE_ACT_VERSION`). Preserve
  the supplied vector. If safe dispatch or endpoint preservation cannot be
  established, treat that candidate as unavailable; never substitute for an
  explicit command. Other project wrappers are trusted to preserve the target
  and not install or update anything.

### Docker candidates

R3, D3, D7. Discover local Unix sockets only. This covers local use without
reproducing Docker's transport or credential management. It does not restrict
explicit or inherited bindings.

- With Docker context tooling, inspect the active context ignoring inherited
  `DOCKER_HOST`. Its Docker endpoint is the sole Docker candidate. Require
  `unix://` followed by an absolute path. Failed inspection, unsupported
  transport or failed ping makes Docker unavailable; don't silently try a
  different Docker socket.
- Only without context tooling, try `/var/run/docker.sock`,
  `$XDG_RUNTIME_DIR/docker.sock`, then `$HOME/.docker/run/docker.sock`,
  in that order, skipping unset or nonabsolute bases. Prefix with `unix://`;
  take the first successful ping. Other layouts need a context or binding.
