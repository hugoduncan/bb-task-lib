(ns hugoduncan.bb-task-lib.file-lengths-test
  (:require [clojure.test :refer [deftest is testing]]
            [babashka.fs :as fs]
            [hugoduncan.bb-task-lib.file-lengths :as file-lengths]))

(deftest effective-paths-test
  ;; Seam tests covering AC4-AC6 for file-lengths path resolution
  (testing "AC4 - zero-arg defaults with both src and test existing"
    (fs/with-temp-dir [dir {}]
      (let [src-path (str dir "/src")
            test-path (str dir "/test")
            _ (fs/create-dirs src-path)
            _ (fs/create-dirs test-path)
            parsed {:paths []}
            result (@#'file-lengths/effective-paths parsed {})]
        ;; When defaults exist, they are used (filtered by existence)
        (is (false? (:no-paths? result)))
        (is (some? (:paths result))))))

  (testing "AC5 - custom default-paths via opts"
    (fs/with-temp-dir [dir {}]
      (let [dev-path (str dir "/dev")
            _ (fs/create-dirs dev-path)
            parsed {:paths []}
            run-opts {:default-paths [dev-path]}
            result (@#'file-lengths/effective-paths parsed run-opts)]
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
            result (@#'file-lengths/effective-paths parsed run-opts)]
        ;; Positional paths override defaults entirely
        (is (= [lib-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "AC6 - missing explicit path is not dropped"
    (fs/with-temp-dir [dir {}]
      (let [missing-path (str dir "/does-not-exist")
            parsed {:paths [missing-path]}
            result (@#'file-lengths/effective-paths parsed {})]
        ;; Explicit paths are never filtered, even if missing
        (is (= [missing-path] (:paths result)))
        (is (false? (:no-paths? result))))))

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