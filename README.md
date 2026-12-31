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

## Combine checks with `bb verify`

Define `verify` in your project's `bb.edn`. Run each task in a separate
process with `shell`. Do not chain calls to the library's `run` functions:
`cljfmt/run` and `clj-kondo/run` exit the process even on success. If you
call them directly, `verify` can exit with status 0 before it runs the tests.

For example, if you registered `cljfmt` and `clj-kondo` as in this
repository and `bb test` runs your full suite, add this entry to `:tasks`:

```clojure
verify
{:doc  "Check formatting, lint and run all tests"
 :task (do
         (shell "bb cljfmt check")
         (shell "bb clj-kondo")
         (shell "bb test")
         (println "VERIFIED: formatting, lint and tests passed."))}
```

Alternatively, if your version of this library includes `verify`, use the
helper to report each check by name, including any checks skipped after a
failure. Replace the shell entry with this entry in `:tasks`:

```clojure
verify
{:doc "Check formatting, lint and run all tests"
 :requires ([hugoduncan.bb-task-lib.verify :as verify])
 :task (verify/run [{:name "formatting" :cmd ["bb" "cljfmt" "check"]}
                    {:name "lint" :cmd ["bb" "clj-kondo"]}
                    {:name "tests" :cmd ["bb" "test"]}])}
```

Your project chooses the commands and their order, including the test runner
and whether to check or repair files. Omit `:progress-line` unless that exact
line is routine on both stdout and stderr and cannot be a diagnostic or part
of a changed path. By default the helper retains all command output.

The helper validates all checks before running any. Invalid configuration
produces a diagnostic on stderr, returns `2` and starts no checks. If a command
cannot start, the helper prints a launch diagnostic and returns `1`. A command
that starts keeps its actual exit status.

The helper buffers each check’s stdout and stderr until it finishes. Allow
memory for the largest check’s captured output. On success, `:progress-line`
condenses two or more consecutive exact matches (UTF-8 lines ending in LF)
into one copy with a count, separately on each stream. Failed checks retain
every repetition.

