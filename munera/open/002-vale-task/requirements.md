# Task 002 — Add a :vale bb task

## Purpose

Provide a project-neutral `vale` bb task that checks prose with
[Vale](https://vale.sh), so any project using the library gets a prose-lint
gate alongside `clj-kondo`, `cljfmt`, etc. The task is a thin wrapper: Vale
and its `.vale.ini` own file selection, filtering, alert levels and output.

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
  with a `run` entry; project context comes only from args/opts.
- **Vale is authoritative**: the task does not duplicate Vale config or
  behaviour (globs, extensions, alert levels, output formats).

## Requirements

- **R1** — `bb vale` with no args runs `vale .`; Vale's config (or its
  built-in defaults when no `.vale.ini` exists) decides which files are
  checked. _(E1 a, E2, E3)_
- **R2** — Command-line args (paths and flags, including unknown ones such as
  `--glob`, `--minAlertLevel`, `--output`) are passed through to Vale
  unchanged and in order. File exclusion and type filtering are done with
  Vale's own options. _(E4–E6, E13, E14, E15)_
- **R3** — The task exits with Vale's exit code. _(E10)_
- **R4** — When Vale fails at runtime (e.g. bad config, missing style)
  rather than reporting prose errors, the task prints a message saying that
  Vale itself failed, distinct from "prose errors found". Which Vale exit
  codes mean what is to be confirmed against Vale's docs during design.
  _(E11)_
- **R5** — `run` accepts an opts map so a project can define its own bb task
  wrapping Vale (e.g. `bundle exec vale` for AsciiDoc via asciidoctor); the
  library provides no wrapper flag. The command is given as a vector of
  strings (no shell-string parsing). _(E7, E9 moot)_

## Acceptance criteria

- **AC1** — No args → the command run is `vale .`.
- **AC2** — `bb vale doc/ --minAlertLevel=error --glob='!*notes.adoc'` →
  Vale receives exactly those args, in order.
- **AC3** — Vale exits 0 / 1 / other → the task exits with the same code.
- **AC4** — Vale runtime failure → message distinguishes it from prose
  errors.
- **AC5** — `(run {:command ["bundle" "exec" "vale"]})` (or equivalent opts
  key) runs `bundle exec vale <args>`.
- **AC6** — Registered in `bb.edn`; `bb tasks` lists `vale` with a doc line.

## Scope

In scope: task namespace, `bb.edn` registration, tests of command
construction, arg pass-through and exit handling.

Out of scope: installing Vale; `bundle install` / gem setup (E8); detecting a
missing Vale inside a wrapper (E12); file-type filtering (E15); shipping Vale
styles or `.vale.ini`.

## Resolved decisions (user, 2026-12-18)

E1 a · E2 run with Vale defaults · E3 defer to Vale config · E4–E6 pass
options to Vale · E7 c · E8 out of scope · E9 moot given E7 c (command is a
vector) · E10 Vale's exit code · E11 report runtime failure distinctly ·
E12 out of scope · E13 a · E14 whatever Vale supports · E15 out of scope.

## Resolved (user, 2026-12-18, cont.)

- `--help` passes through to `vale --help`.
- Command opts key is `:command`.

## Open

- Depends on task 003 (default-paths helper): vale's default paths
  (e.g. `["."]`) become overridable via `(vale/run {:default-paths [...]})`
  in the consumer's `bb.edn`, alongside `:command`.

- Task value: as specified this is close to an alias for `vale`; decide
  whether to add value (see conversation) or drop the task.
