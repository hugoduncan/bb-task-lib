(ns hugoduncan.bb-task-lib.act-invocation-test
  (:require [babashka.fs :as fs]
            [babashka.process :as proc]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]])
  (:import [java.io BufferedReader InputStreamReader]
           [java.net StandardProtocolFamily UnixDomainSocketAddress]
           [java.nio ByteBuffer]
           [java.nio.channels Channels ServerSocketChannel]))

(def ^:private repo (str (fs/absolutize ".")))

(defn- executable! [dir name script]
  (let [path (fs/path dir name)]
    (spit (fs/file path) (str "#!/bin/sh\nset -eu\n" script))
    (fs/set-posix-file-permissions path "rwx------")
    path))

(defn- fixture! [base]
  (let [bin (fs/create-dir (fs/path base "bin"))
        record-dir (fs/create-dir (fs/path base "record"))]
    (executable! bin "act"
                 (str "printf '%s\\0' \"$@\" > \"$RECORD/argv\"\n"
                      "printf '%s\\0' \"$PWD\" \"${DOCKER_HOST-unset}\" \"$SENTINEL\" > \"$RECORD/env\"\n"
                      "printf '%s\\0' \"$0\" > \"$RECORD/executable\"\n"
                      "/bin/cat > \"$RECORD/stdin\"\n"
                      "for arg do\n"
                      "  if [ \"$arg\" = --help=bad ]; then\n"
                      "    printf 'invalid boolean: bad\\000\\376\\n' >&2\n"
                      "    exit 9\n"
                      "  fi\n"
                      "done\n"
                      "printf 'out\\000\\377'; printf 'err\\000\\376' >&2\n"
                      "exit \"${ACT_STATUS-0}\"\n"))
    {:bin bin :record-dir record-dir
     :env {"PATH" (str bin) "RECORD" (str record-dir) "SENTINEL" "preserve me"
           "GIT_CONFIG_NOSYSTEM" "1" "GIT_CONFIG_GLOBAL" "/dev/null"}}))

(defn- consumer! [root form]
  ;; Avoid loading the consumer's dependencies through an external CLI.
  (when-not (fs/exists? (fs/path root "src"))
    (fs/copy-tree (fs/path repo "src") (fs/path root "src")))
  (spit (fs/file root "bb.edn")
        (pr-str {:paths ["src"]
                 :tasks {'act {:requires '([hugoduncan.bb-task-lib.act :as act])
                               :task form}}})))

(defn- invoke [root {:keys [record-dir env]} argv]
  (doseq [path (fs/list-dir record-dir)] (fs/delete path))
  (let [child (proc/process (into [(str (fs/which "bb")) "act"] argv)
                            {:dir (str root) :env env :in "input\u0000\n"
                             :out :bytes :err :bytes})
        result (deref child 10000 ::timeout)]
    (when (= ::timeout result)
      (proc/destroy-tree child)
      (throw (ex-info "bb act timed out" {:argv argv :root root})))
    (assoc (select-keys result [:exit :out :err])
           :records (into {}
                          (map (fn [path] [(fs/file-name path)
                                           (slurp (fs/file path))]))
                          (fs/list-dir record-dir)))))

