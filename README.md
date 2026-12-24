# BB Task Lib

A library of [Babashka](https://babashka.org) tasks that you can use from any
project.

## Installation

You need Babashka, Java and Git. Some tasks need other tools as well.

Add the library to `:deps` in your project's `bb.edn`, and register each task
that you want in `:tasks`:

```clojure
{:deps {io.github.hugoduncan/bb-task-lib
        {:git/sha "e1f409dc3a2ef576485ee61917c94901bf8b1be9"}}
 :tasks
 {file-lengths
  {:doc "Fail when any source file exceeds 800 lines"
   :requires ([hugoduncan.bb-task-lib.file-lengths :as file-lengths])
   :task (file-lengths/run)}}}
```

Babashka fetches the library from GitHub the first time that you run a task.
Check the installation with `bb tasks`, then run `bb file-lengths`. This
repository's [`bb.edn`](bb.edn) has the entries for the other tasks.

There are no tagged releases, so select a version by its full commit SHA. To
update, replace `:git/sha` with the latest one on `master`:

```sh
git ls-remote https://github.com/hugoduncan/bb-task-lib.git refs/heads/master
```

To use a local checkout instead, for example to change the library, replace
the `:git/sha` map with `{:local/root "/path/to/bb-task-lib"}`.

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

## Outdated dependencies

`outdated` runs [antq](https://github.com/liquidz/antq) on the current
directory. It needs Java, the Clojure CLI (`clojure` on `PATH`) and, on every
run, network access to find versions. Add this entry to `:tasks` in `bb.edn`:

```clojure
outdated {:doc "Report or upgrade outdated dependencies with antq"
          :requires ([hugoduncan.bb-task-lib.outdated :as outdated])
          :task (outdated/run)}
```

The task passes all arguments to antq unchanged, and antq's streams and exit
status are the task's own:

- `bb outdated` reports outdated dependencies in `deps.edn` and `bb.edn`. It
  exits 0 if there are none, and 1 if there are some or antq reports an error.
- `bb outdated --upgrade` asks before it edits each dependency. Add `--force`
  to edit without a prompt.

antq also checks other dependency files, such as GitHub Actions workflows, and
`--upgrade` can edit them too.

The first run of an antq version downloads it. The default version is
`2.11.1276`. To select a different one, use
`(outdated/run {:antq-version "<version>"})`.

If the task cannot start `clojure`, it writes
`Could not run clojure: <reason>` to stderr and exits 1.

Your project's dependencies are not on antq's classpath. However, Babashka
resolves the `:deps` in `bb.edn`, and their transitive dependencies, before it
runs a task. If one cannot be resolved, Babashka reports the error and the task
does not start.

antq follows `:local/root` dependencies. The report includes the outdated
dependencies of those local projects, and **`--upgrade` edits their files**.
This includes this library if your project uses it by local path.
