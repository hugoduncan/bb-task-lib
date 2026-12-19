# Task 002 — Add a :vale bb task

## Purpose

Provide a project-neutral `vale` bb task that checks prose with
[Vale](https://vale.sh) over a project's configured paths. The value is a
zero-argument check command: a project fixes its prose paths (and Vale
command) once in `bb.edn`, so a human or an LLM can check prose by running
just `bb vale`, without knowing which paths or arguments to pass;
command-line arguments override the defaults. Path selection is the
task's only feature; Vale and its `.vale.ini` own file
selection within those paths, alert levels and output.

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
  consumer's `bb.edn` (defaults) and command-line arguments (overrides).
- **Vale is authoritative**: the task does not model Vale's arguments or
  duplicate its config or behaviour (globs, extensions, alert levels,
  output formats). Anything beyond paths belongs in `.vale.ini`, or in a
  direct `vale` invocation.

## Requirements

- **R1** — `bb vale` runs the Vale command on the resolved paths. Paths
  are resolved with the shared helper
  `hugoduncan.bb-task-lib.default-paths/resolve-paths` (task 003):
  command-line arguments, when given, override the defaults and are passed
  unchanged and unfiltered to the command; otherwise the task's default
  paths (built-in `["."]`) are filtered by existence, and if none remain
  the task prints "No paths to check." and exits 0 without running Vale.
  Vale's config decides which files under those paths are checked. A
  valid `.vale.ini` is a consumer prerequisite; the task does not detect
  or compensate for its absence. Without one, Vale exits 2 (Vale 3.29.0:
  `E100 [.vale.ini not found]`), which R4 handles without task-specific
  handling. _(E2, E3; task 003 R1, R3, R5, R6)_
- **R2** — No Vale option modelling: every command-line argument is
  forwarded verbatim to the configured command. The task recognises no
  flags of its own and does not reject, escape, interpret, classify or
  support Vale options. It does not promise that option-like arguments
  reach Vale as literal paths: Vale interprets its own CLI, so an argument
  such as `--minAlertLevel=error` or `--help` is handled by Vale. Any
  command-line arguments override the defaults. The task provides no
  Vale-option support of its own; persistent configuration belongs in
  `.vale.ini`.
  _(user, 2026-12-18; supersedes E4–E6, E13, E14 and treating `--help`
  as a literal path)_
- **R3** — The task exits with the command's exit code. _(E10)_
- **R4** — Vale exit code 2 means Vale itself failed at runtime (e.g. bad
  config, missing style), as opposed to 1 (prose alerts at error level).
  On exit code 2 the task writes exactly
  `Vale failed to run (exit 2); this is not a prose error.` plus one
  trailing newline to stderr and exits 2. For other exit codes the task
  adds no message. The same rule applies to a wrapper
  `:command` (e.g. `bundle exec vale`), relying on the wrapper passing
  Vale's exit code through; the wrapper's own failures are not detected
  (E12). Verified locally: Vale 3.29.0 exits 2 on a config naming a
  missing style. _(E11)_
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
  Option-like arguments are forwarded verbatim, with interpretation left
  to Vale.
- **AC4** — Command exits 0 / 1 / 2 / 3 → the task exits with the same code.
- **AC5** — Command exits 2 → stderr is exactly
  `Vale failed to run (exit 2); this is not a prose error.` with one
  trailing newline; exits 0, 1, 3 → the task adds no message.
- **AC5b** — The R4 rule applied to exit code 2 (the code Vale returns
  when no `.vale.ini` is found): a command result of exit 2 → stderr is
  exactly `Vale failed to run (exit 2); this is not a prose error.` with
  a trailing newline, and the task exits 2, with no missing-config
  special handling. _(E2; user, 2026-12-18)_
- **AC5a** — Controlled launch failure for command
  `["no-such-vale-xyz"]` and error message `<reason>` → stderr is exactly
  `Could not run no-such-vale-xyz: <reason>` with one trailing newline,
  with no stack trace or other task output; task exits 1.
- **AC6** — `(run {:command ["bundle" "exec" "vale"]})` runs
  `bundle exec vale .`.
- **AC7** — Registered in `bb.edn`; `bb tasks` lists `vale` with a doc line.

## Scope

In scope: task namespace, `bb.edn` registration, tests of command
construction, path resolution (defaults and command-line overrides) and
exit handling.

Out of scope: task-specific Vale-option handling; installing Vale (R4a only
reports it missing);
`bundle install` / gem setup (E8); detecting a missing Vale inside a
wrapper (E12); file-type filtering (E15); shipping Vale styles or
`.vale.ini`.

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

Superseded by "no Vale option modelling" (user, 2026-12-18): E4–E6, E13,
E14 (task-specific pass-through of Vale options), and treating `--help` as
a literal path. Command-line arguments are forwarded verbatim and Vale
owns their interpretation. Task value settled: the zero-argument configured
check is the value; the task is kept.
