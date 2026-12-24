# Design — Task 005: `lychee`

`bb lychee` validates the command line, selects the paths, builds one argument
vector and starts `lychee` once. lychee owns the check, its report, its
configuration file and its exit status. The task owns the argument vector, two
messages of its own (an invalid argument, no paths) and the diagnostic for a
failed start.

In this design, "the program" is the `lychee` command.

## Inherited conventions (R1)

No new project-wide decision is necessary.

- Task shape (`mementum/state.md`): the namespace
  `hugoduncan.bb-task-lib.lychee`, and a `bb.edn` entry `lychee` with `:doc`,
  `:requires` and `:task (lychee/run)`. The `:doc` says that the task checks
  links with lychee, offline, and that the default path is `.`.
- Entry point (task 002): `(run)` delegates to `(run {})`. `(run opts)` gives
  `*command-line-args*`, the opts and `babashka.process/process` to a private
  task function, and calls `System/exit` with its integer result.
- Paths (task 003): `default-paths/resolve-paths` owns the choice between
  explicit and default paths, and the existence filter for default paths.
- Argument validation (task 002, R2): the first argument that starts with `-`
  is rejected before paths are selected.
- Launch boundary (`mementum/memories/bb-process-launch-boundary.md`): start
  and wait are separate. Only the start can produce a task diagnostic.

## Concepts

| Concept | Responsibility | Covers |
|---|---|---|
| Argument validation | Rejects the command line if an argument starts with `-`. Runs first. | R5 |
| Path selection | Gives the command-line paths, or the default paths that exist, or the fact that there is none. Delegates to the shared path helper. | R4 |
| Start request | A pure function of the opts and the selected paths. It returns the complete request: the argument vector and stream inheritance. | R2, R3 |
| Launch | Starts the request once. Separates a failed start from every result of a started program. | R6, R7 |
| Entry point | Connects the command line and the process status to the other concepts. | R1, R6 |

The order is fixed: validation, path selection, start request, launch. Each
concept receives only values that the one before it has accepted, so none
repeats a check.

## Argument validation (R5)

- An argument is invalid if it starts with `-`. This includes `-` and `--`.
- The task reports only the first invalid argument, in command-line order. It
  writes `Invalid argument: <argument>` and a newline to stderr, writes nothing
  to stdout, and returns 2.
- Validation does not read the file system, so the result is the same when no
  default path exists (AC6).
- Every other argument is a path. The task does not inspect it further. The
  words `check` and `fix` are paths.

## Path selection (R4)

- The explicit paths are the validated command-line arguments. The default
  paths are the `:default-paths` of the opts if the key is present, and
  otherwise `["."]`.
- The shared helper gives the result. Explicit paths are unchanged, unfiltered
  and in order. Default paths keep their order and spelling, and those that do
  not exist are dropped.
- The existence filter treats a default path as literal, so a glob such as
  `doc/*.md` is normally dropped. The task adds no glob support. lychee can
  read glob characters in a path that it receives.
- If the helper reports no paths, the task writes `No paths to check.` and a
  newline to stdout, writes nothing to stderr, and returns 0. It builds no
  request. This applies to default paths that are all absent, and to
  `:default-paths []`.

## Start request (R2, R3)

The request is `{:cmd argv :inherit true}`. The argument vector has these
elements, in this order:

1. `lychee`
2. Each default option, unchanged and in order.
3. Each selected path, unchanged and in order.

Rules:

- **Default options.** They are the `:default-options` of the opts if the key
  is present, and otherwise `["--offline" "--include-fragments"]`. The built-in
  value is a constant of the namespace. A present value replaces it completely;
  the task never merges the two. `[]` gives no options.
- **Independence.** `:default-options` and `:default-paths` do not affect each
  other, and command-line paths do not affect the options.
- **Elements.** The task does not inspect, split, join or quote an option or a
  path. Each is one element of the vector, so a space stays literal. No shell
  is involved.
- **Program.** The program name is the constant `lychee`, found on `PATH`. No
  opt replaces it.
- **Directory.** The request names no directory, so the program runs in the
  task's current directory.

