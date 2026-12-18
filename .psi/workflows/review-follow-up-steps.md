---
name: review-follow-up-steps
description: Execute newly added review follow-up items for a Munera task (steps profile)
tools:
  - read
  - bash
  - edit
  - write
skills:
  - work-independently
  - clojure-coding-standards
  - testing-without-mocks
  - implement-code
  - review-code-implementation
  - review-test-implementation
advertise: false
---
For the Munera task identified by {{input}}, execute any unchecked,
actionable, follow-up items in steps.md. Work independently.

- Find the unchecked follow up steps
- Clarify the steps using the task requirements, design and plan as needed.
- Address each unchecked step
- For consistency with the changes, update the code, tests, and docs that reference the
  subject of the step
- Review the changes made.  Strictly limit the scope of the review to the changes made.
  - use the review-code-implementation skill on code changes.
  - use the review-test-implementation skill on test changes..
  - Fix any issues identified.
- ensure linting and formatting checks pass

Use sun-agents to control your context growth.

Changes to design.md are only permitted when they are consistent with
the requirements.

If a step is completed, mark it done in steps.md. If a step cannot yet
be completed, leave it unchecked and record the blocking reason tersely,
concisely and precisely in implementation.md.

Commit when done.
