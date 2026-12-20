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
        (testing "filtering defaults preserves the order and spelling of survivors"
          (let [second-dir (str (fs/create-dir (fs/path root "more docs")))]
            (is (= {:paths [second-dir doc] :no-paths? false}
                   (resolve-paths {:paths []}
                                  {:default-paths [second-dir missing doc]})))))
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
  ;; Explicit paths bypass defaults, so count entry to the path seam itself.
  (let [resolve-paths @#'vale/effective-paths
        resolutions (atom 0)]
    (with-redefs [vale/effective-paths (fn [parsed opts]
                                         (swap! resolutions inc)
                                         (resolve-paths parsed opts))]
      (doseq [[args invalid] [[["doc" "--help" "-x"] "--help"]
                              [["-x"] "-x"]
                              [["-"] "-"]
                              [["--"] "--"]]]
        (testing (pr-str args)
          (is (= {:out "" :err (str "Invalid argument: " invalid "\n")
                  :exit 2 :launches []}
                 (task-result args {} nil)))
          (is (zero? @resolutions))))
      (testing "valid input reaches the observed resolver"
        (task-result ["doc"] {} (fn [_] (delay {:exit 0})))
        (is (= 1 @resolutions))))))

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
                            (fn [_] (throw (java.io.IOException. "denied"))))]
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
                           :out :string :err :string})
        entry (re-find #"(?m)^vale\h+.*$" out)]
    (is (zero? exit) err)
    (is (some? entry) out)
    (when entry
      (is (re-find #"(?i)\bprose\b" entry))
      (is (re-find #"(?i)\b(check|lint)\w*\b" entry))
      (is (re-find #"(?i)\bdefaults?\b" entry))
      (is (re-find #"[\s(:=`'\"]\.(?![\w./])" entry)))))

(defn- fake-tools
  "Install fixture commands that log NUL-delimited argv and emit raw streams."
  [root]
  (let [bin (fs/create-dir (fs/path root "bin"))
        log (fs/path root "argv")]
    (doseq [tool ["vale" "bundle"]]
      (let [executable (fs/path bin tool)]
        (spit (str executable)
              (str "#!/bin/sh\n"
                   "printf '%s\\000' \"${0##*/}\" \"$@\" >> \"$VALE_TEST_LOG\"\n"
                   "printf '%s\\377\\n\\n' \"$VALE_TEST_OUT\"\n"
                   "printf '%s\\376' \"$VALE_TEST_ERR\" >&2\n"
                   "exit \"$VALE_TEST_EXIT\"\n"))
        (fs/set-posix-file-permissions executable "rwx------")))
    {:bin bin :log log}))

(defn- consumer-project
  "Write a consumer registration with the given Vale options."
  [root opts]
  (spit (str (fs/path root "bb.edn"))
        (pr-str {:deps {'hugoduncan/bb-task-lib
                        {:local/root (str (fs/cwd))}}
                 :tasks {'vale {:requires '([hugoduncan.bb-task-lib.vale :as vale])
                                :task (list 'vale/run opts)}}})))

(defn- invoke-vale
  "Return the task outcome and raw invocation log for one CLI run."
  [{:keys [bin log]} dir args {:keys [out err exit]}]
  (fs/delete-if-exists log)
  (let [result @(process/process
                 {:cmd (into ["bb" "vale"] args)
                  :dir (str dir)
                  :extra-env {"PATH" (str bin fs/path-separator (System/getenv "PATH"))
                              "VALE_TEST_LOG" (str log)
                              "VALE_TEST_OUT" out
                              "VALE_TEST_ERR" err
                              "VALE_TEST_EXIT" (str exit)}
                  :out :bytes :err :bytes})]
    {:out (vec (:out result)) :err (vec (:err result)) :exit (:exit result)
     :argv-log (when (fs/exists? log) (slurp (str log)))}))

(defn- text-bytes
  [text]
  (vec (.getBytes text "UTF-8")))

(defn- child-outcome
  "Expect distinct invalid UTF-8 bytes (0xff and 0xfe) and two stdout newlines."
  [{:keys [out err exit]}]
  {:out (conj (text-bytes out) -1 10 10)
   :err (conj (text-bytes err) -2)
   :exit exit})

(defn- argv-log
  "Encode expected arguments without losing boundaries or trailing separators."
  [argv]
  (apply str (map #(str % \u0000) argv)))

(deftest child-outcomes-test
  ;; Exercise the real bb registration and consumer override at the OS boundary.
  (fs/with-temp-dir [root {}]
    (let [tools (fake-tools root)
          command ["bundle" "exec" "vale"]]
      (consumer-project root {:command command})
      (doseq [[dir program] [[(fs/cwd) ["vale"]] [root command]]
              exit [0 1 2 3]]
        (testing (str (first program) " exits " exit)
          (let [out (str (first program) " stdout")
                err (if (and (= program command) (= exit 3))
                      "bundle: could not find Vale"
                      (str (first program) " stderr"))
                child {:out out :err err :exit exit}]
            (is (= (assoc (child-outcome child) :argv-log (argv-log (conj program ".")))
                   (invoke-vale tools dir [] child)))))))))

(deftest consumer-paths-test
  ;; Verify path selection and no-launch outcomes through bb's CLI forwarding.
  (fs/with-temp-dir [root {}]
    (let [tools (fake-tools root)
          doc (fs/path root "doc")
          child {:out "stdout" :err "stderr" :exit 0}
          checked (child-outcome child)]
      (consumer-project root {:default-paths ["doc" "missing"]})
      (fs/create-dir doc)
      (testing "only existing defaults reach the command"
        (is (= (assoc checked :argv-log (argv-log ["vale" "doc"]))
               (invoke-vale tools root [] child))))
      (testing "explicit missing paths replace defaults and spaces stay literal"
        (is (= (assoc checked :argv-log (argv-log ["vale" "missing" "my notes.md"]))
               (invoke-vale tools root ["missing" "my notes.md"] child))))
      (fs/delete doc)
      (testing "no existing defaults means no launch"
        (is (= {:out (text-bytes "No paths to check.\n") :err [] :exit 0 :argv-log nil}
               (invoke-vale tools root [] child))))
      (testing "only the first dash-prefixed argument is reported"
        (doseq [[args invalid] [[["doc" "--help" "-x"] "--help"] [["-x"] "-x"]]]
          (is (= {:out [] :err (text-bytes (str "Invalid argument: " invalid "\n"))
                  :exit 2 :argv-log nil}
                 (invoke-vale tools root args child))
              (pr-str args)))))))
