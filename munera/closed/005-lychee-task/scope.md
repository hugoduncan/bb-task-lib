# Task 005 — Add a `lychee` bb task

Projects that use this library have Markdown documents that link to each other,
such as Munera tasks and mementum notes. When a file moves, its relative links
break, and no bb task finds them. [lychee](https://github.com/lycheeverse/lychee)
finds them, but each project must repeat its own paths and options.

The consumers are projects that register the library's tasks, and the
developers, agents and CI jobs that work in them.

## Minimum outcome

In a project that registers the task:

- `bb lychee` checks the project's default paths. It reports each broken
  relative link and exits nonzero if there is one.
- Paths on the command line replace the default paths.
- The project can set its default paths and its default lychee options when it
  registers the task. Neither is necessary.
- With no project options, a check of local paths uses no network.

## Operating conditions

- lychee is a separate program. The project supplies it, as it supplies Vale.
- lychee reads its own configuration file, `lychee.toml`, if the project has
  one.

## Invariants

- The task changes no document.
- lychee owns the check and its report. Its output and exit status pass through
  unchanged.
- The task has no knowledge of a specific project.

## Obligations

| Source | Applies here |
|---|---|
| `AGENTS.md`, `λtask` | Project-neutral. Each option has a sensible default. |
| `mementum/state.md`, Task Shape | One namespace, and a `bb.edn` entry with `:doc`, `:requires` and `:task`. |
| Task 003, R1–R3, R5 and R6; `mementum/memories/filter-default-paths.md` | Use the shared path helper and `:default-paths`. Do not filter explicit paths. If no default path exists, say so and exit 0. |
| `mementum/memories/bb-process-launch-boundary.md` | Distinguish a failure to start the program from a failure that it reports. |
| `mementum/memories/bb-task-test-seam.md` | Do not call `run` in unit tests. Use a fake executable in a subprocess. |

## Exclusions

- **Subcommands.** The task only checks, so a `check` subcommand is not
  necessary. The word `check` is a path, as in lychee.
- **A `fix` command.** The request was for one if possible. lychee has no mode
  that edits files (see [task-decisions.md](task-decisions.md)). A fixer of our
  own must decide which file a broken link meant. That is a separate concern,
  and needs its own task.
- Installation of lychee.
- A separate link checker, report format or configuration file format.
- A commit hook or a CI job. A project can add its own.

## For the requirements to settle

- The built-in default paths and options, including whether to check
  `#heading` anchors.
- Whether a project's default options replace the built-in ones or add to them.
  If they replace them, a project that sets only `--include-fragments` loses
  `--offline`, and its web links are checked.
- Whether options are accepted on the command line, and how they combine with
  the default options. lychee rejects a repeated `--offline`, so adding
  command-line options after the defaults is not always sufficient.
