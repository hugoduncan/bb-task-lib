(ns hugoduncan.bb-task-lib.seam-test-utils
  "Shared contract check for the per-task `effective-paths` seams. Each task
  owns a seam pinned with its own defaults and access pattern (`@#'ns/fn`);
  this helper keeps the contract assertions in one place instead of four
  near-identical copies."
  (:require [babashka.fs :as fs]
            [clojure.test :refer [testing is]]))

(defn resolve-paths-contract-test!
  "Assert the AC4-AC6 path-resolution contract against one task's
  `effective-paths` seam fn.

  Deliberately not covered (user decision 2026-12-18): the AC4 \"only src\"
  and \"neither exists\" sub-cases and the R6 \"No paths to ...\" message,
  which are reachable only through `run`, which calls `System/exit`. The
  helper's AC3 test covers `:no-paths?`."
  [effective-paths]
  (testing "AC4 - zero-arg run falls back to built-in [\"src\" \"test\"]"
    ;; Run from the repo root, where both src and test exist.
    (let [result (effective-paths {:paths []} {})]
      (is (= ["src" "test"] (:paths result)))
      (is (false? (:no-paths? result)))))

  (testing "AC5 - custom default-paths via opts"
    (fs/with-temp-dir [dir {}]
      (let [dev-path (str dir "/dev")
            _ (fs/create-dirs dev-path)
            result (effective-paths {:paths []} {:default-paths [dev-path]})]
        ;; Custom defaults are used when provided
        (is (= [dev-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "AC5 - custom default-paths overridden by positional"
    (fs/with-temp-dir [dir {}]
      (let [lib-path (str dir "/lib")
            dev-path (str dir "/dev")
            _ (fs/create-dirs lib-path)
            _ (fs/create-dirs dev-path)
            result (effective-paths {:paths [lib-path]}
                                    {:default-paths [dev-path]})]
        ;; Positional paths override defaults entirely
        (is (= [lib-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "AC6 - missing explicit path is not dropped"
    (fs/with-temp-dir [dir {}]
      (let [missing-path (str dir "/does-not-exist")
            result (effective-paths {:paths [missing-path]} {})]
        ;; Explicit paths are never filtered, even if missing
        (is (= [missing-path] (:paths result)))
        (is (false? (:no-paths? result)))))))