(defn- nul-record [result key]
  (some-> (get-in result [:records key]) (str/split #"\u0000" -1) pop))

(defn- assert-streams [result status]
  (is (= status (:exit result)) (String. ^bytes (:err result) "UTF-8"))
  (is (= [111 117 116 0 -1] (vec (:out result))))
  (is (= [101 114 114 0 -2] (vec (:err result))))
  (is (= "input\u0000\n" (get-in result [:records "stdin"]))))

(deftest public-registration-test
  ;; Both consumer arities and the repository task accept help without a daemon.
  (fs/with-temp-dir [base {}]
    (let [fixture (fixture! base)
          expected (invoke repo fixture ["--help"])]
      (assert-streams expected 0)
      (is (= [(str (fs/real-path repo)) "unset" "preserve me"]
             (nul-record expected "env")))
      (is (= "--help" (peek (nul-record expected "argv"))))
      (doseq [form ['(act/run) '(act/run {})]]
        (testing (str form)
          (consumer! base form)
          (let [result (invoke base fixture ["--help"])]
            (assert-streams result 0)
            (is (= (nul-record expected "argv") (nul-record result "argv")))
            (is (= [(str (fs/real-path base)) "unset" "preserve me"]
                   (nul-record result "env")))))))))

(defn- clone! [base fixture]
  (let [git (fs/which "git")
        origin (fs/create-dir (fs/path base "origin"))
        root (fs/path base "regular clone")
        git! (fn [dir & args]
               (proc/check @(proc/process (into [(str git)] args)
                                          {:dir (str dir)
                                           :env (:env fixture)
                                           :out :string :err :string})))]
    (fs/create-sym-link (fs/path (:bin fixture) "git") git)
    (git! origin "init" "--template=")
    (git! origin "-c" "user.name=Act Test" "-c" "user.email=act@example.test"
          "-c" "commit.gpgSign=false" "commit" "--allow-empty" "-m" "fixture")
    (git! base "clone" "--template=" "--no-local" (str origin) (str root))
    root))

(defn- missing-git? [error]
  (and (re-find #"(?i)\bgit executable not found\b" error)
       (re-find #"(?i)\binstall git\b" error)
       (re-find #"(?i)\badd git to path\b" error)))

(defn- missing-command? [program error]
  ;; The remedy may mention act even if a different executable is missing.
  (let [identity-pattern (re-pattern (str "(?<![\\w./-])" (java.util.regex.Pattern/quote program)
                                          "(?![\\w/-]|\\.\\S)"))
        clauses (str/split error #"[.;]\s+|\r?\n")]
    (and (some #(and (re-find identity-pattern %)
                     (re-find #"(?i)not found|cannot find|unavailable|missing executable" %))
               clauses)
         (re-find #"(?i)\binstall\b|(?:correct|configure|set|check)\s+:command\b" error))))

(deftest diagnostic-negative-controls-test
  ;; Advice alone must not identify the missing executable.
  (is (not (missing-git? "Checkout unavailable. Install Git or add git to PATH.")))
  (is (not (missing-git? "Git executable not found. Install Git.")))
  (is (not (missing-command? "act" "Executable not found: missing-act. Install act.")))
  (is (not (missing-command? "missing-act" "missing-act. Install act.")))
  (is (not (missing-command? "act" "Executable not found: act."))))

(deftest missing-git-test
  ;; Distinguish a missing prerequisite from both an unsafe and an absent checkout.
  (fs/with-temp-dir [base {}]
    (let [{:keys [bin] :as fixture} (fixture! base)
          clone (clone! base fixture)]
      (fs/delete (fs/path bin "git"))
      (doseq [tool ["docker" "podman"]]
        (executable! bin tool "echo probe >> \"$RECORD/discovery\"\nexit 1\n"))
      (doseq [root [clone base]]
        (testing (str root)
          (consumer! root '(act/run))
          (let [result (invoke root fixture ["push"])
                error (String. ^bytes (:err result) "UTF-8")]
            (is (= 1 (:exit result)))
            (is (empty? (:out result)))
            (is (missing-git? error) error)
            (is (not (re-find #"regular clone" error)))
            (is (empty? (:records result)))))))))

(deftest clone-invocation-test
  ;; A regular clone launches with literal argv and honors explicit and inherited hosts.
  (fs/with-temp-dir [base {}]
    (let [fixture (fixture! base)
          root (clone! base fixture)
          argv ["-W" "dir with spaces/$(exit 99);*.yaml" "-j" "verify" "-j" "verify" ""]]
      (doseq [[opts host status] [[{:docker-host "unix:///explicit.sock"} "unix:///explicit.sock" 7]
                                  [{} "unix:///inherited.sock" 0]]]
        (testing (str opts)
          (consumer! root (list 'act/run (assoc opts :architecture "linux/amd64" :platforms {})))
          (let [result (invoke root (update fixture :env assoc
                                            "DOCKER_HOST" "unix:///inherited.sock"
                                            "ACT_STATUS" (str status)) argv)]
            (assert-streams result status)
            (is (= (into ["--container-architecture=linux/amd64" "--network=bridge"
                          "--pull=false" "--container-daemon-socket" "-"] argv)
                   (nul-record result "argv")))
            (is (= [(str (fs/real-path root)) host "preserve me"]
                   (nul-record result "env")))))))))

(defn- answer-ping! [listener]
  (with-open [peer (.accept listener)
              reader (BufferedReader. (InputStreamReader. (Channels/newInputStream peer)))]
    (let [request (.readLine reader)
          response (ByteBuffer/wrap (.getBytes "HTTP/1.1 200 OK\r\n\r\n" "US-ASCII"))]
      (loop [line (.readLine reader)]
        (when (seq line) (recur (.readLine reader))))
      (while (.hasRemaining response) (.write peer response))
      request)))

(deftest discovered-host-test
  ;; Auto mode replaces an empty inherited host with the endpoint that answers the ping.
  (fs/with-temp-dir [base {:dir "/tmp" :prefix "act-"}]
    (let [fixture (fixture! base)
          root (clone! base fixture)
          socket (str (fs/path base "socket"))
          host (str "unix://" socket)]
      (consumer! root '(act/run))
      (executable! (:bin fixture) "docker" "test -z \"${DOCKER_HOST+x}\"\nprintf '%s\\n' \"$TEST_ENDPOINT\"\n")
      (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
        (.bind listener (UnixDomainSocketAddress/of socket))
        (let [ping (future (answer-ping! listener))]
          (try
            (let [result (invoke root (update fixture :env assoc "DOCKER_HOST" ""
                                              "TEST_ENDPOINT" host) ["push"])]
              (assert-streams result 0)
              (is (= host (second (nul-record result "env"))))
              (is (= "HEAD /_ping HTTP/1.1" (deref ping 3000 ::timeout))))
            (finally (future-cancel ping))))))))

(deftest missing-command-test
  ;; A configured missing command must not fall back to the act fixture on PATH.
  (fs/with-temp-dir [base {}]
    (let [fixture (fixture! base)]
      (doseq [[form env program] [['(act/run) (dissoc (:env fixture) "PATH") "act"]
                                  ['(act/run {:command ["missing-act"]}) (:env fixture) "missing-act"]]]
        (testing program
          (consumer! base form)
          (let [result (invoke base (assoc fixture :env env) ["--help"])]
            (is (= 1 (:exit result)))
            (is (empty? (:out result)))
            (let [error (String. ^bytes (:err result) "UTF-8")]
              (is (missing-command? program error) error))
            (is (empty? (:records result)))))))))

(deftest command-dispatch-test
  ;; All dispatches forward identical act arguments; only the wrapper consumes its delimiter.
  (fs/with-temp-dir [base {}]
    (let [{:keys [bin] :as fixture} (fixture! base)
          path-act (fs/path bin "act")
          explicit-act (fs/path base "explicit act")
          wrapper (executable! base "wrapper"
                               (str "test \"$2\" = --\n"
                                    "printf '%s\\0' \"$1\" \"$2\" >> \"$RECORD/wrapper\"\n"
                                    "target=$1; shift 2; exec \"$target\" \"$@\"\n"))
          architecture "--container-architecture=linux/amd64"
          defaults [architecture "--network=bridge" "--pull=false"
                    "--container-daemon-socket" "-"]]
      (fs/copy path-act explicit-act {:copy-attributes true})
      ;; No Git executable or daemon binding is available to the consumer.
      (doseq [[dispatch command target] [[:path nil path-act]
                                         [:explicit [(str explicit-act)] explicit-act]
                                         [:wrapper [(str wrapper) (str explicit-act) "--"] explicit-act]]]
        (consumer! base (list 'act/run (cond-> {:platforms {} :architecture "linux/amd64"}
                                         command (assoc :command command))))
        (doseq [[argv flags] [[["-l"] defaults]
                              [["-l" "--container-architecture" "linux/arm64"]
                               (subvec defaults 1)]
                              [["--help=bad"] defaults]]]
          (testing (pr-str [dispatch argv])
            (let [result (invoke base fixture argv)]
              (is (= [(str target)] (nul-record result "executable")))
              (is (= (when (= :wrapper dispatch) [(str target) "--"])
                     (nul-record result "wrapper")))
              (is (= (into flags argv) (nul-record result "argv")))
              (is (= [(str (fs/real-path base)) "unset" "preserve me"]
                     (nul-record result "env")))
              (if (= ["--help=bad"] argv)
                (do (is (= 9 (:exit result)))
                    (is (empty? (:out result)))
                    (is (= (into (mapv int "invalid boolean: bad") [0 -2 10])
                           (vec (:err result)))))
                (assert-streams result 0)))))))))

(deftest failing-wrapper-test
  ;; A wrapper's missing-tool failure is not an adapter start error or a reason to retry.
  (fs/with-temp-dir [base {}]
    (let [fixture (fixture! base)
          wrapper (executable! base "wrapper"
                               (str "printf '%s\\0' \"$1\" >> \"$RECORD/wrapper\"\n"
                                    "if ! command -v \"$1\" >/dev/null; then\n"
                                    "  printf 'wrapper: %s not found\\n' \"$1\" >&2\n"
                                    "  exit 127\n"
                                    "fi\n"
                                    "exec \"$@\"\n"))]
      (consumer! base (list 'act/run {:command [(str wrapper) "missing-act"]}))
      (let [result (invoke base fixture ["-l"])]
        (is (= 127 (:exit result)))
        (is (empty? (:out result)))
        (is (= (mapv int "wrapper: missing-act not found\n") (vec (:err result))))
        (is (= {"wrapper" "missing-act\u0000"} (:records result)))))))
