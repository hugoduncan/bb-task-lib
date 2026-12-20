# Task 002 — Vale prose check

`bb vale` chooses paths and runs one command. The consumer supplies the
command and `.vale.ini`; the command owns file selection, diagnostics and
status. The task neither installs tools nor inspects wrappers or configuration.

## Project conventions (R1, R5, R6)

Register `vale` in `bb.edn` with `:doc` describing the prose check and its
`.` default, `:requires` aliasing `hugoduncan.bb-task-lib.vale` as `vale`,
and `:task` calling `(vale/run)`. In `src/hugoduncan/bb_task_lib/vale.clj`,
`(run)` delegates to `(run {})`. `(run opts)` passes `*command-line-args*`,
opts and the process starter to a private task function and calls
`System/exit` with its integer result. This keeps exit out of unit tests.

The consumer's trusted opts map has two independent replacements:

- `:default-paths`: a flat vector of zero or more path strings, normally
  `["."]`. An explicit empty vector means no defaults.
- `:command`: a nonempty vector of strings, normally `["vale"]`. The first
  element names the program; any others are fixed arguments. The command
  must accept appended paths.

These are caller contracts, not another configuration language. Malformed
opts have no defined task diagnostic. No new project-wide policy is needed.

## Task decisions and outcomes

The private task function handles the following cases in order. Each task
message below is the entire output on the named stream, followed by one
newline; the other stream stays empty.

1. **Validate CLI arguments (R2).** Scan the zero or more untrusted strings
   from left to right. On the first starting with `-` (including `-` or
   `--`), write `Invalid argument: <argument>` to stderr and return 2.
   Do not resolve paths or launch. There is no flag parser or escape mode;
   use Vale directly for options. This check does not apply to configured
   defaults or command elements.
2. **Choose paths (R1).** Private `effective-paths` takes the validated
   arguments as `{:paths args}` and the run opts. Pass the arguments and
   selected defaults to `hugoduncan.bb-task-lib.default-paths/resolve-paths`.
   Return its `{:paths [...] :no-paths? bool}` unchanged. Explicit paths
   replace defaults, preserving spelling, order, duplicates and missing
   paths. Only defaults are existence-filtered. If `:no-paths?` is true,
   write `No paths to check.` to stdout and return 0 without launching.
3. **Start once (R3, R4).** Append the nonempty path vector to the command
   vector. Pass the resulting argv as `:cmd` with `:inherit true` to
   `babashka.process/process`. Do not join or tokenize arguments. A private start helper catches
   exceptions only around the starter call and returns either the child or
   the launch exception. On failure, write
   `Could not run <command>: <reason>` to stderr and return 1, without a
   trace or retry. Join only the original command elements with single
   spaces for display; use the exception message verbatim as the reason.
4. **Wait (R3).** Outside the launch handler, dereference the started
   process and return its `:exit` unchanged. Both streams go directly to
   the caller. Add nothing, even for exit 2, missing configuration or a
   wrapper that fails to find Vale. Unexpected filesystem or wait exceptions
   propagate; neither means the program could not start.

The validation pass and fully realized argv cost linear time and space in
argument count, apart from filesystem checks on defaults. One vector keeps
spaces literal and avoids shell quoting. Starting then waiting keeps a parent
process alive, unlike process replacement, but separates launch failure from
all child outcomes without capturing, decoding or buffering child output.

## Acceptance review

Use `@#'vale/effective-paths` and `@#'vale/run-task`, never `run` in
unit tests. Exercise absent CLI arguments as `nil` at the task seam and
check discovery through `bb tasks`. Assert the exact path result locally: the shared test helper
hardcodes `["src" "test"]`, not `["."]`. A fake starter records calls and
returns a dereferenceable exit result or throws a controlled launch exception.
Capture task output separately. For inherited streams, run a subprocess with
fake `vale` and `bundle` executables first on its PATH and capture its two
streams separately. The POSIX shell fixtures append NUL-delimited argv to a
temporary file so a run can show exact arguments, repeated launches, or no
launch independently of stdout and stderr. No installed Vale or real wrapper
is needed.

| Requirement | Observable check |
| --- | --- |
| R5, R6 | `bb tasks` describes `vale`; no arguments produce exactly `["vale" "."]`. |
| R1, R5 | For `["doc" "missing"]` with only `doc` present, expect `["vale" "doc"]`. With neither present or empty defaults, assert the exact no-path output, status 0 and zero starts. |
| R1, R3 | With those defaults, `missing 'my notes.md'` yields one call with `["vale" "missing" "my notes.md"]`. |
| R2 | `doc --help -x` reports only `--help`; `-x` reports `-x`. Assert exact stderr, empty stdout, status 2 and no resolver or starter call. |
| R3, R5 | Overriding only the command yields `["bundle" "exec" "vale" "."]`. For both commands compare distinct stdout and stderr byte-for-byte and status for 0, 1, 2 and 3, including the custom program's own failure. |
| R4 | For that custom command, throw a launch error with message `denied`; expect exactly `Could not run bundle exec vale: denied\n` on stderr, empty stdout and status 1. |
