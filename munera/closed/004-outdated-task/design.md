# Design — Task 004: `outdated`

`bb outdated` builds one argument vector and starts the Clojure CLI once.
The Clojure CLI starts antq on the JVM. antq owns its options, its report, its
file edits and its exit status. The task owns only the start request and the
diagnostic for a failed start.

In this design, "the program" of R4, R7 and AC2–AC6 is the `clojure` command.

## Inherited conventions (R1)

No new project-wide decision is necessary.

- Task shape (`mementum/state.md`): the namespace
  `hugoduncan.bb-task-lib.outdated`, and a `bb.edn` entry `outdated` with
  `:doc`, `:requires` and `:task (outdated/run)`. The `:doc` says that the task
  reports outdated dependencies with antq and passes all arguments through.
- Entry point (task 002): `(run)` delegates to `(run {})`. `(run opts)` gives
  `*command-line-args*`, the opts and `babashka.process/process` to a private
  task function, and calls `System/exit` with its integer result.
- Launch boundary (`mementum/memories/bb-process-launch-boundary.md`): start
  and wait are separate. Only the start can produce a task diagnostic.

## Concepts

| Concept | Responsibility | Covers |
|---|---|---|
| Start request | A pure function of the arguments and the opts. It returns the complete request: the argument vector and stream inheritance. | R2, R3, R5, R6 |
| Launch | Starts the request once. Separates a failed start from every result of a started program. | R4, R7 |
| Entry point | Connects the command line and the process status to the launch. | R1, R4 |

## Start request (R2, R3, R5, R6)

The request is `{:cmd argv :inherit true}`. The argument vector has these
elements, in this order:

1. `clojure`
2. `-Sdeps`
3. One EDN string. It defines one alias, `:bb-task-lib/antq`, that has
   `:replace-deps` with only `com.github.liquidz/antq` at `:mvn/version`
   *version*, and `:replace-paths` with an empty vector.
4. `-M:bb-task-lib/antq`
5. `-m`
6. `antq.core`
7. Each command-line argument, unchanged and in order.

Rules:

- **Version.** *version* is the `:antq-version` of the opts if it is present,
  and otherwise the default `2.11.1276`. That is the release that the evidence
  in `task-decisions.md` used. The default is a constant of the namespace. No
  other opt exists. The `run` docstring describes the opt and its default.
- **EDN text.** The task makes the EDN string from a data structure with the
  printer, not by string concatenation. A version thus cannot change the
  structure of the EDN.
- **Arguments.** The task does not inspect, split, join or quote an argument.
  An absent argument list (`nil`) is the same as an empty one. Each argument is
  one element of the vector, so a space or an empty string stays literal. No
  shell is involved.
- **Isolation.** `:replace-deps` removes the project's and the user's `:deps`
  from the classpath, and `:replace-paths []` removes the `:paths`. The Clojure
  CLI thus does not resolve the project's dependencies. antq reads the
  dependency files itself, as data.
- **Directory.** The request names no directory, so the program runs in the
  task's current directory. The request is the same with and without a
  `deps.edn`.

Checked 2026-12-24 with Clojure CLI 1.12.8.1691 and Babashka 1.13.232, in a
project whose `deps.edn` has `:paths ["src"]` and one unresolvable dependency:

- The classpath of this request has only the antq jars. The CLI reports no
  resolution error.
- A script that this request ran received `--upgrade --force --help "a b" ""`
  as exactly those five arguments.
- antq reported `Failed to fetch` for the unresolvable dependency, and exit
  status 1.

### Data values

