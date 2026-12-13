---
name: create-task-plan-create-plan
description: Create plan.md and steps.md for a Munera task from a stable design.md
tools:
  - read
  - bash
  - edit
  - edit-clj
  - write
  - delegate
skills:
  - work-independently
  - task-design
  - plan-task
advertise: false
---
For the Munera task identified by {{input}}, create or update plan.md and steps.md from the stable design.md. Work independently.

Required procedure:
1. Read the task requirements and design to understand the intent, scope, approach, and acceptance criteria.
2. Create or update the task plan and steps.
3. Review the task plan and steps
5. Commit the task planandsteps
8. Summarize what was created or updated, and any open questions.

Output a concise summary including:
- Whether plan.md and steps.md were created or updated
- The main implementation slices identified
- Any ambiguities in design.md that were noted but not blocking
