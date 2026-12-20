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

(defn- task-result
  "Capture task output and the launch requests reaching the process boundary."
  [args opts child-exit]
  (let [out (java.io.StringWriter.)
        err (java.io.StringWriter.)
        launches (atom [])
        exit (binding [*out* out *err* err]
               (@#'vale/run-task args opts
                                 (fn [request]
                                   (swap! launches conj request)
                                   (delay {:exit child-exit}))))]
    {:out (str out) :err (str err) :exit exit :launches @launches}))

(deftest invalid-arguments-test
  ;; Reject the first dash-prefixed argument before touching path defaults.
  (let [unreadable-defaults (eduction (map (fn [_]
                                             (throw (ex-info "Read defaults" {}))))
                                      ["."])]
    (doseq [[args invalid] [[["doc" "--help" "-x"] "--help"]
                            [["-x"] "-x"]
                            [["-"] "-"]
                            [["--"] "--"]]]
      (is (= {:out "" :err (str "Invalid argument: " invalid "\n")
              :exit 2 :launches []}
             (task-result args {:default-paths unreadable-defaults} 0))
          (pr-str args)))))

(deftest no-paths-test
  ;; Neither missing nor empty defaults should reach the process boundary.
  (fs/with-temp-dir [root {}]
    (doseq [defaults [[(str (fs/path root "missing"))] []]]
      (is (= {:out "No paths to check.\n" :err "" :exit 0 :launches []}
             (task-result [] {:default-paths defaults} 3))
          (pr-str defaults)))))

(deftest launch-test
  ;; Construct one argv from independent overrides and preserve the child status.
  (fs/with-temp-dir [root {}]
    (let [doc (str (fs/create-dir (fs/path root "doc")))
          missing (str (fs/path root "missing"))
          defaults {:default-paths [doc missing]}
          command {:command ["bundle" "exec" "vale" "--fixed arg"]}]
      (doseq [[scenario args opts argv exit]
              [["built-in defaults" [] {} ["vale" "."] 0]
               ["path override" [] defaults ["vale" doc] 1]
               ["command override" [] {:command ["bundle" "exec" "vale"]}
                ["bundle" "exec" "vale" "."] 2]
               ["both overrides" [] (merge defaults command)
                ["bundle" "exec" "vale" "--fixed arg" doc] 3]
               ["explicit paths" [missing "my notes.md" missing] defaults
                ["vale" missing "my notes.md" missing] 0]]]
        (testing scenario
          (is (= {:out "" :err "" :exit exit
                  :launches [{:cmd argv :inherit true}]}
                 (task-result args opts exit))))))))
