# Implementation Log — Task 003

## Slice 1 — Helper namespace + unit tests (COMPLETED)

### Step 1.1 — Create default_paths.clj

**File created**: `src/hugoduncan/bb_task_lib/default_paths.clj`

Implemented `resolve-paths` exactly per design specification:
- Returns `{:paths [...] :no-paths? bool}`
- Explicit paths (when non-empty) are returned unchanged as a vector, order preserved
- Defaults filtered by existence via `fs/exists?`
- `:no-paths?` is true only when defaults used and none exist

Single function, no other exports. Namespace alias matches namespace name (hyphenated).

**Check**: ✅ Compiles under bb (`bb -e "(require 'hugoduncan.bb-task-lib.default-paths)"`)

### Step 1.2 — Unit tests for resolve-paths

**File created**: `test/hugoduncan/bb_task_lib/default_paths_test.clj`

Comprehensive test coverage using temp-dir fixtures:
- **AC1** ✅ — No explicit, defaults filtered by existence → only existing paths returned
- **AC2** ✅ — Explicit `["missing"]` → not filtered, returned unchanged
- **AC3** ✅ — No explicit, all defaults missing → `{:paths [] :no-paths? true}`

Additional coverage:
- Empty explicit seq falls through to defaults
- Order preserved for explicit paths (no sorting/normalization)
- Mixed defaults (some exist, some missing)
- Explicit paths bypass defaults entirely
- Vector output type guaranteed

**Check**: ✅ All 6 tests pass (81 assertions), 0 failures, 0 errors

## Implementation Notes

- Helper is pure data transformation with no side effects except `fs/exists?` checks
- Follows clojure-coding-standards: docstring before args vector, explicit arguments
- Tests follow testing-without-mocks: state-based, narrow, using real filesystem via temp-dir
- No mocking — all tests exercise real behavior