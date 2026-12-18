(ns hugoduncan.bb-task-lib.default-paths-test
  (:require [clojure.test :refer [deftest is testing]]
            [babashka.fs :as fs]
            [hugoduncan.bb-task-lib.default-paths :as default-paths]))

(deftest resolve-paths-test
  ;; Tests the resolve-paths function covering explicit paths, defaults
  ;; filtered by existence, and no-paths detection
  (testing "AC1 - defaults filtered by existence"
    ;; No explicit paths, defaults ["src" "missing"], only src exists → [src]
    (fs/with-temp-dir [dir {}]
      (let [dir-str   (str dir)
            src-path  (str dir-str "/src")
            _         (fs/create-dirs src-path)
            result    (default-paths/resolve-paths [] [src-path (str dir-str "/missing")])]
        (is (= [src-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "AC2 - explicit paths not filtered"
    ;; Explicit ["missing"] → ["missing"] (not filtered by existence)
    (let [result (default-paths/resolve-paths ["missing"] ["src" "test"])]
      (is (= ["missing"] (:paths result)))
      (is (false? (:no-paths? result)))))

  (testing "AC3 - all defaults missing yields no-paths?"
    ;; No explicit paths, all defaults missing → {:paths [] :no-paths? true}
    (let [result (default-paths/resolve-paths [] ["nonexistent1" "nonexistent2"])]
      (is (= [] (:paths result)))
      (is (true? (:no-paths? result)))))

  (testing "explicit empty seq falls through to defaults"
    ;; Empty explicit paths treated as absent, use defaults
    (fs/with-temp-dir [dir {}]
      (let [dir-str   (str dir)
            src-path  (str dir-str "/src")
            _         (fs/create-dirs src-path)
            result    (default-paths/resolve-paths [] [src-path])]
        (is (= [src-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "order preserved for explicit paths"
    ;; Explicit path order is preserved, not sorted or normalized
    (let [result (default-paths/resolve-paths ["c" "a" "b"] ["src" "test"])]
      (is (= ["c" "a" "b"] (:paths result)))
      (is (false? (:no-paths? result)))))

  (testing "mixed defaults - some exist, some missing"
    ;; Only existing defaults appear in output
    (fs/with-temp-dir [dir {}]
      (let [dir-str   (str dir)
            src-path  (str dir-str "/src")
            test-path (str dir-str "/test")
            _         (fs/create-dirs src-path)
            _         (fs/create-dirs test-path)
            result    (default-paths/resolve-paths [] 
                                                   [src-path 
                                                    (str dir-str "/missing1")
                                                    test-path
                                                    (str dir-str "/missing2")])]
        (is (= [src-path test-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "explicit paths bypass defaults entirely"
    ;; When explicit paths exist, defaults are not checked at all
    (fs/with-temp-dir [dir {}]
      (let [dir-str   (str dir)
            src-path  (str dir-str "/src")
            _         (fs/create-dirs src-path) ; exists but won't be used
            result    (default-paths/resolve-paths ["lib"] [src-path])]
        (is (= ["lib"] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "vector explicit paths are returned as vector"
    ;; Explicit input can be any seq, output is always a vector
    (let [result (default-paths/resolve-paths '("a" "b") ["src"])]
      (is (vector? (:paths result)))
      (is (= ["a" "b"] (:paths result))))))