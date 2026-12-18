(ns hugoduncan.bb-task-lib.cljfmt-test
  (:require [clojure.test :refer [deftest is testing]]
            [babashka.fs :as fs]
            [hugoduncan.bb-task-lib.seam-test-utils :as seam-test-utils]
            [hugoduncan.bb-task-lib.cljfmt :as cljfmt]))

(deftest effective-paths-test
  ;; Seam tests covering AC4-AC7 for cljfmt path resolution: AC4-AC6 via the
  ;; shared contract check pinned to this task's seam; AC7 stays local.
  (seam-test-utils/resolve-paths-contract-test!
   'cljfmt
   @#'cljfmt/effective-paths)

  (testing "AC7 - --src is treated as positional path"
    (let [parsed (@#'cljfmt/parse-opts ["check" "--src"])
          result (@#'cljfmt/effective-paths parsed {})]
      ;; --src falls through to :else branch and becomes a literal path
      (is (= ["--src"] (:paths parsed)))
      ;; Since "--src" doesn't exist as explicit path, it's passed unfiltered
      (is (= ["--src"] (:paths result)))
      (is (false? (:no-paths? result)))))

  (testing "AC7 - positional src only uses explicit path"
    (fs/with-temp-dir [dir {}]
      (let [src-path (str dir "/src")
            _ (fs/create-dirs src-path)
            parsed (@#'cljfmt/parse-opts ["check" src-path])
            result (@#'cljfmt/effective-paths parsed {})]
        ;; Explicit path used, defaults ignored
        (is (= [src-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "parse-opts correctly handles subcommands and options"
    (testing "default command is check"
      (let [parsed (@#'cljfmt/parse-opts [])]
        (is (= "check" (:cmd parsed)))
        (is (= [] (:paths parsed)))))

    (testing "explicit fix subcommand"
      (let [parsed (@#'cljfmt/parse-opts ["fix"])]
        (is (= "fix" (:cmd parsed)))))

    (testing "--parallel flag"
      (let [parsed (@#'cljfmt/parse-opts ["--parallel"])]
        (is (true? (:parallel? parsed)))))

    (testing "--config with argument"
      (let [parsed (@#'cljfmt/parse-opts ["--config" "custom.edn"])]
        (is (= "custom.edn" (:config parsed)))))))
