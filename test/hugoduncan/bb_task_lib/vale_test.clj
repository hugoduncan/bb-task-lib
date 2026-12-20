(ns hugoduncan.bb-task-lib.vale-test
  (:require [babashka.fs :as fs]
            [babashka.process :as process]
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
  [args opts start-process]
  (let [out (java.io.StringWriter.)
        err (java.io.StringWriter.)
        launches (atom [])
        exit (binding [*out* out *err* err]
               (@#'vale/run-task args opts
                                 (fn [request]
                                   (swap! launches conj request)
                                   (start-process request))))]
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
             (task-result args {:default-paths unreadable-defaults} nil))
          (pr-str args)))))

(deftest no-paths-test
  ;; Neither missing nor empty defaults should reach the process boundary.
  (fs/with-temp-dir [root {}]
    (doseq [defaults [[(str (fs/path root "missing"))] []]]
      (is (= {:out "No paths to check.\n" :err "" :exit 0 :launches []}
             (task-result [] {:default-paths defaults} nil))
          (pr-str defaults)))))

(deftest launch-test
  ;; Construct one argv from independent overrides and preserve the child status.
  (fs/with-temp-dir [root {}]
    (let [doc (str (fs/create-dir (fs/path root "doc")))
          missing (str (fs/path root "missing"))
          defaults {:default-paths [doc missing]}
          command {:command ["bundle" "exec" "vale" "--fixed arg"]}]
      (doseq [[scenario args opts argv exit]
              [["built-in defaults without CLI arguments" nil {} ["vale" "."] 0]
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
                 (task-result args opts (fn [_] (delay {:exit exit}))))))))))

(deftest launch-failure-test
  ;; A failed start produces exactly one diagnostic and is never retried.
  (let [command ["bundle" "exec" "vale"]
        result (task-result ["my notes.md"] {:command command}
                            (fn [_] (throw (ex-info "denied" {}))))]
    (is (= {:out "" :err "Could not run bundle exec vale: denied\n"
            :exit 1 :launches [{:cmd (conj command "my notes.md") :inherit true}]}
           result))))

(deftest non-launch-exceptions-test
  ;; Resolution and waiting failures are not launch failures.
  (doseq [phase ["resolution" "wait"]]
    (testing phase
      (let [failure (ex-info (str phase " failed") {})
            fail (fn [_] (throw failure))
            [args opts start-process]
            (case phase
              "resolution" [[] {:default-paths (eduction (map fail) ["."])} nil]
              "wait" [["doc"] {} (fn [_] (delay (fail nil)))])
            err (java.io.StringWriter.)
            caught (binding [*err* err]
                     (try
                       (@#'vale/run-task args opts start-process)
                       (catch Exception error error)))]
        (is (identical? failure caught))
        (is (= "" (str err)))))))

(deftest task-listing-test
  ;; Consumers should be able to discover the task and its default path.
  (let [{:keys [exit out err]}
        @(process/process {:cmd ["bb" "tasks"]
                           :out :string :err :string})]
    (is (zero? exit) err)
    (is (re-find #"(?m)^vale\s+Check prose with Vale \(defaults to \.\)$" out))))
