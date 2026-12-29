(ns hugoduncan.bb-task-lib.act-probe-test
  (:require [babashka.fs :as fs]
            [babashka.process :as proc]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.act :as act])
  (:import [java.io BufferedReader InputStreamReader]
           [java.lang ProcessHandle]

           [java.net StandardProtocolFamily UnixDomainSocketAddress]
           [java.nio ByteBuffer]
           [java.nio.channels Channels ServerSocketChannel]))

(def ^:private git-env
  (-> (into {} (remove (fn [[name _]] (str/starts-with? name "GIT_"))) (System/getenv))
      (assoc "GIT_CONFIG_NOSYSTEM" "1"
             "GIT_CONFIG_GLOBAL" "/dev/null"
             "GIT_AUTHOR_NAME" "Act Test"
             "GIT_AUTHOR_EMAIL" "act@example.test"
             "GIT_COMMITTER_NAME" "Act Test"
             "GIT_COMMITTER_EMAIL" "act@example.test")))

(defn- git! [root & args]
  (let [result @(proc/process (into ["git" "-C" (str root)] args)
                              {:env git-env :out :string :err :string})]
    (when-not (zero? (:exit result))
      (throw (ex-info (:err result) {:args args :exit (:exit result)})))
    (:out result)))

(defn- clone-with-edit! [base]
  (let [origin (fs/create-dir (fs/path base "origin"))
        clone (fs/path base "checkout with spaces")]
    (git! origin "init" "--template=")
    (spit (fs/file origin "tracked") "committed\n")
    (git! origin "add" "tracked")
    (git! origin "-c" "commit.gpgSign=false" "commit" "-m" "fixture")
    (git! base "clone" "--no-local" "--template=" (str origin) (str clone))
    (spit (fs/file clone "tracked") "edited\n")
    clone))

(defn- snapshot [root]
  (into {}
        (map (fn [path] [(str (fs/relativize root path))
                         (vec (fs/read-all-bytes path))]))
        (cons (fs/path root "tracked")
              (filter fs/regular-file? (fs/glob (fs/path root ".git") "{*,**/*}" {:hidden true})))))

