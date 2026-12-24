(ns hugoduncan.bb-task-lib.outdated-test
  (:require [clojure.edn :as edn]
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
