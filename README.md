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
