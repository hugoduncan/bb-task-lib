# Requirements questions — Task 004

- [x] OWNER_CORRECTION: `scope.md`, Invariants: change "A dependency that cannot be resolved must not prevent the report." to "A dependency in `deps.edn` that cannot be resolved must not prevent the report." Resolves review finding F1 (R5): Babashka resolves `bb.edn` `:deps` before it runs a task, and consumers get this library through those `:deps` (`README.md`, introduction). An unresolvable `bb.edn` dependency thus stops `bb outdated` before the task starts. Checked 2026-12-24: `bb -Sdeps '{:deps {no.such/lib {:mvn/version "9.9.9"}}}' tasks` stops with `Error building classpath`.
  Answer: Accepted by the owner, 2026-12-24. `scope.md`, Invariants, now has the new text.
