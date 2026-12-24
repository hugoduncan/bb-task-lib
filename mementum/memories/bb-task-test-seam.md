🎯 Task entry points call `System/exit`, so never invoke `run` in the unit-test JVM. Exercise private functions via `@#'ns/effective-paths` or `@#'ns/run-task`. The shared `seam-test-utils/resolve-paths-contract-test!` assumes `["src" "test"]` defaults. For other defaults, assert exact result maps locally. Avoid vacuous checks like `(some? …)`; verify that breaking the behaviour fails the test.

An injected starter cannot prove exit wiring or stream inheritance. For pass-through tasks, run `bb <task>` in a subprocess with a fake executable first on PATH. Record NUL-delimited arguments separately from output. Assert the actual exit status and compare stdout and stderr separately as raw bytes.

If Babashka fails before the fake starts, the fake's record files do not exist. Return nil for them and put the exit status and stderr in the assertion message; otherwise a file-read exception hides the cause.

To test a missing program, set PATH to an empty directory, start bb by its absolute path, and load a copy of `src` through a relative `:paths` entry (absolute entries are rejected).

Also run this repository's own `bb.edn` entry with the fake, from the repository root. `bb tasks` and temporary consumer projects still pass when that entry's `:task` names a missing function.
