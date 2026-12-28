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

The commit that you select must contain the task. If Babashka cannot find a
task's namespace, update the SHA.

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

## Link checks

`lychee` checks the links in your documents with
[lychee](https://github.com/lycheeverse/lychee), which must be on `PATH`. Add
this entry to `:tasks` in `bb.edn`:

```clojure
lychee {:doc "Check links in documents with lychee, offline (defaults to .)"
        :requires ([hugoduncan.bb-task-lib.lychee :as lychee])
        :task (lychee/run)}
```

`bb lychee` runs `lychee --offline --include-fragments .`. It reports broken
relative links and missing `#heading` anchors, and does not check web links.
lychee also reads your project's `lychee.toml`, if there is one.

To change the defaults, pass either or both of these options to `lychee/run`,
for example
`(lychee/run {:default-paths ["doc" "README.md"] :default-options ["--offline"]})`:

- `:default-options` replaces **all** the built-in options, so repeat those
  that you want to keep. Without `--offline`, lychee checks web links over the
  network. Each string is one argument: write `["--exclude" "a b"]`.
- `:default-paths` replaces `["."]`. Each path is a literal file or directory,
  not a glob. Those that do not exist are dropped. If none remain, the task
  prints `No paths to check.` and exits 0.

The command line accepts only paths, for example `bb lychee doc 'my notes.md'`.
They replace the default paths, not the options, and are not filtered. An
option that needs a value must have it in `:default-options`.

lychee's output and exit status are the task's own:

- Status 2 can mean a broken link, an option that lychee rejects, or an
  argument that the task rejects because it starts with `-`. The message
  distinguishes them. For the last, it is `Invalid argument: <argument>`.
- If the task cannot start lychee, it writes `Could not run lychee: <reason>`
  to stderr and exits 1. lychee also exits 1 for a path that does not exist;
  the message distinguishes the two.
- A check that finds no documents exits 0. For a directory, lychee skips
  hidden files and files that Git ignores. To check one, name it as a path.

`--offline` does not stop lychee from fetching a URL that you give as a path.

## Markdown API reference

Run `bb api-docs` to generate `doc/API.md` from docstrings. In CI, run
`bb api-docs --check` to fail if the file is missing or differs by even one
byte. The check never writes the reference.

Register this task in `bb.edn`. The default `(api-docs/run)` uses the Clojure
CLI to run Quickdoc v0.2.6. All options are optional:

```clojure
api-docs
{:requires ([hugoduncan.bb-task-lib.api-docs :as api-docs])
 :task (api-docs/run {:output "doc/API.md"
                      :intro "# API reference\n\n"
                      :quickdoc {:source-paths ["src"]
                                 :git/branch "main"}})}
```

Pass Quickdoc options such as `:github/repo` and `:overrides` in `:quickdoc`.
The task sets `:outfile` to `false` and handles writing itself.

For custom rendering, use `(api-docs/run {:generator 'my.docs/generate})`
instead. Your project's `:quickdoc` alias in `deps.edn` must provide the
function and its dependencies. It takes no arguments and returns Markdown.
Keep stdout free of logging because the task captures it as the reference.