(defn- refusal [root env]
  (let [error (#'act/check-checkout root env)]
    (is (re-find #"regular clone with the intended edits" (or error "")))
    (or error "")))

(deftest standalone-checkout-test
  ;; An ordinary clone does not depend on where it lives; an absent checkout is act's concern.
  (fs/with-temp-dir [base {}]
    (is (nil? (#'act/check-checkout base git-env)))
    (let [clone (clone-with-edit! base)
          before (snapshot clone)]
      (is (str/starts-with? (slurp (fs/file clone ".git/HEAD")) "ref: "))
      (is (nil? (#'act/check-checkout clone git-env)))
      (is (contains? before ".git/HEAD"))
      (is (= before (snapshot clone)))
      (let [copy (fs/path base "relocated")]
        (fs/copy-tree clone copy)
        (is (= (git! clone "rev-parse" "HEAD") (git! copy "rev-parse" "HEAD")))
        (is (= "edited\n" (slurp (fs/file copy "tracked"))))))))

(deftest effective-checkout-mismatch-test
  ;; A matching HEAD does not make a different Git directory safe.
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          origin (fs/path base "origin")
          nested (fs/create-dir (fs/path clone "nested"))
          before (snapshot clone)]
      (testing "parent discovery, even when hidden by a ceiling in the effective environment"
        (is (re-find #"outside the project root" (refusal nested git-env)))
        (is (re-find #"outside the project root"
                     (refusal nested (assoc git-env "GIT_CEILING_DIRECTORIES" (str clone))))))
      (testing "the same commit in another Git directory"
        (is (= (git! origin "rev-parse" "HEAD") (git! clone "rev-parse" "HEAD")))
        (is (re-find #"does not select"
                     (refusal clone (assoc git-env "GIT_DIR" (str (fs/path origin ".git")))))))
      (testing "an external object directory"
        (is (re-find #"does not select"
                     (refusal clone (assoc git-env "GIT_OBJECT_DIRECTORY"
                                           (str (fs/path origin ".git/objects")))))))
      (is (= before (snapshot clone))))))

(deftest linked-or-redirected-checkout-test
  ;; Refuse Git metadata that act could copy as a pointer instead of a repository.
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          linked (fs/path base "linked")
          redirected (fs/create-dir (fs/path base "redirected"))
          link (fs/path redirected ".git")]
      (git! clone "worktree" "add" "--detach" (str linked))
      (spit (fs/file linked "tracked") "linked edit\n")
      (let [before (snapshot clone)
            gitfile (slurp (fs/file linked ".git"))]
        (is (re-find #"linked worktrees" (refusal linked git-env)))
        (is (= gitfile (slurp (fs/file linked ".git"))))
        (is (= "linked edit\n" (slurp (fs/file linked "tracked"))))
        (doseq [target [(fs/path clone ".git") (fs/path base "missing")]]
          (fs/create-sym-link link target)
          (is (re-find #"not a direct directory" (refusal redirected git-env)))
          (is (= target (fs/read-link link)))
          (fs/delete link))
        (is (= before (snapshot clone)))))))

(deftest metadata-relocation-test
  ;; Current valid Git paths are insufficient if the copied metadata redirects them.
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          common (fs/path base "origin/.git")]
      (testing "absolute core.worktree naming this checkout"
        (git! clone "config" "core.worktree" (str clone))
        (let [before (snapshot clone)]
          (is (re-find #"configuration" (refusal clone git-env)))
          (is (= before (snapshot clone))))
        (git! clone "config" "core.worktree" "..")
        (is (nil? (#'act/check-checkout clone git-env))))
      (doseq [[file value] [["commondir" common]
                            ["objects/info/alternates" (fs/path common "objects")]]]
        (testing file
          (let [path (fs/path clone ".git" file)]
            (spit (fs/file path) (str value "\n"))
            (let [before (snapshot clone)]
              (is (re-find #"redirected or unreadable" (refusal clone git-env)))
              (is (= before (snapshot clone))))
            (fs/delete path))))
      (testing "a malformed config leaves checkout identity uncertain"
        (spit (fs/file clone ".git/config") "[broken\n" :append true)
        (let [before (snapshot clone)]
          (is (re-find #"configuration" (refusal clone git-env)))
          (is (= before (snapshot clone))))))))

(deftest relocation-sensitive-config-test
  ;; Do not rely on copied configuration that can redirect by runner location.
  (doseq [entry ["core.worktree\n/tmp/checkout" "core.worktree\nref/../.."
                 "core.worktree" "include.path\nother" "includeif.gitdir:/tmp/.path\nother"
                 "extensions.partialclone\norigin" "remote.origin.promisor\ntrue"]]
    (is (#'act/unsafe-config-entry? entry) (pr-str entry)))
  (doseq [entry ["core.worktree\n.." "core.bare\nfalse" "remote.origin.url\n../origin"]]
    (is (not (#'act/unsafe-config-entry? entry)) (pr-str entry))))

(defn- executable! [dir name script]
  (let [path (fs/path dir name)]
    (spit (fs/file path) (str "#!/bin/sh\n" script))
    (fs/set-posix-file-permissions path "rwx------")
    (str path)))

(deftest command-observation-test
  ;; Preserve exit and private streams, with only the supplied environment.
  (let [result (#'act/inspect-command
                ["/bin/sh" "-c" "read unused || printf '%s' \"$MARKER\"; printf private >&2; exit 7"]
                {"MARKER" "observed"})]
    (is (= {:exit 7 :out "observed" :err "private"} result)))
  (is (nil? (#'act/inspect-command ["/nonexistent/act-probe"] {}))))

(deftest stalled-git-observation-test
  ;; A stalled Git command is uncertain and must be reaped before the check returns.
  (fs/with-temp-dir [dir {}]
    (let [root (fs/create-dir (fs/path dir "root"))
          pid-file (fs/file dir "pids")
          _ (executable! dir "git" "printf '%s' \"$$\" > \"$PID_FILE\"\nexec /bin/sleep 30\n")
          env (assoc git-env "PATH" (str dir) "PID_FILE" (str pid-file))
          check (future (#'act/check-checkout root env))]
      (try
        (let [result (deref check 6000 ::timeout)]
          (is (string? result))
          (is (str/includes? (str result) "regular clone"))
          (is (fs/exists? pid-file))
          (when (fs/exists? pid-file)
            (let [pid (parse-long (slurp pid-file))]
              (is (not (.isPresent (ProcessHandle/of pid))) (str "probe PID " pid " survived")))))
        (finally
          (future-cancel check)
          (when (fs/exists? pid-file)
            (when-let [pid (parse-long (slurp pid-file))]
              (when-let [handle (.orElse (ProcessHandle/of pid) nil)]
                (.destroyForcibly handle)))))))))

(defn- listen-for-ping [listener reply]
  (with-open [peer (.accept listener)]
    (let [reader (BufferedReader. (InputStreamReader. (Channels/newInputStream peer) "US-ASCII"))
          request (.readLine reader)]
      (loop [line (.readLine reader)]
        (when (seq line) (recur (.readLine reader))))
      (when reply
        (let [response (ByteBuffer/wrap (.getBytes reply "US-ASCII"))]
          (while (.hasRemaining response) (.write peer response)))
        (.shutdownOutput peer))
      {:request request :closed? (= -1 (.read reader))})))

(deftest unix-ping-test
  ;; A live listener counts only if it answers the API request with valid HTTP 200.
  (doseq [[reply expected] [["HTTP/1.1 200 OK\r\nApi-Version: 1.43\r\n\r\n" true]
                            ["HTTP/1.1 503 Unavailable\r\n\r\n" false]
                            ["HTTP/1.1 200 OK\r\nnot-a-header\r\n\r\n" false]
                            ["HTTP/1.1 200 OK\r\n" false]
                            [nil false]]]
    (testing (or reply "silent peer")
      (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
        (let [path (str (fs/path dir "socket"))]
          (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
            (.bind listener (UnixDomainSocketAddress/of path))
            (let [peer (future (listen-for-ping listener reply))
                  ping (future (#'act/ping {"DOCKER_HOST" (str "unix://" path)}))]
              (try
                (is (= expected (deref ping 6000 ::timeout)))
                (is (= {:request "HEAD /_ping HTTP/1.1" :closed? true}
                       (deref peer 3000 ::timeout)))
                (finally
                  (future-cancel ping)
                  (future-cancel peer))))))))))

(deftest docker-context-probe-test
  ;; Docker tooling owns its candidate: broken output never switches Docker sockets.
  (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
    (let [path (str (fs/path dir "socket"))
          endpoint (str "unix://" path)
          observations {:find-tool #'act/find-tool :inspect #'act/inspect-command :ping #'act/ping}
          env {"PATH" (str dir) "DOCKER_HOST" "inherited" "ENDPOINT" endpoint}]
      (executable! dir "docker" (str "[ -z \"${DOCKER_HOST+x}\" ] && "
                                     "[ \"$*\" = 'context inspect --format {{.Endpoints.docker.Host}}' ] || exit 9\n"
                                     "printf '%s\\n' \"$ENDPOINT\"\n"))
      (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
        (.bind listener (UnixDomainSocketAddress/of path))
        (let [peer (future (listen-for-ping listener "HTTP/1.1 200 OK\r\n\r\n"))]
          (try
            (is (= {:docker-host endpoint} (#'act/discover-docker env observations)))
            (is (= {:request "HEAD /_ping HTTP/1.1" :closed? true}
                   (deref peer 3000 ::timeout)))
            (finally (future-cancel peer)))))
      (doseq [candidate ["unix://relative" "tcp://localhost:2375" (str endpoint "\nnoise") endpoint]]
        (is (string? (:error (#'act/discover-docker (assoc env "ENDPOINT" candidate) observations)))))
      (executable! dir "docker" "printf 'private error' >&2\nexit 7\n")
      (is (string? (:error (#'act/discover-docker env observations)))))))

(def ^:private runtime-probes
  {:find-tool #'act/find-tool :inspect #'act/inspect-command :ping #'act/ping})

(deftest rootless-podman-probe-test
  ;; Linux discovery works with no tools on PATH, but needs a responsive API.
  (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
    (fs/create-dir (fs/path dir "podman"))
    (let [path (str (fs/path dir "podman/podman.sock"))
          env {"PATH" "" "XDG_RUNTIME_DIR" (str dir "/") "DOCKER_HOST" "inherited"}]
      (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
        (.bind listener (UnixDomainSocketAddress/of path))
        (let [peer (future (listen-for-ping listener "HTTP/1.1 200 OK\r\n\r\n"))]
          (try
            (is (= {:docker-host (str "unix://" path)}
                   (#'act/discover-podman "Linux" env runtime-probes)))
            (is (= {:request "HEAD /_ping HTTP/1.1" :closed? true}
                   (deref peer 3000 ::timeout)))
            (finally (future-cancel peer)))))
      (is (str/includes? (:error (#'act/discover-podman "Linux" env runtime-probes))
                         "systemctl --user start podman.socket")))))

(deftest podman-machine-probe-test
  ;; The machine's state gates socket inspection; only read-only commands are allowed.
  (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
    (let [path (str (fs/path dir "machine socket"))
          trace (fs/file dir "trace")
          env {"PATH" (str dir) "TRACE" (str trace) "SOCKET" path}
          discover (fn [state socket]
                     (spit trace "")
                     (#'act/discover-podman "Mac OS X"
                                            (assoc env "STATE" state "SOCKET" socket)
                                            runtime-probes))]
      (is (str/includes? (:error (#'act/discover-podman "Mac OS X" env runtime-probes))
                         "Install Podman"))
      (executable! dir "podman"
                   (str "printf '%s\\n' \"$*\" >> \"$TRACE\"\n"
                        "[ \"$#\" = 4 ] || exit 9\n"
                        "case \"$*\" in\n"
                        "'machine inspect --format {{.State}}') printf '%s\\n' \"$STATE\";;\n"
                        "'machine inspect --format {{.ConnectionInfo.PodmanSocket.Path}}') "
                        "printf '%s\\n' \"$SOCKET\";;\n"
                        "*) exit 9;;\nesac\n"))
      (is (= {:error "Podman machine is not running.\nStart it with: podman machine start"}
             (discover "stopped" path)))
      (is (= "machine inspect --format {{.State}}\n" (slurp trace)))
      (doseq [state ["starting" "unknown" "stopped\nnoise"]]
        (is (str/starts-with? (:error (discover state path)) "Podman machine is unavailable."))
        (is (= "machine inspect --format {{.State}}\n" (slurp trace))))
      (is (str/starts-with? (:error (discover "running" "relative")) "Podman socket is unavailable."))
      (is (str/starts-with? (:error (discover "running" path)) "Podman socket is unavailable."))
      (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
        (.bind listener (UnixDomainSocketAddress/of path))
        (let [peer (future (listen-for-ping listener "HTTP/1.1 200 OK\r\n\r\n"))]
          (try
            (is (= {:docker-host (str "unix://" path)} (discover "running" path)))
            (is (= (str "machine inspect --format {{.State}}\n"
                        "machine inspect --format {{.ConnectionInfo.PodmanSocket.Path}}\n")
                   (slurp trace)))
            (is (= {:request "HEAD /_ping HTTP/1.1" :closed? true}
                   (deref peer 3000 ::timeout)))
            (finally (future-cancel peer))))))))
