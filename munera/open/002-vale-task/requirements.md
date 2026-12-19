# Task 002 — Add a :vale bb task

## Purpose

Provide a project-neutral `vale` bb task that checks prose with
[Vale](https://vale.sh) on a project's configured paths. The value is a
zero-argument check command: a project fixes its prose paths (and optionally
the Vale command) once in `bb.edn`, so a human or an LLM can check prose by
running just `bb vale`. A positional path supplied on the command line
overrides the configured defaults for that invocation. Path selection is the
task's only feature; Vale's `.vale.ini` owns file matching within the supplied
paths, alert levels and output.

## Source

Derived from the `vale` task in
`~/projects/hugoduncan/arch-book/arch-book-master/bb.edn`
(implementation `dev/book/vale.clj`), which runs `bundle exec vale` on one
chapter or all `book/**.adoc` except `notes.adoc`, and fails on Vale errors.
The book-specific parts (chapter slugs, `book/` dir, `notes.adoc` exclusion,
bundler/gems) are project knowledge and are not embedded here.

## Constraints

- **Task shape**: registered in `bb.edn` as `vale` with `:doc`, `:requires`,
  `:task`, matching existing tasks.
- **Project-neutral** (AGENTS.md): code in `src/hugoduncan/bb_task_lib/vale.clj`
  with a `run` entry; project context comes from the `run` opts map in the
  consumer's `bb.edn` (defaults) and positional command-line paths (overrides).
- **Vale is authoritative for linting**: the task does not model Vale's
  options or duplicate its config or lint behaviour (globs, extensions,
  alert levels, output formats). Persistent options belong in `.vale.ini`;
  use a direct `vale` invocation for option-only commands.
- **Paths, not arbitrary arguments**: the task's supported command line is
  zero arguments or one or more positional paths. Option-like arguments are
  invalid at this boundary, rather than being forwarded with ambiguous
  default-path behavior.

## Requirements

- **R1** — `bb vale` runs the Vale command on the resolved paths. Paths
  are resolved with the shared helper
  `hugoduncan.bb-task-lib.default-paths/resolve-paths` (task 003):
  positional paths, when given, override the defaults and are passed
  unchanged and unfiltered to the command; otherwise the task's default
  paths (built-in `["."]`) are filtered by existence, and if none remain
  the task prints "No paths to check." and exits 0 without running Vale.
  Vale's config decides which files under those paths are checked. A
  valid `.vale.ini` is a consumer prerequisite; the task does not detect
  or compensate for its absence. Without one, Vale exits 2 (Vale 3.29.0:
  `E100 [.vale.ini not found]`), which R4 handles without task-specific
  handling. The explicit `.` default is required: Vale 3.29.0 invoked with
  no path arguments prints help instead of checking the current directory.
  _(E2, E3; task 003 R1, R3, R5, R6; 2026-12-18 challenge)_
- **R2** — Arguments beginning with `-` are rejected before path resolution
  or command execution, with `Invalid argument: <argument>` plus one
  trailing newline to stderr and exit 2. No command is run. The task provides
  no Vale-option support of its own; persistent configuration belongs in
  `.vale.ini`, and option-only or mixed-option invocations use direct Vale.
  This supersedes the previous verbatim-forwarding decision: forwarding an
  option without a path made bare Vale print help and exit 0, defeating the
  task's zero-argument check contract. _(2026-12-18 challenge)_
- **R3** — The task exits with the command's exit code. _(E10)_
- **R4** — When the command is Vale, or a transparent `:command` wrapper
  that propagates Vale's exit status and stderr (e.g. `bundle exec vale`),
  Vale exit code 2 means Vale itself failed at runtime (e.g. bad config,
  missing style), as opposed to 1 (prose alerts at error level). On exit
  code 2 the task writes exactly
  `Vale failed to run (exit 2); this is not a prose error.` plus one
  trailing newline to stderr and exits 2. For other exit codes the task
  adds no message. The wrapper's own failures are not detected (E12), so
  arbitrary wrappers are not given this diagnostic guarantee. Verified
  locally: Vale 3.29.0 exits 2 on a config naming a missing style. _(E11,
  narrowed 2026-12-18)_
- **R4a** — When the command cannot be started at all (e.g. its program
  is not on PATH), the task writes exactly
  `Could not run <command>: <reason>` plus one trailing newline to stderr,
  with no stack trace or other task output, and exits 1. `<command>` is
  the configured command space-joined and `<reason>` is the launch error's
  message. _(user, 2026-12-18; requirements-questions.md)_
- **R5** — `run` has two arities, matching the path-taking tasks from
  task 003: `(run)` uses the built-in defaults and command `["vale"]`;
  `(run opts)` accepts `:default-paths` (replaces `["."]`) and `:command`
  (a vector of strings, no shell-string parsing; e.g.
  `["bundle" "exec" "vale"]` for AsciiDoc via asciidoctor). The library
  provides no wrapper flag. Example consumer `bb.edn`:

  ```clojure
  vale {:doc      "Check prose with Vale"
        :requires ([hugoduncan.bb-task-lib.vale :as vale])
        :task     (vale/run {:command       ["bundle" "exec" "vale"]
                             :default-paths ["book"]})}
  ```
  _(E7 c, E9 moot)_

## Acceptance criteria

- **AC1** — `(run)`, no args, cwd exists → the command run is `vale .`.
- **AC2** — `(run {:default-paths ["doc" "missing"]})`, only `doc` exists
  → `vale doc`; all defaults missing → "No paths to check.", exit 0, Vale
  not run.
- **AC3** — `bb vale doc/ notes.md` → `vale doc/ notes.md`; defaults not
  appended, even with `:default-paths` set. Argument `missing`
  (nonexistent) → passed to Vale, not dropped, no "No paths to check.".
- **AC3b** — `bb vale --minAlertLevel=error`, `bb vale doc/ --help`, and
  `bb vale -x` each write `Invalid argument: <argument>` plus one trailing
  newline to stderr, exit 2, and do not run the command or resolve paths.
  With several invalid arguments, only the first is reported.
- **AC4** — For Vale or a transparent wrapper, command exits 0 / 1 / 2 / 3
  → the task exits with the same code.
- **AC5** — For Vale or a transparent wrapper, exit 2 → stderr is exactly
  `Vale failed to run (exit 2); this is not a prose error.` with one
  trailing newline; exits 0, 1, 3 → the task adds no message.
- **AC5b** — Vale 3.29.0 with no `.vale.ini`, invoked with the required `.`
  path, exits 2. The task adds exactly R4's message, exits 2, and performs
  no missing-config detection or special handling. _(E2; user, 2026-12-18;
  validated 2026-12-18)_
- **AC5a** — Controlled launch failure for command
  `["no-such-vale-xyz"]` and error message `<reason>` → stderr is exactly
  `Could not run no-such-vale-xyz: <reason>` with one trailing newline,
  with no stack trace or other task output; task exits 1.
- **AC6** — `(run {:command ["bundle" "exec" "vale"]})` runs
  `bundle exec vale .`.
- **AC7** — Registered in `bb.edn`; `bb tasks` lists `vale` with a doc line.

## Scope

In scope: task namespace, `bb.edn` registration, tests of command
construction, rejection of option-like arguments, path resolution (defaults
and positional-path overrides) and exit handling. Include a small integration
check against Vale 3.29.0 for the bare-invocation behavior that motivated R1
and R2; unit tests continue to use fake runners and need no installed Vale.

Out of scope: Vale-option forwarding or support; installing Vale (R4a only
reports it missing); `bundle install` / gem setup (E8); detecting a missing
Vale inside a wrapper (E12); file-type filtering (E15); shipping Vale styles
or `.vale.ini`; treating `.vale.ini` as a source of default path arguments.

## Dependency

Task 003 (default-paths helper) has landed
(`munera/closed/003-default-paths-helper`): vale uses `resolve-paths` and
the `(run)` / `(run opts)` shape. As with the other tasks, tests do not
go through `run`, which calls `System/exit`
(`mementum/memories/bb-task-test-seam.md`). Command construction and path
resolution use a private per-task seam. A separate private
command-execution/result seam returns exit-code and stderr data without
printing or exiting; `run` performs those effects. Tests use fake command
runners to cover exit codes and launch exceptions, so exit-handling
criteria need no installed Vale.

## Resolved decisions (user, 2026-12-18)

E2 run with Vale defaults; a valid `.vale.ini` is a consumer prerequisite,
and its absence receives no task-specific handling beyond R4 · E3 defer to
Vale config · E7 c · E8 out of scope · E9 moot (command is a vector) · E10
Vale's exit code · E11 report runtime failure distinctly · E12 out of
scope · E15 out of scope · command opts key is `:command`.

E1 a kept in path form: a single file or directory is checked by passing
it as a command-line path.

Superseded by R2 (2026-12-18 challenge): the earlier option-forwarding and
"no Vale option modelling" decisions, including E4–E6, E13, E14, the related
pass-through acceptance wording, and treating `--help` as a literal path.
The zero-argument configured check and
positional-path overrides are kept; arbitrary CLI arguments are not.

Challenge findings (2026-12-18): Vale 3.29.0 ignores top-level `Paths` as a
non-core option; it prints help when invoked without path arguments; and an
options-only invocation can therefore exit 0 without checking prose. These
are design counterexamples, not additional questions to iterate on. The
narrowed contract preserves the task's value while removing that ambiguous
behavior.
