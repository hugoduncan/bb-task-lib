(ns hugoduncan.bb-task-lib.file-lengths-test
  (:require [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.seam-test-utils :as seam-test-utils]
            [hugoduncan.bb-task-lib.file-lengths :as file-lengths]))

(deftest effective-paths-test
  ;; Seam tests covering AC4-AC6 for file-lengths path resolution, via the
  ;; shared contract check pinned to this task's seam.
  (seam-test-utils/resolve-paths-contract-test!
   'file-lengths
   @#'file-lengths/effective-paths))

(deftest parse-opts-test
  (testing "parse-opts correctly handles options"
    (testing "--min-lines with argument"
      (let [parsed (@#'file-lengths/parse-opts ["--min-lines" "10"])]
        (is (= 10 (:min-lines parsed)))))

    (testing "--fail-above with argument"
      (let [parsed (@#'file-lengths/parse-opts ["--fail-above" "100"])]
        (is (= 100 (:fail-above parsed)))))

    (testing "positional paths are collected"
      (let [parsed (@#'file-lengths/parse-opts ["src" "test"])]
        (is (= ["src" "test"] (:paths parsed)))))))
