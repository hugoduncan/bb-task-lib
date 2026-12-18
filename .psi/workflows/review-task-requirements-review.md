---
name: review-task-requirements-review
description: Review the selected Munera task's current requirements
advertise: false
tools:
  - read
  - bash
  - edit
  - write
  - delegate
skills:
  - work-independently
  - review-task-requirements
  - minimal-requirements-challenge
---
Review the Munera task selected by {{input}}. Use that selector to locate one task
in this worktree. If the selection is missing or ambiguous, report a blocker.

Do not commit.

Read the selected task's current requirements.
Do not read a design, plan, or implementation as a source of requirements.
Use a sub-agent to resolve any references that you need.

Apply the requirements review skill.  Use a sub-agent for each aspect of
the requirements to be checked.

Apply the minimal-requirements-challenge skill.

For each choice that only a human can settle, including an ungranted
policy exception, record or reuse an entry in `requirements-questions.md`.
The only allowed write is to record unanswered human
choices in the selected task’s `requirements-questions.md`.

Append each new entry in this form, with its answer blank:

```text
- [ ] REQUIREMENTS_QUESTION: <question>
  Answer:
```
Only the human answers or checks such an unanswered question.

For each correctable finding, identify the affected requirement, cite the record
(path and relevant decision or answer), and explain what it settles. Report any
blocker or outstanding choice before the status line. End with exactly one of the
following lines, at column zero, with one ASCII space after the colon and no
other whitespace or text on that line:

Commit

- `PASS_STATUS: REVIEW_COMPLETE` only for a complete review with no findings.
- `PASS_STATUS: ACTIONABLE_FEEDBACK` for findings or any failure that prevents
  completion. The question gate, not this reviewer, will classify blockers.
