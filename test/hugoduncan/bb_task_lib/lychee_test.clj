(ns hugoduncan.bb-task-lib.lychee-test
  (:require [babashka.fs :as fs]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.lychee :as lychee]))

(deftest start-request-test
  ;; The request is the program, the options and the paths, each unchanged.
  ;; The whole map is compared, so a :dir key would fail the test.
  (let [start-request @#'lychee/start-request]
    (testing "without opts, the options are the built-in ones"
      (is (= {:cmd ["lychee" "--offline" "--include-fragments" "."]
              :inherit true}
             (start-request ["."] {}))))
    (testing ":default-options replaces all the built-in options"
      (is (= {:cmd ["lychee" "--exclude" "a b" "doc" "my notes.md"]
              :inherit true}
             (start-request ["doc" "my notes.md"]
                            {:default-options ["--exclude" "a b"]}))))
    (testing "an empty :default-options gives no options"
      (is (= {:cmd ["lychee" "doc"] :inherit true}
             (start-request ["doc"] {:default-options []}))))
    (testing ":default-paths has no effect on the request"
      (is (= (start-request ["doc"] {})
             (start-request ["doc"] {:default-paths ["other"]}))))))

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
                    {:exit (@#'lychee/run-task args opts starter)}
                    (catch Exception error
                      {:thrown error})))]
    (assoc outcome :out (str out) :err (str err) :launches @launches)))

(defn- exits
  "Return a starter whose child ends with the status."
  [exit]
  (fn [_] (delay {:exit exit})))

(defn- request
  "Return the expected start request for lychee's arguments."
  [& lychee-args]
  {:cmd (into ["lychee"] lychee-args) :inherit true})

(deftest status-test
  ;; Every status of a started program is the task's status, without comment.
  (doseq [exit [0 1 2 3]]
    (testing (str "status " exit)
      (is (= {:exit exit :out "" :err ""
              :launches [(request "--offline" "--include-fragments" ".")]}
             (task-result nil {} (exits exit)))))))

(deftest path-selection-test
  ;; Default paths are filtered by existence. Explicit paths replace them
  ;; unfiltered, and do not affect the options.
  (fs/with-temp-dir [root {}]
    (let [doc (str (fs/create-dir (fs/path root "doc")))
          missing (str (fs/path root "missing"))]
      (testing "only default paths that exist are checked"
        (is (= {:exit 0 :out "" :err ""
                :launches [(request "--offline" "--include-fragments" doc)]}
               (task-result [] {:default-paths [missing doc]} (exits 0)))))
      (testing "explicit paths are unchanged and keep the project's options"
        (is (= {:exit 0 :out "" :err ""
                :launches [(request "--verbose" missing "my notes.md")]}
               (task-result [missing "my notes.md"]
                            {:default-paths [doc]
                             :default-options ["--verbose"]}
                            (exits 0)))))
      (testing "the words check and fix are paths"
        (is (= [(request "--offline" "--include-fragments" "check" "fix")]
               (:launches (task-result ["check" "fix"] {} (exits 0))))))
      (testing "without a default path, nothing starts"
        (doseq [default-paths [[missing] []]]
          (is (= {:exit 0 :out "No paths to check.\n" :err "" :launches []}
                 (task-result [] {:default-paths default-paths} (exits 3)))
              (pr-str default-paths)))))))

(deftest invalid-argument-test
  ;; Only the first option is reported, whether or not a default path exists.
  (doseq [[args invalid] [[["doc" "--offline" "-x"] "--offline"]
                          [["-x"] "-x"]
                          [["-"] "-"]
                          [["--"] "--"]]
          opts [{} {:default-paths []}]]
    (testing (pr-str args opts)
      (is (= {:exit 2 :out "" :err (str "Invalid argument: " invalid "\n")
              :launches []}
             (task-result args opts (exits 0)))))))

(deftest launch-failure-test
  ;; A failed start gives exactly one diagnostic and is not retried.
  (is (= {:exit 1 :out "" :err "Could not run lychee: denied\n"
          :launches [(request "--offline" "--include-fragments" "doc")]}
         (task-result ["doc"] {}
                      (fn [_] (throw (java.io.IOException. "denied")))))))

(deftest wait-failure-test
  ;; An exception during the wait does not mean that the start failed.
  (let [failure (ex-info "wait failed" {})]
    (is (= {:thrown failure :out "" :err ""
            :launches [(request "--offline" "--include-fragments" "doc")]}
           (task-result ["doc"] {} (fn [_] (delay (throw failure))))))))
