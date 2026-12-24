# Task 004 — Add an `outdated` bb task

A project that uses this library cannot find its outdated dependencies with a
bb task. Each developer or agent must remember a long `clojure` command that
runs [antq](https://github.com/liquidz/antq), and each project that wants a
task must write its own.

The consumers are projects that register the library's tasks, and the agents
that work in them. The `clojure-outdated-deps` skill in
`project-tooling-setup` can then use `bb outdated`.

## Minimum outcome

In a project that registers the task:

- `bb outdated` reports each outdated dependency in `deps.edn` and `bb.edn`,
  and changes no dependency file;
- `bb outdated --upgrade --force` upgrades them in place without a prompt;
- `bb outdated` exits 0 when antq finds nothing to report, and nonzero
  otherwise. The report gives the reason.

## Operating conditions

- antq cannot run in Babashka, because it needs Maven's Java classes. The task
  starts it on the JVM, so Java is necessary. See
  [task-decisions.md](task-decisions.md) for the evidence.
- antq needs network access to find versions. The automated tests must not.

## Invariants

- The task passes all arguments to antq, and passes antq's output and exit
  status through unchanged. antq owns its options, reports and file edits.
- Only an explicit upgrade argument changes a dependency file. antq also checks
  other files, such as GitHub Actions workflows, and follows `:local/root`
  dependencies, so an upgrade can edit files outside the project.
- The project's own dependencies do not affect antq. A dependency in `deps.edn`
  that cannot be resolved must not prevent the report, unless Babashka must
  also resolve it for `bb.edn`.
- The default antq version is exact, not `RELEASE` or `LATEST`, so that the
  same library version always runs the same antq.
- The task has no knowledge of a specific project.

## Obligations

| Source | Applies here |
|---|---|
| `AGENTS.md`, `λtask` | Project-neutral. Each option has a sensible default. |
| `mementum/state.md`, Task Shape | One namespace, and a `bb.edn` entry with `:doc`, `:requires` and `:task`. |
| `mementum/memories/bb-process-launch-boundary.md` | Distinguish a failure to start the program from a failure that it reports. |
| `mementum/memories/bb-task-test-seam.md` | Do not call `run` in unit tests. Use a fake executable in a subprocess to check arguments, streams and status. |

The default-paths convention (task 003) does not apply. antq finds the
dependency files itself, as `gordian` finds its own paths.

## Exclusions

- Lookup of the latest version of one library: `clojure -X:deps find-versions`
  does this.
- A separate option parser, report format or upgrade policy.
- Interpretation of antq's exit status. antq 2.11.1276 exits 1 for an outdated
  dependency, for a dependency whose versions it cannot fetch, and for an
  unknown option.
- A commit hook. The check needs the network, and a new release of a
  dependency would block an unrelated commit.
- The change to the skill, which is in a different repository.
