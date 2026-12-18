(ns hugoduncan.bb-task-lib.clj-kondo-test
  (:require [clojure.test :refer [deftest is testing]]
            [babashka.fs :as fs]
            [hugoduncan.bb-task-lib.seam-test-utils :as seam-test-utils]
            [hugoduncan.bb-task-lib.clj-kondo :as clj-kondo]))

(deftest effective-paths-test
  ;; Seam tests covering AC4-AC7 for clj-kondo path resolution: AC4-AC6 via
  ;; the shared contract check pinned to this task's seam; AC7 stays local.
  (seam-test-utils/resolve-paths-contract-test!
   'clj-kondo
   @#'clj-kondo/effective-paths)

  (testing "AC7 - --src is treated as positional path"
    (let [parsed (@#'clj-kondo/parse-opts ["--src"])
          result (@#'clj-kondo/effective-paths parsed {})]
      ;; --src falls through to :else branch and becomes a literal path
      (is (= ["--src"] (:paths parsed)))
      ;; Since "--src" doesn't exist as explicit path, it's passed unfiltered
      (is (= ["--src"] (:paths result)))
      (is (false? (:no-paths? result)))))

  (testing "AC7 - positional src only uses explicit path"
    (fs/with-temp-dir [dir {}]
      (let [src-path (str dir "/src")
            _ (fs/create-dirs src-path)
            parsed (@#'clj-kondo/parse-opts [src-path])
            result (@#'clj-kondo/effective-paths parsed {})]
        ;; Explicit path used, defaults ignored
        (is (= [src-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "parse-opts correctly handles options"
    (testing "--parallel flag"
      (let [parsed (@#'clj-kondo/parse-opts ["--parallel"])]
        (is (true? (:parallel? parsed)))))

    (testing "--fail-level with argument"
      (let [parsed (@#'clj-kondo/parse-opts ["--fail-level" "warning"])]
        (is (= "warning" (:fail-level parsed)))))

    (testing "--copy-configs flag"
      (let [parsed (@#'clj-kondo/parse-opts ["--copy-configs"])]
        (is (true? (:copy-configs? parsed)))))

    (testing "--classpath with argument"
      (let [parsed (@#'clj-kondo/parse-opts ["--classpath" "my-cp"])]
        (is (= "my-cp" (:classpath parsed)))))))
