- EVIDENCE_OBLIGATION (due: implementation): Exercise the documented project entry externally on success and lint failure; check reports, status and actual test invocation. Source: requirements.md R4 acceptance.
- EVIDENCE_OBLIGATION PLANNED: Exercise the documented project entry externally on success and lint failure; check reports, status and actual test invocation. Step: steps.md item 4.2.

### Slice 1 verification

- `bb test --nses hugoduncan.bb-task-lib.launch-test`: 5 tests, 19 assertions.
- With the wait temporarily inside the start handler, the focused suite
  reported six assertion failures: wait exception identity and silence were
  lost for both exception types and through the status-only projection.
- After restoration, `bb test` passed: 99 tests, 903 assertions. Formatting
  and lint checks passed for both changed Clojure files.

### Slice 2 verification

- `bb test --nses hugoduncan.bb-task-lib.verify-test`: 4 tests, 39 assertions.
  `bb test`: 103 tests, 942 assertions. Formatting and lint passed for both
  new Clojure files.
- Step 2.4: ran `bb verify` from a temporary consumer with a local dependency
  on this checkout. Three `sh child.sh` commands recorded start/completion,
  argument count, directory and environment in an independent event file.
  The record alternated A complete, B complete, A complete, each preceded by
  its own start. Both A invocations received `a b` as one argument; B read a
  supplied stdin line and exited explicitly with zero. All three observed the
  consumer root and inherited environment marker.
- The final A signaled readiness via FIFO and waited for a release line on
  stdin. Before release, stdout contained only the first two tool outputs and
  numbered passes. After release, the final output, third pass and overall
  success appeared in order; stderr was empty and the status was 0. Readiness
  and exit waits were bounded and the temporary consumer was removed.

### Step 3.1 verification

- `bb test --nses hugoduncan.bb-task-lib.verify-test`: 5 tests, 51 assertions.
  `bb test`: 104 tests, 954 assertions. Formatting and lint passed for both
  changed Clojure files.

### Step 3.2 verification

- `bb test --nses hugoduncan.bb-task-lib.verify-test`: 7 tests, 64 assertions.
  `bb test`: 106 tests, 967 assertions. Formatting and lint passed.
- The real child alternated writes totaling just over 1 MiB per stream.
  Both captures matched byte for byte under the 15-second timeout.
- Review found no production change needed. The scanner visits each byte at
  most once for LF detection and once for matching. It holds only the current
  run count; the runner carries only the exit status across checks, not the
  completed result or its captures.
