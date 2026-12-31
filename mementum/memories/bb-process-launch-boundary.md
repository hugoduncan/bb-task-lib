🔁 In pass-through tasks, distinguish failure to start a program from failure reported by the program. For status alone, require `hugoduncan.bb-task-lib.launch` as `launch` and call `(launch/exit-status request program-name start-process)` from the task's private `run-task`; do not write another handler, diagnostic or dereference in the task. The task still builds the complete request (including `:inherit true`) and the diagnostic name, and its `run` supplies `babashka.process/process` and calls `System/exit`.

For captured output or to distinguish a failed start from child exit 1, use `launch/result` with the same arguments. It returns the complete child result map or nil after diagnosing a failed start. `exit-status` maps nil to 1.

The shared rule: catch exceptions only around the start. Dereference the child outside that handler and return its `:exit` unchanged. Even a wrapper reporting a missing tool is a child outcome, not a launch failure.

If you change the helper, test the distinction with starters throwing both `java.io.IOException` and `ex-info` (either fixture alone can hide an overly narrow catch), a child returning nonzero, and a child throwing on dereference. Only a failed start should trigger the diagnostic. Confirm that moving the dereference into the handler fails the wait test.
