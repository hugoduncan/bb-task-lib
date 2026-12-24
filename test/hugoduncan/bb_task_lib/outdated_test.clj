(ns hugoduncan.bb-task-lib.outdated-test
  (:require [babashka.fs :as fs]
            [babashka.process :as process]
            [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.outdated :as outdated]))

(def ^:private expected-default-version
  "The antq version that the task must run by default."
  "2.11.1276")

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
      (is (= (expected-request expected-default-version [])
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
      (is (= (expected-request expected-default-version args)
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

(defn- fake-clojure
  "Install a fake clojure and return its PATH directory and its record files.

   Each invocation appends its directory and arguments to one record, so that
   a second invocation always makes the record longer."
  [root]
  (let [bin (fs/create-dir (fs/path root "bin"))
        executable (fs/path bin "clojure")]
    (spit (str executable)
          (str "#!/bin/sh\n"
               "exec 3>> \"$FAKE_INVOCATIONS\"\n"
               "printf '%s\\000' \"$(pwd -P)\" \"$@\" >&3\n"
               "cat > \"$FAKE_STDIN\"\n"
               "printf 'out\\377\\n\\n'\n"
               "printf 'err\\376' >&2\n"
               "exit \"$FAKE_EXIT\"\n"))
    (fs/set-posix-file-permissions executable "rwx------")
    {:bin bin
     :invocations (fs/path root "invocations")
     :stdin (fs/path root "stdin")}))

(def ^:private fake-output
  "The bytes that the fake writes, which are not valid UTF-8."
  {:out (into (mapv int "out") [-1 10 10])
   :err (conj (mapv int "err") -2)})

(defn- read-invocations
  "Return the recorded directory and arguments, with the EDN read as data.

   Returns nil if the fake did not start."
  [file]
  (when (fs/exists? file)
    (let [record (String. (fs/read-all-bytes file) "UTF-8")
          [dir & args] (butlast (str/split record #"\u0000" -1))]
      {:dir dir :args (update (vec args) 1 edn/read-string)})))

(defn- invoke-outdated
  "Run bb outdated in dir with the fake clojure and return all that it did.

   The :stdin and :invocations records are nil if the fake did not start."
  [{:keys [bin invocations stdin]} dir args {:keys [in exit]}]
  (run! fs/delete-if-exists [invocations stdin])
  (let [path (str bin fs/path-separator (System/getenv "PATH"))
        result @(process/process
                 {:cmd (into ["bb" "outdated"] args)
                  :dir (str dir)
                  :extra-env {"PATH" path
                              "FAKE_INVOCATIONS" (str invocations)
                              "FAKE_STDIN" (str stdin)
                              "FAKE_EXIT" (str exit)}
                  :in (io/input-stream (byte-array in))
                  :out :bytes
                  :err :bytes})]
    {:exit (:exit result)
     :out (vec (:out result))
     :err (vec (:err result))
     :stdin (when (fs/exists? stdin)
              (vec (fs/read-all-bytes stdin)))
     :invocations (read-invocations invocations)}))

(defn- failure-context
  "Describe the outcome of a run, for the message of a failed assertion."
  [{:keys [exit err]}]
  (str "exit status: " exit "\nstderr:\n" (String. (byte-array err) "UTF-8")))

(defn- expected-invocation
  "Return the record of one start in dir, for an antq version and arguments."
  [dir version args]
  {:dir (str (fs/real-path dir))
   :args (vec (rest (:cmd (expected-request version args))))})

(defn- consumer-project
  "Create a project that has only a bb.edn, which registers the task.

   The library map gives the bb.edn entries that load this library."
  [root library opts]
  (let [dir (fs/create-dir (fs/path root "consumer"))
        task {:requires '([hugoduncan.bb-task-lib.outdated :as outdated])
              :task (list 'outdated/run opts)}]
    (spit (str (fs/path dir "bb.edn"))
          (pr-str (assoc library :tasks {'outdated task})))
    dir))

(defn- local-library
  "Return the bb.edn entries that load this library by :local/root."
  []
  {:deps {'hugoduncan/bb-task-lib {:local/root (str (fs/cwd))}}})

(deftest invocation-test
  ;; The task starts clojure once in the current directory, whether or not a
  ;; deps.edn is there, and the arguments keep their boundaries.
  (fs/with-temp-dir [root {}]
    (let [fake (fake-clojure root)
          consumer (consumer-project root (local-library) {})
          check (fn [dir args]
                  (let [result (invoke-outdated fake dir args {:in [] :exit 0})]
                    (is (= (expected-invocation dir expected-default-version args)
                           (:invocations result))
                        (failure-context result))))]
      (testing "with this repository's deps.edn and registration"
        (check (fs/cwd) []))
      (testing "with only a bb.edn"
        (check consumer []))
      (testing "with options, a space and an empty string as arguments"
        (check consumer ["--upgrade" "--force" "--help" "a b" ""])))))

(deftest consumer-version-test
  ;; A project's registration selects the antq version and nothing else.
  (fs/with-temp-dir [root {}]
    (let [fake (fake-clojure root)
          opts {:antq-version "2.10.1"}
          consumer (consumer-project root (local-library) opts)
          result (invoke-outdated fake consumer [] {:in [] :exit 0})]
      (is (= (expected-invocation consumer "2.10.1" [])
             (:invocations result))
          (failure-context result)))))

(deftest streams-and-status-test
  ;; The program has the task's own streams, and its status is the task's.
  (fs/with-temp-dir [root {}]
    (let [fake (fake-clojure root)
          in [121 10 -1 0 10]]
      (doseq [exit [0 1 3]]
        (testing (str "status " exit)
          (let [result (invoke-outdated fake (fs/cwd) [] {:in in :exit exit})]
            (is (= (assoc fake-output :stdin in :exit exit)
                   (dissoc result :invocations))
                (failure-context result))))))))

(deftest missing-clojure-test
  ;; With no clojure on PATH, bb must start by its absolute path and load the
  ;; library without resolving :deps, so the project has a copy of src.
  (fs/with-temp-dir [root {}]
    (let [bb (str (fs/which "bb"))
          empty-dir (fs/create-dir (fs/path root "empty"))
          consumer (consumer-project root {:paths ["src"]} {})]
      (fs/copy-tree "src" (fs/path consumer "src"))
      (let [{:keys [exit out err]}
            @(process/process {:cmd [bb "outdated"]
                               :dir (str consumer)
                               :extra-env {"PATH" (str empty-dir)}
                               :out :string
                               :err :string})]
        (is (= 1 exit))
        (is (= "" out))
        (is (re-matches #"Could not run clojure: [^\n]+\n" err))))))
