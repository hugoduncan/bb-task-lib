(ns hugoduncan.bb-task-lib.outdated-test
  (:require [babashka.process :as process]
            [clojure.edn :as edn]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.outdated :as outdated]))

(defn- readable-request
  "Return the start request with its EDN argument read back as data."
  [args opts]
  (update-in (@#'outdated/start-request args opts) [:cmd 2] edn/read-string))

(defn- expected-request
  "Return the complete readable request for an antq version and arguments."
  [version args]
  {:cmd (into ["clojure"
               "-Sdeps"
               {:aliases
                {:bb-task-lib/antq
                 {:replace-deps
                  {'com.github.liquidz/antq {:mvn/version version}}
                  :replace-paths []}}}
               "-M:bb-task-lib/antq"
               "-m"
               "antq.core"]
              args)
   :inherit true})

(deftest start-request-test
  ;; The request isolates antq from the project, selects one exact version
  ;; and passes the arguments through. The EDN is compared as data, because
  ;; its printed key order is not part of the contract.
  (testing "absent and empty arguments give the default request"
    (doseq [args [nil []]]
      (is (= (expected-request "2.11.1276" [])
             (readable-request args {}))
          (pr-str args))))
  (testing ":antq-version changes only the version"
    (is (= (expected-request "2.10.1" [])
           (readable-request [] {:antq-version "2.10.1"}))))
  (testing "a version cannot change the structure of the EDN"
    (let [version "1\"} :extra {\"a\" \"b"]
      (is (= (expected-request version [])
             (readable-request [] {:antq-version version})))))
  (testing "arguments follow antq.core unchanged and in order"
    (let [args ["--upgrade" "--force" "--help" "a b" ""]]
      (is (= (expected-request "2.11.1276" args)
             (readable-request args {}))))))

(defn- task-result
  "Capture the task's output, its status or exception, and its start requests."
  [args opts start-process]
  (let [out (java.io.StringWriter.)
        err (java.io.StringWriter.)
        launches (atom [])
        starter (fn [request]
                  (swap! launches conj request)
                  (start-process request))
        outcome (binding [*out* out *err* err]
                  (try
                    {:exit (@#'outdated/run-task args opts starter)}
                    (catch Exception error
                      {:thrown error})))]
    (assoc outcome :out (str out) :err (str err) :launches @launches)))

(deftest launch-test
  ;; Every status of a started program is the task's status, without comment.
  (let [args ["--upgrade" "a b"]
        opts {:antq-version "2.10.1"}
        request (@#'outdated/start-request args opts)]
    (doseq [exit [0 1 3]]
      (testing (str "status " exit)
        (is (= {:exit exit :out "" :err "" :launches [request]}
               (task-result args opts (fn [_] (delay {:exit exit})))))))))

(deftest launch-failure-test
  ;; A failed start gives exactly one diagnostic and is not retried.
  (is (= {:exit 1
          :out ""
          :err "Could not run clojure: denied\n"
          :launches [(@#'outdated/start-request [] {})]}
         (task-result [] {} (fn [_] (throw (java.io.IOException. "denied")))))))

(deftest wait-failure-test
  ;; An exception during the wait does not mean that the start failed.
  (let [failure (ex-info "wait failed" {})]
    (is (= {:thrown failure
            :out ""
            :err ""
            :launches [(@#'outdated/start-request [] {})]}
           (task-result [] {} (fn [_] (delay (throw failure))))))))

(deftest task-listing-test
  ;; Consumers discover the task, its tool and its argument handling here.
  (let [{:keys [exit out err]}
        @(process/process {:cmd ["bb" "tasks"] :out :string :err :string})
        entry (re-find #"(?m)^outdated\h+.*$" out)]
    (is (zero? exit) err)
    (is (some? entry) out)
    (when entry
      (is (re-find #"(?i)\boutdated dependencies\b" entry))
      (is (re-find #"(?i)\bantq\b" entry))
      (is (re-find #"(?i)\barg(ument)?s\b" entry)))))
