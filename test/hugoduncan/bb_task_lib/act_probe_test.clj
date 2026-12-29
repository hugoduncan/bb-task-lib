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
                              {:env git-env :in "" :out :string :err :string})]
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
              (filter #(fs/regular-file? % {:nofollow-links true})
                      (fs/glob (fs/path root ".git") "{*,**/*}" {:hidden true})))))

(defn- refusal [root env]
  (let [error (#'act/check-checkout root env)]
    (is (re-find #"regular clone with the intended edits" (or error "")))
    (or error "")))

(defn- trace-env [clone]
  (let [metadata (fs/path (fs/real-path clone) ".git")]
    (assoc git-env "GIT_TRACE" (str (fs/path metadata "probe.log"))
           "GIT_TRACE2" (str metadata))))

(deftest configured-trace-targets-test
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          config (fs/path base "global")
          env (assoc git-env "GIT_CONFIG_GLOBAL" (str config))
          disabled (assoc env "GIT_TRACE2" "0" "GIT_TRACE2_EVENT" "0" "GIT_TRACE2_PERF" "0")]
      (doseq [target ["normal" "event" "perf"]]
        (git! base "config" "--file" (str config) (str "trace2." target "Target")
              (str (fs/path (fs/real-path clone) ".git" (str target ".log")))))
      (doseq [bare? [false true]]
        (when bare? (git! clone "config" "core.bare" "true"))
        (doseq [probe-env [env disabled]]
          (testing (str "bare=" bare? " inherited disable=" (= disabled probe-env))
            (let [before (snapshot clone)]
              (if bare?
                (refusal clone probe-env)
                (is (nil? (#'act/check-checkout clone probe-env))))
              (is (= before (snapshot clone))))))))))

(deftest standalone-checkout-test
  ;; An ordinary clone does not depend on where it lives; an absent checkout is act's concern.
  (fs/with-temp-dir [base {}]
    (is (nil? (#'act/check-checkout base git-env)))
    (let [clone (clone-with-edit! base)
          before (snapshot clone)]
      (is (str/starts-with? (slurp (fs/file clone ".git/HEAD")) "ref: "))
      (is (nil? (#'act/check-checkout clone git-env)))
      (let [env (trace-env clone)
            obs {:environment (constantly env) :find-tool (constantly "act")
                 :checkout-error #(#'act/check-checkout clone %)}
            started (atom [])]
        (is (= 0 (#'act/run-task [] {:docker-host "bound" :architecture "custom"} obs
                                 #(do (swap! started conj (:env %)) (delay {:exit 0})))))
        (is (= [(assoc env "DOCKER_HOST" "bound")] @started)))
      (is (contains? before ".git/HEAD"))
      (is (= before (snapshot clone)))
      (let [copy (fs/path base "relocated")]
        (fs/copy-tree clone copy)
        (is (= (git! clone "rev-parse" "HEAD") (git! copy "rev-parse" "HEAD")))
        (is (= "edited\n" (slurp (fs/file copy "tracked"))))))))

(deftest returned-checkout-paths-test
  (fs/with-temp-dir [base {}]
    (let [root (fs/real-path (clone-with-edit! base))
          git-dir (fs/path root ".git")
          result (#'act/checkout-paths root git-env)
          paths (str/split (:out result) #"\n" -1)]
      (is (#'act/matching-checkout? root git-dir result))
      (testing "unavailable path and configuration observations refuse without throwing"
        (is (not (#'act/matching-checkout? root git-dir nil)))
        (is (not (#'act/local-config? root {} git-dir)))
        (with-redefs [act/git-observation (constantly nil)]
          (is (re-find #"configuration" (refusal root git-env))))
        (with-redefs [act/checkout-paths (constantly nil)]
          (is (re-find #"does not select" (refusal root git-env)))))
      (doseq [[i label] [[0 "worktree"] [1 "Git directory"] [2 "common directory"]]]
        (testing label
          (let [out (str/join "\n" (assoc paths i (str base)))]
            (is (not (#'act/matching-checkout? root git-dir (assoc result :out out))))))))))

(defn- assert-clone-paths [root env]
  (let [metadata (fs/path root ".git")]
    (is (= {:exit 0 :err ""
            :out (str/join "\n" [root metadata metadata (fs/path metadata "objects")
                                 (fs/path metadata "index") ""])}
           (#'act/checkout-paths root env)))))

(deftest effective-checkout-mismatch-test
  ;; A matching HEAD does not make a different Git directory safe.
  (fs/with-temp-dir [base {}]
    (let [clone (fs/real-path (clone-with-edit! base))
          env (trace-env clone)
          origin (fs/path base "origin")
          nested (fs/create-dir (fs/path clone "nested"))
          before (snapshot clone)]
      (testing "parent discovery, even when hidden by a ceiling in the effective environment"
        (is (re-find #"outside the project root" (refusal nested git-env)))
        (is (re-find #"outside the project root"
                     (refusal nested (assoc env "GIT_CEILING_DIRECTORIES" (str clone))))))
      (testing "the same commit in another Git directory"
        (is (= (git! origin "rev-parse" "HEAD") (git! clone "rev-parse" "HEAD")))
        (is (re-find #"does not select"
                     (refusal clone (assoc env "GIT_DIR" (str (fs/path origin ".git")))))))
      (testing "an external index"
        (let [original (snapshot origin)]
          (is (re-find #"does not select"
                       (refusal clone (assoc env "GIT_INDEX_FILE"
                                             (str (fs/path origin ".git/index"))))))
          (is (= original (snapshot origin)))))
      (testing "an external object directory"
        (is (re-find #"does not select"
                     (refusal clone (assoc env "GIT_OBJECT_DIRECTORY"
                                           (str (fs/path origin ".git/objects")))))))
      (testing "alternate objects are unsafe even with matching checkout paths"
        (let [original (snapshot origin)
              alternate (assoc env "GIT_ALTERNATE_OBJECT_DIRECTORIES"
                               (str (fs/path origin ".git/objects")))]
          (assert-clone-paths clone alternate)
          (is (re-find #"does not select" (refusal clone alternate)))
          (is (= original (snapshot origin)))))
      (is (= before (snapshot clone)))
      (testing "effective selection conceals a bare checkout from the host only"
        (git! clone "config" "core.bare" "true")
        (let [bare (snapshot clone)
              effective (assoc env "GIT_CONFIG_COUNT" "1" "GIT_CONFIG_KEY_0" "core.bare"
                               "GIT_CONFIG_VALUE_0" "false"
                               ;; Git can select bare mode before applying config overrides.
                               "GIT_WORK_TREE" (str clone))]
          (assert-clone-paths clone effective)
          (is (not= 0 (:exit (#'act/checkout-paths clone git-env))))
          (is (re-find #"does not select" (refusal clone effective)))
          (is (= bare (snapshot clone)))
          (is (= "edited\n" (slurp (fs/file clone "tracked")))))))))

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
          (testing (pr-str (str target))
            (fs/create-sym-link link target)
            (is (re-find #"not a direct directory" (refusal redirected git-env)))
            (is (= target (fs/read-link link)))
            (fs/delete link)))
        (is (= before (snapshot clone)))))))

(defn- assert-execution-refused [clone reason]
  (let [before (snapshot clone)
        err (java.io.StringWriter.)
        unexpected (fn [& _] (throw (AssertionError. "Discovery or launch after refusal")))
        obs {:environment (constantly git-env)
             :find-tool (fn [tool _] (if (= "act" tool) tool (unexpected)))
             :checkout-error #(#'act/check-checkout clone %)
             :inspect unexpected :discover-podman unexpected :ping unexpected}]
    (is (= 1 (binding [*err* err] (#'act/run-task [] {} obs unexpected))))
    (is (re-find reason (str err)))
    (is (str/includes? (str err) "regular clone with the intended edits"))
    (is (= before (snapshot clone)))
    (is (= "edited\n" (slurp (fs/file clone "tracked"))))))

(deftest internal-metadata-links-test
  ;; No descendant attribute lookup through a linked component, even before refusal.
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          origin (fs/path base "origin")
          saved (fs/path base "original")
          attrs fs/read-attributes]
      (doseq [[entry external] [["objects" "objects"] ["objects/info" "objects/info"]
                                ["refs/heads/redirect" "HEAD"]]]
        (testing entry
          (let [link (fs/path (fs/real-path clone) ".git" entry)
                target (fs/path origin ".git" external)
                before (snapshot origin)
                accessed (atom [])]
            (when (fs/exists? link) (fs/move link saved))
            (fs/create-sym-link link target)
            (with-redefs [fs/read-attributes
                          (fn [path & args]
                            (when (str/starts-with? (str path) (str link "/"))
                              (swap! accessed conj path))
                            (apply attrs path args))]
              (assert-execution-refused clone #"redirected or unreadable"))
            (is (empty? @accessed))
            (is (= target (fs/read-link link)))
            (is (= before (snapshot origin)))
            (fs/delete link)
            (when (fs/exists? saved) (fs/move saved link))))))))

(deftest metadata-name-identity-test
  ;; Case variants redirect Git only when the filesystem aliases the names.
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          git-dir (fs/path clone ".git")]
      (doseq [name ["COMMONDIR" "objects/info/Alternates" "objects/info/HTTP-ALTERNATES"]]
        (testing name
          (let [path (fs/path git-dir name)]
            (spit (fs/file path) "../outside\n")
            (if (fs/exists? (fs/path git-dir (str/lower-case name)))
              (assert-execution-refused clone #"metadata")
              (is (nil? (#'act/check-checkout clone git-env))))
            (fs/delete path)))))))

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
                            ["objects/info/alternates" (fs/path common "objects")]
                            ["objects/info/http-alternates" "https://outside.invalid/objects"]]]
        (testing file
          (let [path (fs/path clone ".git" file)]
            (spit (fs/file path) (str value "\n"))
            (let [before (snapshot clone)]
              (is (re-find #"redirected or unreadable" (refusal clone git-env)))
              (is (= before (snapshot clone))))
            (fs/delete path))))
      (testing "a promisor pack marker alone"
        (let [marker (fs/path clone ".git/objects/pack/pack-fixture.promisor")]
          (spit (fs/file marker) "")
          (assert-execution-refused clone #"metadata")
          (fs/delete marker)))
      (testing "a promisor marker for a custom pack basename"
        (let [pack-dir (fs/path clone ".git/objects/pack")
              hash-id (str/trim (git! clone "pack-objects" "--all" ".git/objects/pack/archive"))
              archive #(fs/path pack-dir (str "archive-" hash-id %))]
          (is (fs/regular-file? (archive ".pack")))
          (is (fs/regular-file? (archive ".idx")))
          (is (nil? (#'act/check-checkout clone git-env)))
          (spit (fs/file (archive ".promisor")) "")
          (assert-execution-refused clone #"metadata")
          (fs/delete (archive ".promisor"))))
      (testing "a remote filter alone"
        (git! clone "config" "remote.u4probe.partialclonefilter" "blob:none")
        (assert-execution-refused clone #"configuration")
        (git! clone "config" "--unset" "remote.u4probe.partialclonefilter"))
      (testing "a malformed config leaves checkout identity uncertain"
        (spit (fs/file clone ".git/config") "[broken\n" :append true)
        (let [before (snapshot clone)]
          (is (re-find #"configuration" (refusal clone git-env)))
          (is (= before (snapshot clone))))))))

(deftest relocation-sensitive-config-test
  ;; Do not rely on copied configuration that can redirect by runner location.
  (doseq [entry ["core.worktree\n/tmp/checkout" "core.worktree\nref/../.."
                 "core.worktree" "include.path\nother" "includeif.gitdir:/tmp/.path\nother"
                 "extensions.partialclone\norigin" "remote.origin.promisor\ntrue"
                 "remote.u4probe.partialclonefilter\nblob:none"]]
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
  (let [cmd ["/bin/sh" "-c" (str "test -z \"${OMITTED+x}\" || exit 8; "
                                 "read unused || printf '%s' \"$MARKER\"; printf private >&2; exit 7")]
        ;; Give the inspecting bb a known sentinel that its child must not inherit.
        form `(do (require 'hugoduncan.bb-task-lib.act)
                  (assert (= "parent" (System/getenv "OMITTED")))
                  (prn (#'act/inspect-command ~cmd {"MARKER" "observed"})))
        child (proc/process [(str (fs/which "bb")) "-cp" "src" "-e" (pr-str form)]
                            {:extra-env {"OMITTED" "parent"} :in "readable\n" :out :string :err :string})]
    (try
      (let [result (deref child 6000 ::timeout)]
        (is (= 0 (:exit result)) (:err result))
        (is (= "" (:err result)))
        (is (= {:exit 7 :out "observed" :err "private"} (read-string (:out result)))))
      (finally (proc/destroy-tree child))))
  (is (nil? (#'act/inspect-command ["/nonexistent/act-probe"] {}))))

(deftest command-capture-limit-test
  ;; Each stream has its own byte limit. An unending writer must also be reaped.
  (testing "retain at most one overflow byte even with more immediately available"
    (with-open [input (java.io.ByteArrayInputStream. (byte-array 2097152))]
      (let [buffer (java.io.ByteArrayOutputStream.)]
        (while (#'act/capture-available! input buffer))
        (is (<= (.size buffer) 1048577)))))
  (testing "both streams can reach the limit in one command"
    (let [cmd ["/bin/sh" "-c" (str "/usr/bin/head -c 1048576 /dev/zero && "
                                   "exec /usr/bin/head -c 1048576 /dev/zero >&2")]
          probe (future (#'act/inspect-command cmd {}))]
      (try
        (let [result (deref probe 6000 ::timeout)]
          (is (= 0 (:exit result)))
          (is (= 1048576 (count (:out result)) (count (:err result)))))
        (finally (future-cancel probe)))))
  (doseq [[stream redirect] [[:out ""] [:err " >&2"]]]
    (testing (name stream)
      (doseq [size [1048576 1048577]]
        (let [cmd ["/bin/sh" "-c" (str "exec /usr/bin/head -c " size " /dev/zero" redirect)]
              probe (future (#'act/inspect-command cmd {}))]
          (try
            (let [result (deref probe 6000 ::timeout)]
              (if (= size 1048576)
                (do (is (= 0 (:exit result)))
                    (is (= size (count (get result stream)))))
                (is (nil? result))))
            (finally (future-cancel probe)))))
      (fs/with-temp-dir [dir {}]
        (let [pid-file (fs/file dir "pid")
              cmd ["/bin/sh" "-c" (str "printf '%s' \"$$\" > \"$PID_FILE\"; exec /usr/bin/yes" redirect)]
              probe (future (#'act/inspect-command cmd {"PID_FILE" (str pid-file)}))]
          (try
            (is (nil? (deref probe 6000 ::timeout)))
            (is (not (.isPresent (ProcessHandle/of (parse-long (slurp pid-file))))))
            (is (= {:exit 0 :out "next\n" :err ""} (#'act/inspect-command ["/bin/echo" "next"] {})))
            (finally
              (future-cancel probe)
              (when (fs/exists? pid-file)
                (when-let [handle (.orElse (ProcessHandle/of (parse-long (slurp pid-file))) nil)]
                  (.destroyForcibly handle))))))))))

(deftest stalled-git-observation-test
  ;; A stalled Git command is uncertain and must be reaped before the check returns.
  (fs/with-temp-dir [dir {}]
    (let [root (fs/create-dir (fs/path dir "root"))
          pid-file (fs/file dir "pids")
          _ (executable! dir "git" "printf '%s' \"$$\" > \"$PID_FILE\"\nexec /bin/sleep 30\n")
          env (assoc git-env "PATH" (str dir) "PID_FILE" (str pid-file))
          started (System/nanoTime)
          check (future (#'act/check-checkout root env))]
      (try
        (let [result (deref check 6000 ::timeout)]
          (is (< (- (System/nanoTime) started) 4000000000) "Git probe exceeded four seconds")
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

(defn- sized-response [size]
  (let [prefix "HTTP/1.1 200 OK\r\nX-Test: "
        end "\r\n\r\n"]
    (str prefix (.repeat "a" (- size (count prefix) (count end))) end)))

(deftest unix-ping-test
  ;; A live listener counts only if it answers the API request with valid HTTP 200.
  (doseq [[reply expected label] [["HTTP/1.1 200 OK\r\nApi-Version: 1.43\r\n\r\n" true]
                                  ["HTTP/1.1 200 OK\r\nX-Test: a\u0000b\r\n\r\n" false]
                                  ["HTTP/1.1 200 O\u0000K\r\n\r\n" false]
                                  ["HTTP/1.1 200 OK\r\nX-Test: \u0000\r\n\r\n" false]
                                  ["HTTP/1.1 200 OK\r\nX-Test: \u0001\r\n\r\n" false]
                                  ["HTTP/1.1 200 OK\r\nX-Test: \u007f\r\n\r\n" false]
                                  ["HTTP/1.1 200 O\tK\r\nX-Test: a\tb\r\n\r\n" true]
                                  [(str "HTTP/1.1 200 OK\r\n" (.repeat "X: a\r\n" 1200) "\r\n") true]
                                  ["HTTP/1.1 200 OK\r\nContent-Length: invalid\r\n\r\n" false]
                                  ["HTTP/1.1 200 OK\r\nContent-Length: 1\r\nContent-Length: 2\r\n\r\n" false]
                                  [(sized-response 8192) true "accept 8192-byte complete header"]
                                  [(sized-response 8193) false "reject 8193-byte complete header"]
                                  ["HTTP/1.1 503 Unavailable\r\n\r\n" false]
                                  ["HTTP/1.1 200 OK\r\nnot-a-header\r\n\r\n" false]
                                  ["HTTP/1.1 200 OK\r\n" false]
                                  [nil false]]]
    (testing (or label reply "silent peer")
      (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
        (let [path (str (fs/path dir "socket"))]
          (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
            (.bind listener (UnixDomainSocketAddress/of path))
            (let [peer (future (listen-for-ping listener reply))
                  started (System/nanoTime)
                  ping (future (#'act/ping {"DOCKER_HOST" (str "unix://" path)}))]
              (try
                (is (= expected (deref ping 6000 ::timeout)))
                (when-not reply
                  (is (< (- (System/nanoTime) started) 4000000000) "Silent ping exceeded four seconds"))
                (is (= {:request "HEAD /_ping HTTP/1.1" :closed? true}
                       (deref peer 3000 ::timeout)))
                (finally
                  (future-cancel ping)
                  (future-cancel peer))))))))))

(def ^:private runtime-probes
  {:find-tool #'act/find-tool :inspect #'act/inspect-command :ping #'act/ping})

(defn- docker-context-tool! [dir]
  (executable! dir "docker" (str "[ -z \"${DOCKER_HOST+x}\" ] && "
                                 "[ \"$*\" = 'context inspect --format {{.Endpoints.docker.Host}}' ] || exit 9\n"
                                 "printf '%s\\n' \"$ENDPOINT\"\n")))

(defn- contacted? [listener]
  (try
    (when-let [peer (.accept (.configureBlocking listener false))]
      (.close peer)
      true)
    (finally (.configureBlocking listener true))))

(deftest malformed-docker-fallback-test
  ;; A malformed reply leaves auto free to select Podman; a valid one binds Docker.
  (doseq [[reply fallback?] [["HTTP/1.1 200 O\u0000K\r\n\r\n" true]
                             ["HTTP/1.1 200 OK\r\nContent-Length: invalid\r\n\r\n" true]
                             ["HTTP/1.1 200 OK\r\nContent-Length: 1\r\nContent-Length: 2\r\n\r\n" true]
                             ["HTTP/1.1 200 OK\r\n\r\n" false]]]
    (testing (pr-str reply)
      (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
        (docker-context-tool! dir)
        (fs/create-dir (fs/path dir "podman"))
        (let [docker (str (fs/path dir "docker.sock"))
              podman (str (fs/path dir "podman/podman.sock"))
              env {"PATH" (str dir) "XDG_RUNTIME_DIR" (str dir)
                   "DOCKER_HOST" "" "ENDPOINT" (str "unix://" docker)}
              obs (assoc (#'act/local-observations) :os-name (constantly "Linux"))
              exchange {:request "HEAD /_ping HTTP/1.1" :closed? true}]
          (with-open [d (ServerSocketChannel/open StandardProtocolFamily/UNIX)
                      p (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
            (.bind d (UnixDomainSocketAddress/of docker))
            (.bind p (UnixDomainSocketAddress/of podman))
            (let [docker-peer (future (listen-for-ping d reply))
                  podman-peer (when fallback? (future (listen-for-ping p "HTTP/1.1 200 OK\r\n\r\n")))
                  selection (future (#'act/select-runtime {:runtime :auto} env obs))]
              (try
                (is (= {:docker-host (str "unix://" (if fallback? podman docker))}
                       (deref selection 8000 ::timeout)))
                (is (= exchange (deref docker-peer 3000 ::timeout)))
                (if fallback?
                  (is (= exchange (deref podman-peer 3000 ::timeout)))
                  (is (not (contacted? p))))
                (finally
                  (future-cancel selection)
                  (future-cancel docker-peer)
                  (when podman-peer (future-cancel podman-peer)))))))))))

(deftest docker-context-probe-test
  ;; Docker tooling owns its candidate: broken output never switches Docker sockets.
  (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
    (let [path (str (fs/path dir "socket"))
          endpoint (str "unix://" path)
          env {"PATH" (str dir) "DOCKER_HOST" "inherited" "ENDPOINT" endpoint}]
      (docker-context-tool! dir)
      (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
        (.bind listener (UnixDomainSocketAddress/of path))
        (let [peer (future (listen-for-ping listener "HTTP/1.1 200 OK\r\n\r\n"))]
          (try
            (is (= {:docker-host endpoint} (#'act/discover-docker env runtime-probes)))
            (is (= {:request "HEAD /_ping HTTP/1.1" :closed? true}
                   (deref peer 3000 ::timeout)))
            (finally (future-cancel peer)))))
      (doseq [candidate ["unix://relative" "tcp://localhost:2375" (str endpoint "\nnoise") endpoint]]
        (testing (pr-str candidate)
          (is (re-find #"(?i)start Docker|check .*socket access|configure .*:docker-host"
                       (:error (#'act/discover-docker (assoc env "ENDPOINT" candidate) runtime-probes))))))
      (executable! dir "docker" "printf 'private error' >&2\nexit 7\n")
      (is (re-find #"(?i)start Docker|check .*socket access|configure .*:docker-host"
                   (:error (#'act/discover-docker env runtime-probes)))))))

(defn- forbidden-probe [& _]
  (throw (AssertionError. "Unexpected runtime probe")))

(deftest unsupported-podman-test
  ;; Unsupported systems need a binding, not a speculative probe.
  (let [obs {:find-tool forbidden-probe :inspect forbidden-probe :ping forbidden-probe}
        error (:error (#'act/discover-podman "FreeBSD" {} obs))]
    (is (re-find #"(?i)unsupported|not supported" error))
    (is (re-find #":docker-host" error))))

(deftest rootless-podman-probe-test
  ;; Linux discovery works with no tools on PATH, but needs a responsive API.
  (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
    (fs/create-dir (fs/path dir "podman"))
    (let [path (str (fs/path dir "podman/podman.sock"))
          probes (assoc runtime-probes :find-tool forbidden-probe :inspect forbidden-probe)
          env {"PATH" "" "XDG_RUNTIME_DIR" (str dir "/") "DOCKER_HOST" "inherited"}]
      (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
        (.bind listener (UnixDomainSocketAddress/of path))
        (let [peer (future (listen-for-ping listener "HTTP/1.1 200 OK\r\n\r\n"))]
          (try
            (is (= {:docker-host (str "unix://" path)}
                   (#'act/discover-podman "Linux" env probes)))
            (is (= {:request "HEAD /_ping HTTP/1.1" :closed? true}
                   (deref peer 3000 ::timeout)))
            (finally (future-cancel peer)))))
      (is (str/includes? (:error (#'act/discover-podman "Linux" env probes))
                         "systemctl --user start podman.socket")))))

(deftest podman-machine-probe-test
  ;; The machine's state gates socket inspection; only read-only commands are allowed.
  (fs/with-temp-dir [dir {:dir "/tmp" :prefix "act-"}]
    (let [path (str (fs/path dir "machine socket"))
          inspections (str "machine inspect --format {{.State}}\n"
                           "machine inspect --format {{.ConnectionInfo.PodmanSocket.Path}}\n")
          trace (fs/file dir "trace")
          env {"PATH" (str dir) "TRACE" (str trace) "SOCKET" path}
          discover (fn [state socket & [failure]]
                     (spit trace "")
                     (#'act/discover-podman "Mac OS X"
                                            (assoc env "STATE" state "SOCKET" socket "FAIL" (or failure ""))
                                            runtime-probes))]
      (is (= {:error "Podman is unavailable. Install Podman or configure :docker-host."}
             (#'act/discover-podman "Mac OS X" env runtime-probes)))
      (executable! dir "podman"
                   (str "printf '%s\\n' \"$*\" >> \"$TRACE\"\n"
                        "[ \"$#\" = 4 ] || exit 9\n"
                        "case \"$*\" in\n"
                        "'machine inspect --format {{.State}}') printf '%s\\n' \"$STATE\"; "
                        "[ \"$FAIL\" != state ];;\n"
                        "'machine inspect --format {{.ConnectionInfo.PodmanSocket.Path}}') "
                        "printf '%s\\n' \"$SOCKET\"; [ \"$FAIL\" != path ];;\n"
                        "*) exit 9;;\nesac\n"))
      (is (= {:error "Podman machine is not running.\nStart it with: podman machine start"}
             (discover "stopped" path)))
      (is (= "machine inspect --format {{.State}}\n" (slurp trace)))
      (doseq [[state failure] [["starting"] ["unknown"] ["stopped\nnoise"]
                               ["stopped" "state"] ["running" "state"]]]
        (testing (pr-str [state failure])
          (is (= {:error (str "Podman machine is unavailable. Check that a machine exists and is running, "
                              "or configure :docker-host.")}
                 (discover state path failure)))
          (is (= "machine inspect --format {{.State}}\n" (slurp trace)))))
      (doseq [socket ["relative" path]]
        (testing socket
          (let [error (:error (discover "running" socket))]
            (is (re-find #"Podman socket" error))
            (is (re-find #"(?i)check .*socket (?:path|access)|configure :docker-host" error))
            (is (= inspections (slurp trace))))))
      (with-open [listener (ServerSocketChannel/open StandardProtocolFamily/UNIX)]
        (.bind listener (UnixDomainSocketAddress/of path))
        (testing "a plausible path from a failed inspection never reaches the listener"
          (let [error (:error (discover "running" path "path"))]
            (is (re-find #"(?i)Podman socket.*unavailable" error))
            (is (= inspections (slurp trace))))
          (is (not (contacted? listener))))
        (let [peer (future (listen-for-ping listener "HTTP/1.1 200 OK\r\n\r\n"))]
          (try
            (is (= {:docker-host (str "unix://" path)} (discover "running" path)))
            (is (= inspections (slurp trace)))
            (is (= {:request "HEAD /_ping HTTP/1.1" :closed? true}
                   (deref peer 3000 ::timeout)))
            (finally (future-cancel peer))))))))
