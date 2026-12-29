(ns hugoduncan.bb-task-lib.act
  "Run GitHub Actions locally with act."
  (:require [babashka.fs :as fs]
            [babashka.process :as proc]
            [clojure.string :as str]
            [hugoduncan.bb-task-lib.launch :as launch])
  (:import [java.io ByteArrayOutputStream]
           [java.lang ProcessBuilder]
           [java.net StandardProtocolFamily UnixDomainSocketAddress]
           [java.nio ByteBuffer]
           [java.nio.channels Channels SocketChannel]
           [java.nio.file NoSuchFileException]
           [java.nio.file.attribute BasicFileAttributes]
           [java.util.concurrent TimeUnit]))

(def ^:private defaults
  {:command ["act"]
   :runtime :auto
   :platforms {"ubuntu-latest" "ghcr.io/catthehacker/ubuntu:act-24.04"}
   :architecture :native
   :network "bridge"
   :pull? false
   :mount-daemon-socket? false})

(defn- nonblank-string? [value]
  (and (string? value) (not (str/blank? value))))

(def ^:private setting-rules
  [[:command #(and (vector? %) (seq %) (every? string? %))
    "a nonempty vector of strings" identity]
   [:runtime #{:auto :docker :podman} ":auto, :docker or :podman"]
   [:docker-host nonblank-string? "a nonblank string"]
   [:platforms #(and (map? %) (every? string? (keys %)) (every? string? (vals %)))
    "a map from strings to strings" #(mapcat identity %)]
   [:architecture #(or (= :native %) (nonblank-string? %))
    ":native or a nonblank string"]
   [:network string? "a string"]
   [:pull? boolean? "a boolean"]
   [:mount-daemon-socket? boolean? "a boolean"]])

(defn- contains-nul? [value]
  (and (string? value) (str/includes? value "\u0000")))

(defn- setting-error [opts [setting valid? required-form strings]]
  (when (contains? opts setting)
    (let [value (get opts setting)]
      (cond
        (not (valid? value)) (str "Set " setting " to " required-form ".")
        (some contains-nul? ((or strings vector) value))
        (str "Remove NUL characters from " setting ".")))))

(defn- argument-error [argv]
  (some (fn [[index arg]]
          (let [label (str "argument " (inc index))]
            (cond
              (not (string? arg)) (str "Supply " label " as a string.")
              (contains-nul? arg) (str "Remove NUL characters from " label "."))))
        (map-indexed vector argv)))

(defn- validate-invocation
  "Return normalized settings or a status-2 error to report before observations."
  [argv opts]
  (if-not (map? opts)
    {:status 2 :error "Supply act task options as a map."}
    ;; The caller's map may not support keyword lookups (e.g. sorted string keys).
    (let [known (into #{} (map first) setting-rules)
          settings (into {} (filter #(known (key %))) opts)]
      (if-let [message (or (some #(setting-error settings %) setting-rules)
                           (argument-error argv))]
        {:status 2 :error message}
        {:settings (merge defaults settings)}))))

;;; Root flag arities from act v0.2.99, including Cobra's help and version.

(def ^:private bypass-flags
  #{"help" "version" "list" "graph" "validate" "bug-report" "man-page"
    "list-options" "dryrun"})

(def ^:private boolean-flags
  #{"help" "version" "list" "graph" "validate" "bug-report" "man-page"
    "list-options" "dryrun" "watch" "strict" "reuse" "bind" "pull" "rebuild"
    "detect-event" "privileged" "use-gitignore" "rm" "no-recurse" "verbose" "json"
    "log-prefix-job-id" "quiet" "insecure-secrets" "no-skip-checkout"
    "no-cache-server" "action-offline-mode" "use-new-action-cache"
    "trust-project-actrc"})

(assert (every? boolean-flags bypass-flags))

(def ^:private value-flags
  #{"job" "remote-name" "secret" "var" "env" "input" "platform" "eventpath"
    "defaultbranch" "userns" "container-cap-add" "container-cap-drop"
    "replace-ghe-action-with-github-com" "replace-ghe-action-token-with-github-com"
    "matrix" "actor" "workflows" "directory" "secret-file" "var-file" "env-file"
    "input-file" "container-architecture" "container-daemon-socket" "container-options"
    "container-options-policy" "github-instance" "artifact-server-path"
    "artifact-server-addr" "artifact-server-port" "cache-server-path"
    "cache-server-external-url" "cache-server-addr" "cache-server-port"
    "action-cache-path" "network" "local-repository" "concurrent-jobs"})

(def ^:private short-flags
  {\h "help" \w "watch" \l "list" \g "graph" \j "job" \s "secret"
   \P "platform" \r "reuse" \b "bind" \p "pull" \e "eventpath" \a "actor"
   \W "workflows" \C "directory" \v "verbose" \q "quiet" \n "dryrun"})

(def ^:private bool-values
  {"1" true "t" true "T" true "true" true "TRUE" true "True" true
   "0" false "f" false "F" false "false" false "FALSE" false "False" false})

(defn- short-flag
  "Return [flag] for a bare flag, [flag attached] for an operand or
   [flag nil suffix] to continue scanning the cluster. Only strip = when
   followed by a value: pflag treats the entire suffix of -W= as \"=\"."
  [shorts]
  (let [flag (short-flags (first shorts))
        suffix (subs shorts 1)]
    (cond
      (and (< 1 (count suffix)) (str/starts-with? suffix "="))
      [flag (subs suffix 1)]
      (empty? suffix) [flag]
      (value-flags flag) [flag suffix]
      :else [flag nil suffix])))

(defn- scan-argv
  "Record CLI overrides and whether execution preconditions are needed."
  [argv]
  (loop [[arg & more :as remaining] (seq argv), shorts nil, flags {}, invalid? false]
    (if (and (nil? shorts) (or (nil? arg) (= "--" arg)))
      {:flags flags
       :execution? (not (or invalid? (some #(true? (peek (get flags %))) bypass-flags)))}
      (let [[flag attached suffix] (cond
                                     shorts (short-flag shorts)
                                     (str/starts-with? arg "--")
                                     (str/split (subs arg 2) #"=" 2)
                                     (and (str/starts-with? arg "-") (< 1 (count arg)))
                                     (short-flag (subs arg 1)))
            ;; A cluster continuation already consumed the token, so remaining
            ;; (not more) starts at the next possible separate operand.
            tail (if shorts remaining more)]
        (cond
          (boolean-flags flag)
          (let [value (if (nil? attached) true (bool-values attached))]
            (recur tail suffix (update flags flag (fnil conj []) value)
                   (or invalid? (nil? value))))

          (value-flags flag)
          (if-some [value (or attached (first tail))]
            (recur (if (some? attached) tail (next tail)) nil
                   (update flags flag (fnil conj []) value) invalid?)
            {:flags flags :execution? false})

          :else (recur tail suffix flags invalid?))))))

(defn- simple-lowercase [label]
  ;; Go lowers individual code points without locale rules or expansions.
  (let [lower (StringBuilder.)]
    (doseq [cp (.. ^String label codePoints toArray)]
      (.appendCodePoint lower (Character/toLowerCase (int cp))))
    (str lower)))

(defn- mapping-label [mapping]
  (let [[label image extra] (str/split mapping #"=" 3)]
    (when (and (some? image) (nil? extra))
      (simple-lowercase label))))

(defn- platform-args [platforms cli-mappings]
  (let [cli-labels (into #{} (keep mapping-label) cli-mappings)
        mappings (mapv (fn [[label image]]
                         (let [mapping (str label "=" image)]
                           [(mapping-label mapping) mapping]))
                       (sort-by key platforms))
        ;; Overwrite in original label order so the greatest spelling wins.
        winners (into {} mappings)]
    (into [] (keep (fn [[label mapping]]
                     (when (or (nil? label)
                               (and (not (contains? cli-labels label))
                                    (= mapping (get winners label))))
                       (str "--platform=" mapping))))
          mappings)))

(def ^:private native-architectures
  {"aarch64" "linux/arm64" "arm64" "linux/arm64"
   "amd64" "linux/amd64" "x86_64" "linux/amd64"})

(defn- architecture-selection [{:keys [architecture]} {:keys [flags]}]
  (when-not (contains? flags "container-architecture")
    (if (= :native architecture) {:native? true} {:value architecture})))

(defn- command-argv
  "Build the literal child command from validated settings and scanned user argv.
   Host architecture is only needed for an unsuppressed :native setting."
  [{:keys [command platforms network pull? mount-daemon-socket?] :as settings}
   {:keys [flags] :as scan} argv host-arch]
  (let [{:keys [native? value]} (architecture-selection settings scan)
        runner-arch (if native? (get native-architectures host-arch) value)]
    (into (cond-> (into command (platform-args platforms (get flags "platform")))
            runner-arch (conj (str "--container-architecture=" runner-arch))
            (not (contains? flags "network")) (conj (str "--network=" network))
            (not (contains? flags "pull")) (conj (str "--pull=" pull?))
            (and (not mount-daemon-socket?) (not (contains? flags "container-daemon-socket")))
            (conj "--container-daemon-socket" "-"))
          argv)))

;;; Bounded observations

(def ^:private probe-timeout-ms 2000)

(defn- find-tool [name env]
  (let [paths (if-some [path (get env "PATH")] (str/split path #":" -1) [])]
    (some-> (fs/which name {:paths paths}) str)))

(defn- reap-probe! [process]
  (when (.isAlive process)
    (try
      (with-open [descendants (.descendants (.toHandle process))]
        (doseq [child (iterator-seq (.iterator descendants))]
          (.destroyForcibly child)))
      (finally
        (.destroyForcibly process)
        (.waitFor process)))))

(def ^:private capture-limit (* 1024 1024))

(defn- capture-available! [input buffer]
  ;; Never block waiting for EOF: descendants can inherit a probe's pipes.
  (let [n (min (.available input) (- (inc capture-limit) (.size buffer)))]
    (when (pos? n)
      (.write buffer (.readNBytes input n))
      true)))

(defn- capture-probe [process]
  (let [deadline (+ (System/nanoTime) (* 1000000 probe-timeout-ms))
        out (ByteArrayOutputStream.)
        err (ByteArrayOutputStream.)]
    (loop []
      ;; Drain both pipes each turn, including the final bytes after exit.
      (let [running? (.isAlive process)
            stdout? (capture-available! (.getInputStream process) out)
            stderr? (capture-available! (.getErrorStream process) err)]
        (cond
          (or (> (.size out) capture-limit) (> (.size err) capture-limit)
              (>= (System/nanoTime) deadline)) nil
          (or stdout? stderr?) (recur)
          running? (do (.waitFor process 1 TimeUnit/MILLISECONDS) (recur))
          :else {:exit (.exitValue process)
                 :out (.toString out "UTF-8") :err (.toString err "UTF-8")})))))

(defn- inspect-command [cmd env]
  (try
    (let [builder (doto (ProcessBuilder. ^java.util.List cmd)
                    (.redirectInput (fs/file "/dev/null")))]
      (doto (.environment builder) (.clear) (.putAll env))
      (let [process (.start builder)]
        (try
          (capture-probe process)
          (finally (reap-probe! process)))))
    (catch java.io.IOException _ nil)))

;;; Checkout identity

(defn- git-observation [root env & args]
  (when-let [git (find-tool "git" env)]
    ;; Unsetting trace2 variables would reactivate configured targets.
    (let [quiet (into {} (remove #(str/starts-with? (key %) "GIT_TRACE")) env)]
      (inspect-command (into [git "-C" (str root)] args)
                       (assoc quiet "LC_ALL" "C" "GIT_OPTIONAL_LOCKS" "0"
                              "GIT_TRACE" "0" "GIT_TRACE2" "0"
                              "GIT_TRACE2_EVENT" "0" "GIT_TRACE2_PERF" "0")))))

(defn- path-kind [path]
  (try
    (let [{:keys [isDirectory isRegularFile]}
          (fs/read-attributes path "basic:*" {:nofollow-links true})]
      (cond isDirectory :directory, isRegularFile :file, :else :other))
    (catch NoSuchFileException _ :absent)))

(defn- absent-checkout? [root {:keys [exit out err]}]
  (and (= 128 exit)
       (= "" out)
       (= "fatal: not a git repository (or any of the parent directories): .git\n" err)
       ;; Git's absence diagnostic alone does not establish readable ancestors.
       (every? #(and (fs/executable? %) (= :absent (path-kind (fs/path % ".git"))))
               (take-while some? (iterate fs/parent root)))))

(defn- checkout-paths [root env]
  (git-observation root env "rev-parse" "--path-format=absolute"
                   "--show-toplevel" "--absolute-git-dir" "--git-common-dir"
                   "--git-path" "objects" "--git-path" "index"))

(defn- matching-checkout? [root git-dir {:keys [exit out err]}]
  (and (= 0 exit)
       (= "" err)
       (= out (str root \newline git-dir \newline git-dir \newline
                   (fs/path git-dir "objects") \newline
                   (fs/path git-dir "index") \newline))))

(defn- unsafe-config-entry? [entry]
  (let [[key value] (str/split entry #"\n" 2)]
    (if (= key "core.worktree")
      (not= ".." value)

      ;; An include may change meaning when act copies the checkout. A promisor
      ;; remote can supply objects that aren't in the copy at all.
      (or (= key "include.path")
          (str/starts-with? key "includeif.")
          (= key "extensions.partialclone")
          (and (str/starts-with? key "remote.")
               (or (str/ends-with? key ".promisor")
                   (str/ends-with? key ".partialclonefilter")))))))

(defn- local-config? [root env git-dir]
  (every? (fn [name]
            (let [path (fs/path git-dir name)]
              (case (path-kind path)
                :absent true
                :file (let [{:keys [exit out err]}
                            (git-observation root env "config" "--file" (str path)
                                             "--no-includes" "--null" "--list")]
                        (and (= 0 exit) (= "" err)
                             (not-any? unsafe-config-entry? (str/split out #"\u0000"))))
                false)))
          ["config" "config.worktree"]))

(defn- readable-metadata? [git-dir]
  (let [safe? (volatile! true)
        reject! (fn [_ _] (vreset! safe? false) :terminate)]
    (fs/walk-file-tree
     git-dir
     {:pre-visit-dir (fn [path _]
                       (if (and (fs/readable? path) (fs/executable? path))
                         :continue
                         (reject! path nil)))
      :visit-file (fn [path attrs]
                    (if (and (.isRegularFile ^BasicFileAttributes attrs)
                             (fs/readable? path))
                      :continue
                      (reject! path nil)))
      :visit-file-failed reject!})
    @safe?))

(defn- local-metadata? [git-dir]
  ;; Only resolve Git's own spellings after ruling out linked ancestors.
  (and (readable-metadata? git-dir)
       (every? #(= :absent (path-kind (fs/path git-dir %)))
               ["commondir" "objects/info/alternates" "objects/info/http-alternates"])
       (let [pack (fs/path git-dir "objects/pack")]
         (case (path-kind pack)
           :absent true
           :directory (not-any? #(re-matches #"(?is).*\.promisor" (fs/file-name %))
                                (fs/list-dir pack))
           false))))

(defn- checkout-refusal-reason [root env]
  (try
    (let [root-path (fs/real-path root)
          git-dir (fs/path root-path ".git")
          clean-env (into {"GIT_CONFIG_NOSYSTEM" "1" "GIT_CONFIG_GLOBAL" "/dev/null"}
                          (remove (fn [[name _]] (str/starts-with? name "GIT_")))
                          env)
          kind (path-kind git-dir)
          effective #(checkout-paths root-path env)
          clean #(checkout-paths root-path clean-env)]
      (case kind
        :absent (when-not (and (absent-checkout? root-path (effective))
                               (absent-checkout? root-path (clean)))
                  "Git may be selecting a repository outside the project root.")
        :directory (cond
                     (not (local-metadata? git-dir))
                     "The .git directory has redirected or unreadable metadata or object stores."

                     (not (local-config? root-path clean-env git-dir))
                     "The .git configuration is unreadable or may not survive relocation."

                     (or (some #(contains? env %)
                               ["GIT_ALTERNATE_OBJECT_DIRECTORIES" "GIT_SHALLOW_FILE"
                                "GIT_GRAFT_FILE" "GIT_REPLACE_REF_BASE" "GIT_NO_REPLACE_OBJECTS"])
                         (not (matching-checkout? root-path git-dir (effective)))
                         (not (matching-checkout? root-path git-dir (clean))))
                     "Git does not select the project's self-contained checkout.")
        "The project root's .git is not a direct directory (linked worktrees are unsupported)."))
    (catch Exception _
      "Could not verify the project's Git checkout.")))

(defn- check-checkout [root env]
  (if-not (find-tool "git" env)
    "Git executable not found. Install Git or add git to PATH."
    (when-let [reason (checkout-refusal-reason root env)]
      (str reason " Run bb act from a regular clone with the intended edits."))))

;;; Runtime selection

(defn- absolute-unix-path? [path]
  (and (string? path) (str/starts-with? path "/")
       (not (re-find #"[\u0000\r\n]" path))))

(defn- unix-endpoint-path [endpoint]
  (when (and (string? endpoint) (str/starts-with? endpoint "unix://"))
    (let [path (subs endpoint (count "unix://"))]
      (when (absolute-unix-path? path) path))))

(def ^:private successful-ping-headers
  (re-pattern (str "HTTP/1\\.[01] 200 [\t\\x20-\\x7e\\x80-\\xff]*\r\n"
                   "(?:[!#$%&'*+.^_`|~0-9A-Za-z-]+:[\t\\x20-\\x7e\\x80-\\xff]*\r\n)*+\r\n")))

(defn- valid-content-lengths? [headers]
  ;; Repeated lengths must denote the same decimal number, regardless of padding.
  (let [fields (re-seq #"(?i)\r\nContent-Length:([^\r\n]*)" headers)
        values (mapcat #(str/split (second %) #"," -1) fields)
        lengths (into #{} (map #(str/replace (str/trim %) #"^0+(?=\d)" "")) values)]
    (and (<= (count lengths) 1) (every? #(re-matches #"[0-9]+" %) lengths))))

(def ^:private complete-header-limit (* 8 1024))

(defn- ping-response? [input]
  ;; HEAD /_ping has no body. Require a complete, bounded HTTP header block.
  (let [headers (StringBuilder.)]
    (loop []
      (when (< (.length headers) complete-header-limit)
        (let [byte (.read input)]
          (when-not (= -1 byte)
            (.append headers (char byte))
            (let [n (.length headers)]
              (if (and (= 10 byte) (>= n 4)
                       (= \return (.charAt headers (- n 2)))
                       (= \newline (.charAt headers (- n 3)))
                       (= \return (.charAt headers (- n 4))))
                (let [block (str headers)]
                  (and (some? (re-matches successful-ping-headers block))
                       (valid-content-lengths? block)))
                (recur)))))))))

(defn- exchange-ping [socket path]
  (.connect socket (UnixDomainSocketAddress/of ^String path))
  (let [request (ByteBuffer/wrap
                 (.getBytes "HEAD /_ping HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                            "US-ASCII"))]
    (while (.hasRemaining request) (.write socket request)))
  (ping-response? (Channels/newInputStream socket)))

(defn- ping [env]
  (when-let [path (unix-endpoint-path (get env "DOCKER_HOST"))]
    (try
      (with-open [socket (SocketChannel/open StandardProtocolFamily/UNIX)]
        (let [probe (future
                      (try (exchange-ping socket path)
                           (catch java.io.IOException _ false)))]
          (try
            (true? (deref probe probe-timeout-ms false))
            (finally (future-cancel probe)))))
      (catch java.io.IOException _ false))))

(defn- inspection-output [{:keys [exit out]}]
  (when (and (= 0 exit) (string? out))
    (str/replace out #"\r?\n\z" "")))

(defn- context-endpoint [result]
  (let [endpoint (inspection-output result)]
    (when (unix-endpoint-path endpoint) endpoint)))

(defn- runtime-socket [base suffix]
  (when (absolute-unix-path? base)
    (str "unix://" (str/replace base #"/+$" "") suffix)))

(defn- docker-socket-candidates [env]
  (into ["unix:///var/run/docker.sock"]
        (keep (fn [[base suffix]]
                (runtime-socket base suffix)))
        [[(get env "XDG_RUNTIME_DIR") "/docker.sock"]
         [(get env "HOME") "/.docker/run/docker.sock"]]))

(defn- docker-candidates [env {lookup-tool :find-tool :keys [inspect]}]
  (if-let [docker (lookup-tool "docker" env)]
    (when-let [endpoint (context-endpoint
                         (inspect [docker "context" "inspect" "--format"
                                   "{{.Endpoints.docker.Host}}"]
                                  (dissoc env "DOCKER_HOST")))]
      [endpoint])
    (docker-socket-candidates env)))

(defn- discover-docker
  "Return the first reachable Docker endpoint, or an actionable setup error."
  [env {probe-socket :ping :as observations}]
  (if-let [endpoint (some #(when (probe-socket (assoc env "DOCKER_HOST" %)) %)
                          (docker-candidates env observations))]
    {:docker-host endpoint}
    {:error (str "Docker is unavailable. Start Docker and check local socket access, "
                 "or configure a Unix Docker context or :docker-host.")}))

(defn- podman-socket-result [endpoint env probe-socket remedy]
  (if (and endpoint (probe-socket (assoc env "DOCKER_HOST" endpoint)))
    {:docker-host endpoint}
    {:error (str "Podman socket is unavailable. " remedy)}))

(defn- discover-podman-machine [env {lookup-tool :find-tool probe-socket :ping :keys [inspect]}]
  (if-let [podman (lookup-tool "podman" env)]
    (let [inspect-field (fn [field]
                          (inspection-output
                           (inspect [podman "machine" "inspect" "--format" field] env)))]
      (case (inspect-field "{{.State}}")
        "stopped" {:error "Podman machine is not running.\nStart it with: podman machine start"}
        "running" (let [path (inspect-field "{{.ConnectionInfo.PodmanSocket.Path}}")]
                    (podman-socket-result
                     (when (absolute-unix-path? path) (str "unix://" path)) env probe-socket
                     "Check the machine's socket path and access, or configure :docker-host."))
        {:error (str "Podman machine is unavailable. Check that a machine exists and is running, "
                     "or configure :docker-host.")}))
    {:error "Podman is unavailable. Install Podman or configure :docker-host."}))

(defn- discover-podman
  "Discover and ping a local Podman socket without administering Podman."
  [os env {probe-socket :ping :as observations}]
  (case os
    "Mac OS X" (discover-podman-machine env observations)
    "Linux" (if-let [endpoint (runtime-socket (get env "XDG_RUNTIME_DIR") "/podman/podman.sock")]
              (podman-socket-result
               endpoint env probe-socket
               "Check socket access or start it with: systemctl --user start podman.socket")
              {:error "Podman discovery requires an absolute XDG_RUNTIME_DIR; set it or configure :docker-host."})
    {:error "Podman discovery is unsupported on this platform. Configure :docker-host."}))

(defn- select-runtime
  "Honor a binding without discovery, or return one discovered host or setup error."
  [{:keys [docker-host runtime]} env {select-podman :discover-podman :as observations}]
  (if-let [bound-host (or docker-host (when (= :auto runtime)
                                        (not-empty (get env "DOCKER_HOST"))))]
    {:docker-host bound-host}
    (case runtime
      :docker (discover-docker env observations)
      :podman (select-podman env observations)
      :auto (let [docker (discover-docker env observations)]
              (if (:docker-host docker)
                docker
                (let [podman (select-podman env observations)]
                  (if (:docker-host podman)
                    podman
                    {:error (str (:error docker) "\n" (:error podman))})))))))

;;; Launch

(defn- local-observations
  "Supply host observations without reading the host until requested."
  []
  {:find-tool find-tool :inspect inspect-command :ping ping
   :environment #(into {} (System/getenv))
   :host-architecture #(System/getProperty "os.arch")
   :checkout-error #(check-checkout "." %)
   :os-name #(System/getProperty "os.name")
   :discover-podman (fn [env observations]
                      (discover-podman ((:os-name observations)) env observations))})

(defn- report-error [status message]
  (binding [*out* *err*]
    (println message))
  status)

(defn- launch-settings
  [{:keys [docker-host] :as settings} {:keys [execution?]} env
   {:keys [checkout-error] :as observations}]
  (if execution?
    (if-let [error (checkout-error env)]
      {:error error}
      (select-runtime settings env observations))
    {:docker-host docker-host}))

(defn- launch-request [settings scan argv host-arch env {:keys [docker-host]}]
  {:cmd (command-argv settings scan argv host-arch)
   :inherit true
   :env (cond-> env docker-host (assoc "DOCKER_HOST" docker-host))})

(defn- run-task
  "Validate, prepare and launch act at most once, returning its exit status."
  [argv opts {lookup-tool :find-tool :keys [environment host-architecture] :as observations}
   start-process]
  (let [{:keys [settings status error]} (validate-invocation argv opts)]
    (if error
      (report-error status error)
      (let [program (first (:command settings))
            env (environment)]
        (if-not (lookup-tool program env)
          (report-error 1 (str "Executable not found: " program
                               ". Install act or correct :command."))
          (let [scan (scan-argv argv)
                prepared (launch-settings settings scan env observations)]
            (if-let [setup-error (:error prepared)]
              (report-error 1 setup-error)
              (let [host-arch (when (:native? (architecture-selection settings scan))
                                (host-architecture))]
                (launch/exit-status
                 (launch-request settings scan argv host-arch env prepared)
                 program start-process)))))))))

(defn run
  "Run GitHub Actions locally with act and exit with its status.

   Forward command-line arguments literally. The optional map configures
   :command (an executable and fixed arguments), :docker-host, :runtime
   (:auto, :docker or :podman), :platforms, :architecture, :network,
   :pull? and :mount-daemon-socket?."
  ([] (run {}))
  ([opts]
   (System/exit (run-task *command-line-args* opts (local-observations) proc/process))))