Checked 2026-12-24 with lychee 0.24.2: `--offline --exclude "a b" .` checks
`.` and reports a broken relative link. `--exclude` takes one value, so the
path that follows it stays an input.

### Documentation

The `run` docstring describes both opts and their built-in values. It says that
`:default-options` replaces all the built-in options, and that each default
path is a literal file or directory, not a glob.

`README.md` gets a section, as for `vale` and `outdated`. It has the
registration, the two opts with the same two rules, and these limits:

- lychee must be on `PATH`. The command line accepts only paths.
- An option that needs a value must have it in `:default-options`.
- A check that finds no documents exits 0. For a directory, lychee skips hidden
  files and files that Git ignores.
- Status 2 can mean a broken link, an option that lychee rejects, or an
  argument that the task rejects. The message distinguishes them.

### Data values

| Value | Trust | Type and domain | Treatment |
|---|---|---|---|
| Command-line arguments | Untrusted | Zero or more strings, flat | Validated (R5), then explicit paths. Realised in full; the cost is linear. |
| `:default-paths` | Trusted (the project's `bb.edn`) | A vector of zero or more path strings | Filtered by existence. Not validated. |
| `:default-options` | Trusted (the project's `bb.edn`) | A vector of zero or more strings, each one complete lychee argument | Put in the vector. Not validated. |
| Child stdin, stdout, stderr | Untrusted, opaque | Byte streams | Inherited. The task does not read, decode or buffer them. |
| Exit status | — | Integer, as the operating system reports it | Returned unchanged. |

The opts map is a caller contract, as in tasks 002 and 004. A value outside the
domain has no task diagnostic. Two cases are inside the domain and have a
defined result that the project owns:

- A default path that starts with `-` is not rejected. R5 applies to the
  command line only. lychee reads it as an option.
- A default option without its value can take the first path as that value.
  lychee decides the result (R6), which can be a check of fewer paths with
  status 0.

Only the rule for a present key is defined. A key whose value is `nil` is
outside the domain.

## Launch (R6, R7)

1. A private helper calls the starter with the request. It catches exceptions
   only around that call. It returns the started process or the exception.
2. **Failed start.** The task writes one line to stderr,
   `Could not run lychee: <reason>`, and returns 1. The reason is the message
   of the exception, verbatim. The task writes nothing to stdout, prints no
   stack trace and does not retry.
3. **Started.** Outside the handler, the task waits for the process and returns
   its exit status unchanged. The task writes nothing, for any status.

`:inherit true` gives the program the task's own stdin, stdout and stderr.

## Failure semantics

| Condition | Detected by | Policy |
|---|---|---|
| An argument starts with `-` | Argument validation | Message on stderr, status 2 (R5). Nothing starts. |
| No default path exists | Path selection | Message on stdout, status 0 (R4). Nothing starts. Not an error. |
| `lychee` is absent or cannot be executed | Launch | Diagnostic on stderr, status 1 (R7). No recovery. |
| A broken link, an explicit path that does not exist, an option that lychee rejects, a `lychee.toml` that is not valid | lychee | The result of a started program: its output and status pass through (R6). The task does not interpret the status. |
| The program ends on a signal | Operating system | The status that the process library reports passes through. |
| An exception during the wait | — | Propagates. It does not mean that the start failed, so it gets no launch diagnostic. |

Errors are values at one place only: the launch helper returns the exception of
a failed start. The other outcomes are integer results of the task function.
The task has no recovery strategy, and its only input check is R5.

## Decisions

The user's choices and their reasons are in `task-decisions.md`: no
subcommands, the built-in defaults, replacement of the options, and a command
line of paths only. The design adds these task-level decisions. None is
project-wide.

- **A namespace of its own, with the structure of `vale.clj`.** Alternative: a
  launch helper shared with `vale` and `outdated`. Task 004 said to reconsider
  it when a third task needs it, and this is the third. Reconsidered, and not
  chosen for this task: it changes the code of two closed tasks, which is a
  separate concern and can be a task of its own. Nothing here prevents it.
- **No `:command` opt.** `vale` has one. R3 and R4 name only `:default-options`
  and `:default-paths`, and `:default-options` already gives a project its
  options. Alternative: accept `:command` for consistency with `vale`. Not
  chosen, because it adds a second way to set options and is not required.
- **Start and wait, not process replacement.** As in tasks 002 and 004. It
  follows the launch boundary convention, and a test can supply the starter.
- **Status 1 for a failed start.** R7 requires only nonzero. `vale` and
  `outdated` use 1.
- **The built-in options are one constant vector.** Alternative: a boolean opt
  for each built-in option. Not chosen: it needs a merge rule, which the user's
  decision on replacement excludes.

## Trade-offs

- A project that sets `:default-options` must repeat each built-in option that
  it wants to keep. Without `--offline`, its web links are checked. Without
  `--include-fragments`, its `#heading` anchors are not. `lychee.toml` can also
  set both. This follows from the user's decision on replacement.
- lychee's status 1 (an input path that does not exist) is the same as the
  task's status for a failed start. Only the diagnostic distinguishes them.
- lychee's status 2 (a broken link, or an option that it rejects) is the same
  as the task's status for an invalid argument. Only the message distinguishes
  them.
- A Babashka process stays alive while lychee runs. If only that process is
  terminated, lychee can continue. `vale` has the same behaviour, and lychee
  does not edit the documents that it checks.
- The launch code repeats that of `vale.clj` and `outdated.clj`.

## Acceptance review

Tests never call `run` (`mementum/memories/bb-task-test-seam.md`). The
subprocess surface is `bb lychee` in a temporary project, with a fake `lychee`
first on `PATH`. The fake records its directory and its arguments, delimited by
NUL, in files apart from its output. A project that needs opts registers
`(lychee/run {…})` in its own `bb.edn`.

| Criterion | Supported by | Test surface |
|---|---|---|
| AC1 | Registration with `:doc` | `bb tasks` in this repository |
| AC2 | Start request with both built-in values; no directory | Subprocess. The record has one invocation, the task's directory, and exactly the three arguments. |
| AC3 | Explicit paths are unfiltered and replace only the paths | Subprocess. `missing` does not exist. The record is the two built-in options and the three paths. |
| AC4 | Replacement rule for options | Subprocess, for `["--exclude" "a b"]` and for `[]`. Unit: the start request for project options with command-line paths has those options and those paths, and no built-in option (R4). |
| AC5 | Path selection with `:default-paths` | Subprocess, for one path present and for none. In the second case the record files do not exist, and the test compares stdout, stderr and the status. |
| AC6 | Validation before path selection | Subprocess, with and without an existing default path. The record files do not exist. A unit test of the task function can also show that the path helper is not reached, as in `vale_test.clj`. |
| AC7 | `:inherit true`; status returned unchanged | Subprocess. The fake writes distinct bytes, which include invalid UTF-8, to stdout and stderr. The test compares raw bytes and the status for 0, 1, 2 and 3. |
| AC8 | Failed start | Unit: a starter that throws `java.io.IOException` gives the diagnostic and 1; a child with a nonzero status, and a child that throws on the wait, give no diagnostic. Subprocess: `bb lychee` with a `PATH` that has no `lychee`. |
| AC9, AC10 | The request with the built-in values | Manual, with a real lychee on a temporary project. The version and the results go in `implementation.md`. |

Each requirement R1–R7 has a concept above. The "Behaviour relied on" of the
requirements needs no design: the shared helper and lychee supply it. The
design leaves no part of the requirements without cover.

Evidence obligations: the task has no `implementation.md`, so none is open at
design.

## Noted, not blocking

- R2 says the task starts lychee "with the default options and then the
  selected paths, and nothing else". The design reads this as the arguments.
  The inherited environment and stdin are not arguments.
- The requirements do not fix the status of a failed start, only that it is
  nonzero. The design uses 1.
- The requirements do not say what a `nil` value of an opt means. The design
  puts it outside the domain and gives it no diagnostic.
- The requirements do not name a platform. If `lychee` is not an executable on
  `PATH`, the task gives the R7 diagnostic.
- The "Known limits" of the requirements stay as they are: a URL on the command
  line is a path to the task, and lychee fetches it.

Ready to plan.
