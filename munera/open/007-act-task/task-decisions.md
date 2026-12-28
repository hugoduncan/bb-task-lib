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
