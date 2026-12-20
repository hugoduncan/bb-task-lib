# BB Task Lib

A library of babashka tasks, usable standalone. Consume the tasks from any
project via a local/path dependency on this repo:

```edn
{:deps {hugoduncan/bb-task-lib {:local/root "/path/to/bb-task-lib"}}}
```

Task implementations live in `src/hugoduncan/bb_task_lib/` and are wired up as
babashka tasks via bb's own dependency resolution mechanisms.

## Path-taking tasks

`cljfmt`, `clj-kondo`, `file-lengths` and `trailing-newline` operate on paths:

- Positional args on the command line are used as given, never filtered; a
  missing path is passed to the underlying tool.
- With no positional args, the task's default paths are used, keeping only
  those that exist. If none exist, the task prints "No paths to …" and
  exits 0.
- Built-in defaults are `["src" "test"]`. A project replaces them when it
  registers the task in `bb.edn`:

```clojure
cljfmt {:requires ([hugoduncan.bb-task-lib.cljfmt :as cljfmt])
        :task (cljfmt/run {:default-paths ["src" "dev" "test"]})}
```

The former `--src` / `--test` options of `cljfmt` and `clj-kondo` are
removed; pass `src` or `test` as positional paths instead. A literal `--src`
is treated as a path.

## Vale prose checks

Supply a working Vale command and a `.vale.ini` in your project. Add this
entry to `:tasks` in `bb.edn`:

```clojure
vale {:doc "Check prose with Vale (defaults to .)"
      :requires ([hugoduncan.bb-task-lib.vale :as vale])
      :task (vale/run)}
```

`bb vale` runs `vale .`. To override `:default-paths` (`["."]`) or `:command`
(`["vale"]`) independently, pass either or both to `vale/run`, for example
`(vale/run {:default-paths ["doc"] :command ["bundle" "exec" "vale"]})`.
The command must be a nonempty vector of strings that accepts appended paths.

- `bb vale missing 'my notes.md'` replaces the defaults with those two paths,
  in order, even if they don't exist. With no arguments, only existing defaults
  are checked. If none remain, the task prints `No paths to check.` to stdout
  and exits 0 without launching the command.
- Before selecting paths, the task rejects the first CLI argument starting
  with `-` (including `--src`), writes `Invalid argument: <argument>` to
  stderr and exits 2. Use Vale directly for options.
- The task runs the command once and passes through stdout, stderr and exit
  status unchanged. If it cannot start the program, it writes
  `Could not run <command>: <reason>` to stderr and exits 1. The message
  includes the configured command without the appended paths.
