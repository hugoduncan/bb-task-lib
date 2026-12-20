(ns hugoduncan.bb-task-lib.vale-test
  (:require [babashka.fs :as fs]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.vale :as vale]))

(deftest effective-paths-test
  ;; Check Vale's defaults and positional overrides using the real resolver.
  (let [resolve-paths @#'vale/effective-paths]
    (testing "the built-in default is the current directory"
      (is (= {:paths ["."] :no-paths? false}
             (resolve-paths {:paths []} {}))))
    (fs/with-temp-dir [root {}]
      (let [doc (str (fs/create-dir (fs/path root "doc")))
            missing (str (fs/path root "missing"))
            notes (str (fs/path root "my notes.md"))]
        (testing "only existing configured defaults remain"
          (is (= {:paths [doc] :no-paths? false}
                 (resolve-paths {:paths []} {:default-paths [doc missing]}))))
        (testing "all missing defaults and explicitly empty defaults produce no paths"
          (doseq [defaults [[missing] []]]
            (is (= {:paths [] :no-paths? true}
                   (resolve-paths {:paths []} {:default-paths defaults}))
                (str "defaults: " (pr-str defaults)))))
        (testing "explicit paths replace defaults without filtering or rewriting"
          (is (= {:paths [missing notes missing] :no-paths? false}
                 (resolve-paths {:paths [missing notes missing]}
                                {:default-paths [doc]}))))))))
