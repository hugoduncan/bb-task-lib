(ns hugoduncan.bb-task-lib.cljfmt-test
  (:require [clojure.test :refer [deftest is testing]]
            [babashka.fs :as fs]
            [hugoduncan.bb-task-lib.cljfmt :as cljfmt]))

(deftest effective-paths-test
  ;; Seam tests covering AC4-AC7 for cljfmt path resolution
  (testing "AC4 - zero-arg defaults with both src and test existing"
    (fs/with-temp-dir [dir {}]
      (let [src-path (str dir "/src")
            test-path (str dir "/test")
            _ (fs/create-dirs src-path)
            _ (fs/create-dirs test-path)
            parsed {:paths []}
            result (@#'cljfmt/effective-paths parsed {})]
        ;; When defaults exist, they are used (filtered by existence)
        (is (false? (:no-paths? result)))
        (is (some? (:paths result))))))

  (testing "AC5 - custom default-paths via opts"
    (fs/with-temp-dir [dir {}]
      (let [dev-path (str dir "/dev")
            _ (fs/create-dirs dev-path)
            parsed {:paths []}
            run-opts {:default-paths [dev-path]}
            result (@#'cljfmt/effective-paths parsed run-opts)]
        ;; Custom defaults are used when provided
        (is (= [dev-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "AC5 - custom default-paths overridden by positional"
    (fs/with-temp-dir [dir {}]
      (let [lib-path (str dir "/lib")
            dev-path (str dir "/dev")
            _ (fs/create-dirs lib-path)
            _ (fs/create-dirs dev-path)
            parsed {:paths [lib-path]}
            run-opts {:default-paths [dev-path]}
            result (@#'cljfmt/effective-paths parsed run-opts)]
        ;; Positional paths override defaults entirely
        (is (= [lib-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "AC6 - missing explicit path is not dropped"
    (fs/with-temp-dir [dir {}]
      (let [missing-path (str dir "/does-not-exist")
            parsed {:paths [missing-path]}
            result (@#'cljfmt/effective-paths parsed {})]
        ;; Explicit paths are never filtered, even if missing
        (is (= [missing-path] (:paths result)))
        (is (false? (:no-paths? result))))))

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