(ns hugoduncan.bb-task-lib.lychee-test
  (:require [babashka.fs :as fs]
            [babashka.process :as process]
            [clojure.string :as str]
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

(deftest task-listing-test
  ;; Consumers discover the task, its tool, its mode and its default path.
  (let [{:keys [exit out err]}
        @(process/process {:cmd ["bb" "tasks"] :out :string :err :string})
        entry (re-find #"(?m)^lychee\h+.*$" out)]
    (is (zero? exit) err)
    (is (some? entry) out)
    (when entry
      (is (re-find #"(?i)\bcheck\w*\b.*\blinks?\b" entry))
      (is (re-find #"(?i)\blychee\b.*\blychee\b" entry))
      (is (re-find #"(?i)\boffline\b" entry))
      (is (re-find #"(?i)\bdefaults?\b.*\s\.(?![\w./])" entry)))))

(defn- fake-lychee
  "Install a fake lychee and return its PATH directory and its record file.

   Each invocation appends its directory and arguments to one record, so that
   a second invocation always makes the record longer."
  [root]
  (let [bin (fs/create-dir (fs/path root "bin"))
        executable (fs/path bin "lychee")]
    (spit (str executable)
          (str "#!/bin/sh\n"
               "printf '%s\\000' \"$(pwd -P)\" \"$@\" >> \"$FAKE_INVOCATIONS\"\n"
               "printf 'out\\377\\n\\n'\n"
               "printf 'err\\376' >&2\n"
               "exit \"$FAKE_EXIT\"\n"))
    (fs/set-posix-file-permissions executable "rwx------")
    {:bin bin :invocations (fs/path root "invocations")}))

(def ^:private fake-output
  "The bytes that the fake writes, which are not valid UTF-8."
  {:out (into (mapv int "out") [-1 10 10])
   :err (conj (mapv int "err") -2)})

(defn- read-invocations
  "Return the recorded directory and arguments, or nil if nothing started."
  [file]
  (when (fs/exists? file)
    (let [record (String. (fs/read-all-bytes file) "UTF-8")]
      (vec (butlast (str/split record #"\u0000" -1))))))

(defn- invoke-lychee
  "Run bb lychee in dir with a fake that exits with fake-exit.

   Returns the status, the raw output and the record of the invocations."
  [{:keys [bin invocations]} dir args fake-exit]
  (fs/delete-if-exists invocations)
  (let [path (str bin fs/path-separator (System/getenv "PATH"))
        result @(process/process
                 {:cmd (into ["bb" "lychee"] args)
                  :dir (str dir)
                  :extra-env {"PATH" path
                              "FAKE_INVOCATIONS" (str invocations)
                              "FAKE_EXIT" (str fake-exit)}
                  :out :bytes
                  :err :bytes})]
    {:exit (:exit result)
     :out (vec (:out result))
     :err (vec (:err result))
     :invocations (read-invocations invocations)}))

(defn- failure-context
  "Describe the outcome of a run, for the message of a failed assertion."
  [{:keys [exit err]}]
  (str "exit status: " exit "\nstderr:\n" (String. (byte-array err) "UTF-8")))

(defn- expected-invocation
  "Return the record of one start in dir with lychee's arguments."
  [dir lychee-args]
  (into [(str (fs/real-path dir))] lychee-args))

(defn- consumer-project
  "Create a project whose bb.edn registers the task with a call of run.

   The library map gives the bb.edn entries that load this library."
  [root library run-call]
  (let [dir (fs/create-dir (fs/path root "consumer"))
        task {:requires '([hugoduncan.bb-task-lib.lychee :as lychee])
              :task run-call}]
    (spit (str (fs/path dir "bb.edn"))
          (pr-str (assoc library :tasks {'lychee task})))
    dir))

(defn- local-library
  "Return the bb.edn entries that load this library by :local/root."
  []
  {:deps {'hugoduncan/bb-task-lib {:local/root (str (fs/cwd))}}})

(deftest invocation-test
  ;; The task starts lychee once in the current directory. The project's
  ;; options and the command line's paths keep their boundaries.
  (testing "this repository's own registration"
    (fs/with-temp-dir [root {}]
      (let [result (invoke-lychee (fake-lychee root) (fs/cwd) [] 0)]
        (is (= (expected-invocation
                (fs/cwd) ["--offline" "--include-fragments" "."])
               (:invocations result))
            (failure-context result)))))
  (doseq [[scenario run-call args lychee-args]
          [["the built-in options and path" '(lychee/run) []
            ["--offline" "--include-fragments" "."]]
           ["explicit paths, which need not exist" '(lychee/run)
            ["missing" "my notes.md" "check"]
            ["--offline" "--include-fragments" "missing" "my notes.md" "check"]]
           ["project options" '(lychee/run {:default-options ["--exclude" "a b"]})
            [] ["--exclude" "a b" "."]]
           ["no options" '(lychee/run {:default-options []}) [] ["."]]]]
    (testing scenario
      (fs/with-temp-dir [root {}]
        (let [fake (fake-lychee root)
              consumer (consumer-project root (local-library) run-call)
              result (invoke-lychee fake consumer args 0)]
          (is (= (expected-invocation consumer lychee-args)
                 (:invocations result))
              (failure-context result)))))))

(defn- text-outcome
  "Return the outcome of a run in which only the task wrote, as text."
  [result]
  (-> result
      (update :out #(String. (byte-array %) "UTF-8"))
      (update :err #(String. (byte-array %) "UTF-8"))))

(deftest consumer-paths-test
  ;; A project's default paths are filtered in the project's directory.
  (fs/with-temp-dir [root {}]
    (let [fake (fake-lychee root)
          run-call '(lychee/run {:default-paths ["doc" "missing"]})
          consumer (consumer-project root (local-library) run-call)]
      (testing "with no default path present, nothing starts"
        (is (= {:exit 0 :out "No paths to check.\n" :err "" :invocations nil}
               (text-outcome (invoke-lychee fake consumer [] 3)))))
      (testing "with one default path present, only that path is checked"
        (fs/create-dir (fs/path consumer "doc"))
        (let [result (invoke-lychee fake consumer [] 0)]
          (is (= (expected-invocation
                  consumer ["--offline" "--include-fragments" "doc"])
                 (:invocations result))
              (failure-context result)))))))

(deftest rejected-option-test
  ;; An option on the command line is rejected with and without a default path.
  (doseq [run-call '[(lychee/run)
                     (lychee/run {:default-paths ["missing"]})]]
    (testing (pr-str run-call)
      (fs/with-temp-dir [root {}]
        (let [fake (fake-lychee root)
              consumer (consumer-project root (local-library) run-call)]
          (is (= {:exit 2 :out "" :err "Invalid argument: --offline\n"
                  :invocations nil}
                 (text-outcome
                  (invoke-lychee fake consumer ["doc" "--offline" "-x"] 0)))))))))

(deftest streams-and-status-test
  ;; lychee's output bytes and status are the task's, with nothing added.
  (fs/with-temp-dir [root {}]
    (let [fake (fake-lychee root)
          consumer (consumer-project root (local-library) '(lychee/run))]
      (doseq [exit [0 1 2 3]]
        (testing (str "status " exit)
          (let [result (invoke-lychee fake consumer [] exit)]
            (is (= (assoc fake-output :exit exit)
                   (dissoc result :invocations))
                (failure-context result))))))))

(deftest missing-lychee-test
  ;; With no lychee on PATH, bb must start by its absolute path and load the
  ;; library without resolving :deps, so the project has a copy of src.
  (fs/with-temp-dir [root {}]
    (let [bb (str (fs/which "bb"))
          empty-dir (fs/create-dir (fs/path root "empty"))
          consumer (consumer-project root {:paths ["src"]} '(lychee/run))]
      (fs/copy-tree "src" (fs/path consumer "src"))
      (let [{:keys [exit out err]}
            @(process/process {:cmd [bb "lychee"]
                               :dir (str consumer)
                               :extra-env {"PATH" (str empty-dir)}
                               :out :string
                               :err :string})]
        (is (= 1 exit))
        (is (= "" out))
        (is (re-matches #"Could not run lychee: [^\n]+\n" err))))))
