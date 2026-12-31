- EVIDENCE_OBLIGATION (due: implementation): Exercise the documented project entry externally on success and lint failure; check reports, status and actual test invocation. Source: requirements.md R4 acceptance.
- EVIDENCE_OBLIGATION PLANNED: Exercise the documented project entry externally on success and lint failure; check reports, status and actual test invocation. Step: steps.md item 4.2.

### Slice 1 verification

- `bb test --nses hugoduncan.bb-task-lib.launch-test`: 5 tests, 19 assertions.
- With the wait temporarily inside the start handler, the focused suite
  reported six assertion failures: wait exception identity and silence were
  lost for both exception types and through the status-only projection.
- After restoration, `bb test` passed: 99 tests, 903 assertions. Formatting
  and lint checks passed for both changed Clojure files.
