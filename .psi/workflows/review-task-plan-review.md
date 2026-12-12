---
name: review-task-plan-review
description: Review Munera task plan and steps
tools:
  - read
  - bash
  - edit
  - write
skills:
  - work-independently
  - create-task
  - design-task
  - plan-task
  - review-task-plan
advertise: false
---
For the Munera task identified by {{input}}, read the task design, plan,
steps, and implementation notes.

Review the steps and plan with the review-task-plan skill.  Use a
sub-agent for each aspect of the plan to be checked. Merge findings.

Then:

1. add unchecked follow-up items to design-steps.md for every new actionable finding (create design-steps.md if it does not exist)
2. record any useful task implementation notes for future task steps
3. avoid duplicating review notes or design-steps that already exist
4. commit
5. if there is no new actionable feedback, say so explicitly

End your final response with exactly one of:
PASS_STATUS: ACTIONABLE_FEEDBACK
PASS_STATUS: REVIEW_COMPLETE