With either entry, run `bb verify` from the project root and use its exit
status in CI. The first failed command stops the sequence with a non-zero
status. Its output remains visible. Set the
[default paths](#path-taking-tasks) for your layout: a tool that finds no
source directories can exit successfully without checking any files.

## Local GitHub Actions

`bb act` runs GitHub Actions locally with [act](https://nektosact.com/).
Install act yourself (the adapter was tested with 0.2.99). To run jobs, you
also need Git with `rev-parse --path-format=absolute`, a reachable Docker or
Podman API, and a runner image. From the project root, add this entry
to `:tasks` after installing a version of this library that includes `act`:

```clojure
act {:doc "Run GitHub Actions locally"
     :requires ([hugoduncan.bb-task-lib.act :as act])
     :task (act/run)}
```

```sh
bb act -l                              # List jobs without a daemon
bb act                                 # Run the default push event
bb act pull_request                    # Run the pull_request event
bb act -j verify                       # Run verify and its dependencies
bb act -W .github/workflows/ci.yml     # Select a workflow
```

The defaults map `ubuntu-latest` to
`ghcr.io/catthehacker/ubuntu:act-24.04`, select the native runner architecture
on arm64 and amd64, use bridge networking and suppress the daemon socket
mount. The default `--pull=false` does not force image pulls. Preload the
image to use a cached copy, or pass `--pull` to force a refresh. Act may
still fetch a missing image.

CLI flags such as `--container-architecture=linux/amd64` override project
settings, which override task defaults. For example, register with
`(act/run {:runtime :podman :architecture "linux/amd64"})` for emulation.
Use keyword keys for the settings described here. Unknown keys, including
strings such as `"runtime"`, are ignored. Omit a setting to use its default;
explicit `nil` is invalid for every recognised setting.

`:platforms` is a string-to-string map that replaces the whole default map.
`{}` supplies no mappings and may let act prompt for an image. CLI `-P` or
`--platform` overrides matching labels only. Labels match by simple lowercase
conversion. Among matching project labels, the lexicographically greatest
original spelling wins. Only mappings with exactly one `=` take part in
precedence. Others pass through literally; labels are never rewritten.

Invalid project settings exit with status 2 before overrides, informational
operations, host observations or launch:

- An invalid `:runtime` fails even with a valid `:docker-host`. Omit the
  host to allow selection; explicit `nil`, `""`, whitespace-only strings
  and nonstrings are invalid.
- `:native` is the only `:architecture` keyword. Use a nonblank string
  like `"linux/amd64"`, not `:amd64` or `:linux/amd64`. Unknown native
  architectures omit the generated flag.
- Use booleans for `:pull?` and `:mount-daemon-socket?`, not `"false"` or
  `"true"`. Use a string for `:network`. `:command []` is invalid.
- Strings in settings (including collection entries) and arguments must not
  contain NUL characters.

`:mount-daemon-socket? true` removes the generated `--container-daemon-socket -`;
it neither selects nor guarantees a mount. An explicit CLI daemon-socket
option also suppresses this default.

For job execution, a project `:docker-host` takes precedence. In the default
`:auto` mode, a nonempty inherited `DOCKER_HOST` binds the endpoint; if
unset or empty, the task tries Docker, then Podman. `:runtime` values
`:docker` and `:podman` ignore the inherited host and select a discovery
path, not a guaranteed provider. A Docker socket can forward to Podman.

With the Docker CLI, the active context's absolute Unix socket is the only
Docker candidate. Failed inspection, unsupported transport or a failed ping
ends Docker discovery. Without the CLI, the task tries `/var/run/docker.sock`,
`$XDG_RUNTIME_DIR/docker.sock`, then `$HOME/.docker/run/docker.sock`, skipping
unset or nonabsolute bases. The first successful ping wins. In `:auto`,
Docker exhaustion still allows Podman discovery.

Automatic Podman discovery supports Linux and macOS without the Docker CLI.
On other platforms, set `:docker-host` explicitly. On Linux, set an absolute
`XDG_RUNTIME_DIR`; the task probes `$XDG_RUNTIME_DIR/podman/podman.sock`
directly. Make it available with `systemctl --user start podman.socket`.
On macOS, machine discovery needs the Podman CLI; start the configured
machine with `podman machine start`. Probing can trigger existing socket
activation; the task does not administer services or retry a bound endpoint.

When enabled, `--help`, `-l` and `-n` bypass adapter checkout checks and
runtime discovery. A disabled flag, an operand or a token after `--` does
not: for example, `-W -l` consumes `-l` as a workflow path. An explicit
project host still passes through. Listing does not verify a daemon, and
act handles its own dry-run prerequisites. Act also checks numeric syntax
and ranges, so setup errors can appear before an invalid `--concurrent-jobs`
or `--cache-server-port` value is reported.

Each Git inspection command, Docker context inspection, Podman machine
inspection and Unix API ping has a two-second deadline. Command output is
limited to 1 MiB each for stdout and stderr. Complete HTTP headers, including
the terminator, must fit in 8 KiB. Slow or oversized responses can cause
checkout refusal or make an endpoint appear unavailable. The deadline does
not cover direct metadata traversal, process cleanup or act itself.

Omit `:command` to find `act` on `PATH`. Otherwise supply a nonempty vector
of strings: an executable resolved by path or `PATH`, followed by optional
fixed wrapper arguments. For example, `["/opt/tools/act"]` needs no `PATH`.
You own installation and version pinning. If using a
wrapper or shim, preserve act's operation, argument parsing, argv and supplied
environment (including `DOCKER_HOST`); do not embed act options or install or
update tools from the wrapper.

Only the first executable is checked. If missing, the task reports how to
install or configure it and exits 1 without fallback. A failed start reports
`Could not run <name>: <reason>` and exits 1. A started process (including
a wrapper) inherits stdin, stdout and stderr; its exit status passes through
without retry. Wait exceptions propagate rather than becoming start errors.

Run jobs from an ordinary, self-contained clone. Linked worktrees and other
non-relocatable Git layouts are refused before launch. Use a regular clone
with the intended local edits instead. Even an ordinary clone can be refused
for local `include.path` or `includeIf` entries, `core.worktree` set to
anything other than literal `..`, promisor packs or partial-clone settings
(`extensions.partialclone`, `remote.*.promisor`, `remote.*.partialclonefilter`).
Check whether inherited `GIT_DIR`, `GIT_INDEX_FILE` or `GIT_OBJECT_DIRECTORY`
selects metadata outside the clone, even at the same revision. Filesystem
symlinks inside `.git` (including under `refs` or at `objects` or `objects/info`)
are refused. An ordinary symbolic `HEAD` is a Git reference, not a filesystem
symlink, and is supported.

The task leaves source copying to act. If a workflow needs repository
contents, include a checkout step such as `actions/checkout@v4`. Checkout
overrides in CLI flags or `.actrc`, or source changes made by the workflow,
can produce a successful run that does not include your edits.
If a workflow invokes Babashka inside a runner, the runner must also be able
to resolve the library dependency; a host-only `:local/root` may not work.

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
