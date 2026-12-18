# Task 002 — Add a :vale bb task

## Purpose

Provide a project-neutral `vale` bb task that checks prose with
[Vale](https://vale.sh) and fails when Vale reports errors, so any project
using the library gets a prose-lint gate alongside `clj-kondo`, `cljfmt`, etc.

## Source

Derived from the `vale` task in
`~/projects/hugoduncan/arch-book/arch-book-master/bb.edn`
(implementation `dev/book/vale.clj`). That version:

- runs `bundle exec vale <paths>` (bundler supplies asciidoctor for AsciiDoc);
- ensures gems are installed first (`book.build/ensure-gems`);
- checks one chapter by slug, or all `book/**.adoc` except `notes.adoc`;
- relies on Vale reading `.vale.ini`;
- throws (non-zero exit) when Vale exits non-zero.

The book-specific parts (chapter slugs, `book/` dir, `notes.adoc` exclusion,
bundler/gems) are project knowledge and must not be embedded here.

## Constraints

- **Task shape**: registered in `bb.edn` as `vale` with `:doc`, `:requires`,
  `:task`, matching existing tasks.
- **Project-neutral** (AGENTS.md): code in `src/hugoduncan/bb_task_lib/vale.clj`
  with a `run` entry; project context comes only from CLI opts.
- **Defaults sensible, not required**: runs with no args in a typical project.
- Vale configuration stays in the project's `.vale.ini`; the task does not
  duplicate Vale's own config.

## Requirements

- **R1** — Runs `vale` on the given paths; exits non-zero when Vale exits
  non-zero, zero otherwise.
- **R2** — Positional path args select files/dirs to check; with none, a
  sensible default is used (see A1).
- **R3** — Opt-in exclusion of files by glob/name (generalises the book's
  `notes.adoc` exclusion), e.g. `--exclude PATTERN` (repeatable).
- **R4** — Opt-in command prefix so Vale can run under a wrapper, e.g.
  `--bundle` (→ `bundle exec vale`) or a general `--cmd` (see A2).
- **R5** — Missing `vale` executable yields a clear error and non-zero exit.
- **R6** — `--help` prints usage.

## Acceptance criteria

- **AC1** — Vale clean on given paths → exit 0.
- **AC2** — Vale reports an error → exit non-zero.
- **AC3** — Excluded files are not passed to Vale.
- **AC4** — Wrapper option produces the expected command line.
- **AC5** — `vale` absent from PATH → clear message, non-zero exit.
- **AC6** — Registered in `bb.edn`; `bb vale --help` works.

## Open ambiguities

- **A1** — Default target: let Vale resolve via `.vale.ini` / current dir
  (`vale .`), or glob default dirs (e.g. `doc/`, `README.md`)?
- **A2** — Wrapper: dedicated `--bundle` flag vs generic command override?
  Should the task run `bundle install` (book's `ensure-gems`) or leave that
  to the project?
- **A3** — Pass-through of extra Vale flags (e.g. `--minAlertLevel`)?

## Scope

In scope: task namespace, `bb.edn` registration, tests of command
construction / file selection / exit handling.
Out of scope: installing Vale, shipping Vale styles or `.vale.ini`.
