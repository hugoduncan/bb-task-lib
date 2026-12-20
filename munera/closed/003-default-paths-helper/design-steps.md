# Design steps

- [x] clj-kondo: resolve paths only on the lint branch and pass `--copy-configs` through untouched, as today; state explicitly in tests/docs that `:default-paths` has no effect on `--copy-configs`, so a consumer setting project defaults is not surprised by them being ignored.
- [x] trailing-newline: record how the helper replaces only the existence-filtering step inside `check-files`; the existing `:defaults?` key and its tests (which pin `:paths ["src" "test"] :defaults? true` from `parse-opts`) must keep their current meaning, or those tests are updated in the same slice — decide one and write it down.

  Resolved (user, 2026-12-18): clj-kondo — no problem, `--copy-configs` uses no paths; no docs/tests. trailing-newline — adopt the shared shape; `:defaults?` removed and its tests updated in the same change.
