(ns hugoduncan.bb-task-lib.launch-test
  (:require [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.launch :as launch]))

(def ^:private request
  "A request that no task builds, because the helper must not read it."
  ::request)

(defn- launch-result
  "Capture the helper's output, its status or exception, and its requests."
  [program-name start-process]
  (let [out (java.io.StringWriter.)
        err (java.io.StringWriter.)
        launches (atom [])
        starter (fn [received]
                  (swap! launches conj received)
                  (start-process received))
        outcome (binding [*out* out *err* err]
                  (try
                    {:exit (launch/exit-status request program-name starter)}
                    (catch Exception error
                      {:thrown error})))]
    (assoc outcome :out (str out) :err (str err) :launches @launches)))

(deftest failed-start-test
  ;; A failed start gives exactly one diagnostic, with the complete name,
  ;; and is not retried. This holds for every class of exception, not only
  ;; the IOException of a program that cannot be started.
  (doseq [[description failure]
          [["IOException" (java.io.IOException. "denied")]
           ["other exception" (ex-info "denied" {})]]]
    (testing description
      (is (= {:exit 1 :out "" :err "Could not run some tool: denied\n"
              :launches [request]}
             (launch-result "some tool" (fn [_] (throw failure))))))))

(deftest program-status-test
  ;; Every status of a started program is returned without comment.
  (doseq [exit [0 1 3]]
    (testing (str "status " exit)
      (is (= {:exit exit :out "" :err "" :launches [request]}
             (launch-result "tool" (fn [_] (delay {:exit exit}))))))))

(deftest failed-wait-test
  ;; An exception during the wait does not mean that the start failed, so
  ;; the caller receives the same exception object.
  (let [failure (ex-info "wait failed" {})
        result (launch-result "tool" (fn [_] (delay (throw failure))))]
    (is (identical? failure (:thrown result)))
    (is (= {:out "" :err "" :launches [request]}
           (dissoc result :thrown)))))