| Value | Trust | Type and domain | Treatment |
|---|---|---|---|
| Command-line arguments | Untrusted | Zero or more strings, flat | Appended as vector elements. Realised in full; the cost is linear. |
| `:antq-version` | Trusted (the project's `bb.edn`) | A string that is one Maven version | Put in the EDN data. Not validated. |
| Child stdin, stdout, stderr | Untrusted, opaque | Byte streams | Inherited. The task does not read, decode or buffer them. |
| Exit status | — | Integer, as the operating system reports it | Returned unchanged. |

The opts map is a caller contract, as in task 002. A value outside the domain
has no task diagnostic: the Clojure CLI starts, reports the problem and gives
the status (R4). A project can select a non-exact version; R6 constrains only
the default.

## Launch (R4, R7)

1. A private helper calls the starter with the request. It catches exceptions
   only around that call. It returns the started process or the exception.
2. **Failed start.** The task writes one line to stderr,
   `Could not run clojure: <reason>`, and returns 1. The reason is the message
   of the exception, verbatim. The task writes nothing to stdout, prints no
   stack trace and does not retry.
3. **Started.** Outside the handler, the task waits for the process and returns
   its exit status unchanged. The task writes nothing, for any status.

`:inherit true` gives the program the task's own stdin, stdout and stderr. The
confirmation prompt of `--upgrade` thus reads the task's stdin (AC9).

## Failure semantics

| Condition | Detected by | Policy |
|---|---|---|
| `clojure` is absent or cannot be executed | Launch | Diagnostic on stderr, status 1 (R7). No recovery. |
| Java is absent, antq cannot be downloaded, or `:antq-version` is wrong | Clojure CLI | The result of a started program: its output and status pass through (R4). |
| An outdated dependency, a fetch failure, an unknown option | antq | Pass through (R4). The task does not interpret the status. |
| The program ends on a signal | Operating system | The status that the process library reports passes through. |
| An exception during the wait | — | Propagates. It does not mean that the start failed, so it gets no launch diagnostic. |
| A dependency in `bb.edn` cannot be resolved | Babashka | The task does not start (R5). Outside the task. |

Errors are values at one place only: the launch helper returns the exception of
a failed start. The task has no recovery strategy and no defensive input check.

## Decisions

The alternatives and reasons are in `task-decisions.md`.

- Start the `clojure` command with an inline alias, not a `-Sdeps` `:deps`
  entry and not the `-T` tool interface.
- Start and wait, not process replacement.
- Find `clojure` on `PATH`. No install step and no `:command` opt.
- The opt is `:antq-version`.
- No shared launch helper with `vale`.

## Trade-offs

- A Babashka process stays alive while antq runs. Process replacement would
  not need it, and could also report a missing program. Start and wait follows
  the launch boundary convention, and a test can supply the starter.
- If only the Babashka process is terminated, antq can continue, also during
  `--upgrade`. `vale` has the same behaviour. The task adds no mechanism for
  this.
- The launch code repeats that of `vale.clj`. Extraction would change a
  closed task's code for one more user. The policy is the same in both; only
  the mechanism is repeated.
- The first run of a version downloads antq, and the Clojure CLI writes its
  download messages to stderr. This is output of the started program (R4).
- The Clojure CLI still reads the project's and the user's `deps.edn`, for
  example for `:mvn/repos`. A `deps.edn` that is not valid EDN stops the CLI
  before antq starts. That is the result of a started program.

## Acceptance review

Tests never call `run` (`mementum/memories/bb-task-test-seam.md`).

| Criterion | Supported by | Test surface |
|---|---|---|
| AC1 | Registration with `:doc` | `bb tasks` in this repository |
| AC2 | One request, no directory, no added argument | `bb outdated` in a subprocess. A fake `clojure` is first on `PATH`. It records its directory and its arguments, delimited by NUL. The project with `deps.edn` is this repository, which also tests its own registration. The other is temporary and has only `bb.edn`. The record has one invocation and ends at `antq.core`. |
| AC3 | Arguments rule | The same fake. The record after `antq.core` is exactly the five arguments. |
| AC4 | `:inherit true`; status returned unchanged | The fake copies its stdin to a file and writes distinct bytes, which include invalid UTF-8, to stdout and stderr. The test compares raw bytes and the status for 0, 1 and 3. |
| AC5 | Version and isolation rules | The start request function, called directly. The test reads the EDN string back and compares the complete vector. With `:antq-version`, only the version differs. A consumer project that registers `(outdated/run {:antq-version …})` shows the same through the fake's record. |
| AC6 | Failed start | Unit: a starter that throws `java.io.IOException` gives the diagnostic and 1; a child with a nonzero status, and a child that throws on the wait, give no diagnostic. Subprocess: `bb outdated` with a `PATH` that has no `clojure`. |
| AC7–AC10 | The request, as checked above | Manual, on temporary projects that load a copy of the library's `src` through `:paths` (`task-decisions.md`). The results go in `implementation.md`. |

Checked 2026-12-24 for the two subprocess surfaces:

- Babashka resolves the `:deps` of a consumer `bb.edn` with a fake `clojure`
  first on `PATH`, and the task then starts the fake.
- With `PATH` set to an empty directory, Babashka started by its absolute path,
  and the library on a relative `:paths` entry, `babashka.process/process`
  throws `java.io.IOException` with the message
  `Cannot run program "clojure": …`.

Each requirement R1–R7 has a concept above. The design leaves no part of the
requirements without cover.

## Noted, not blocking

- On Windows, `clojure` is often not an executable on `PATH`. The task then
  gives the R7 diagnostic. The requirements name no platform.
- R2 says that the task starts antq. The task starts `clojure`, which starts
  antq. R7 and AC6 thus apply to `clojure`: if Java is absent, `clojure`
  starts and reports the problem itself.
- The requirements do not fix the status of a failed start, only that it is
  nonzero. The design uses 1, as `vale` does. antq also uses 1, so only the
  diagnostic distinguishes the two.

Ready to plan.
