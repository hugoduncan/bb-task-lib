(ns hugoduncan.bb-task-lib.act-test
  (:require [babashka.process :as proc]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.act :as act]))

(deftest invocation-defaults-test
  ;; Only absent recognized settings receive defaults; unknown settings are inert.
  (is (= {:settings {:command ["act"]
                     :runtime :auto
                     :platforms {"ubuntu-latest" "ghcr.io/catthehacker/ubuntu:act-24.04"}
                     :architecture :native
                     :network "bridge"
                     :pull? false
                     :mount-daemon-socket? false}}
         (#'act/validate-invocation nil {})
         (#'act/validate-invocation [] {"unknown" 42})
         (#'act/validate-invocation [] (sorted-map "unknown" 42))
         (#'act/validate-invocation [] (sorted-map "unknown" "ignored"))
         (#'act/validate-invocation [] {:architecture :native})
         (#'act/validate-invocation ["" "-l"] {:unknown "\u0000"})))
  (testing "valid explicit inputs survive without cleaning or merging"
    (let [opts {:command ["/path with spaces/act" "" "--"]
                :runtime :podman
                :docker-host " unix:///socket "
                :platforms {}
                :architecture "unfamiliar/architecture"
                :network ""
                :pull? true
                :mount-daemon-socket? true}]
      (is (= {:settings opts} (#'act/validate-invocation ["-W" "a ; b"] opts))))))

(def ^:private nonblank-string [#"(?i)non[- ]?blank|not (?:be )?blank" #"(?i)string"])
(def ^:private runtime-values [:auto :docker :podman])
(def ^:private remove-nul [#"(?i)\bNUL\b" #"(?i)remove|strip|without|no |not .*allow"])

(defn- assert-advice [message subject guidance]
  (is (re-find subject message))
  (doseq [meaning guidance] (is (re-find meaning message)))
  (is (not (re-find #"private|secret|:invalid|\u0000|unix:///socket|:amd64|:linux/amd64|\b123\b"
                    message))))

(defn- diagnostic? [message subject guidance rejected]
  (let [keyword-token #"(?<![\w:/-]):[\w?/-]+(?=$|[\s,;:!()\[\]'\"`]|\.(?!\w))"
        [setting & choices] (re-seq keyword-token message)
        prose (str/replace message keyword-token " ")
        ;; A pair of permitted choices isn't a disclosure of a rejected string.
        prose-without-choices (if (#{:pull? :mount-daemon-socket?} subject)
                                (str/replace prose #"(?i)\btrue\s+(?:or|and)\s+false\b" " ")
                                prose)]
    (and (= (when (keyword? subject) (str subject)) setting)
         (= (into #{} (comp (filter keyword?) (map str)) guidance) (set choices))
         (every? #(re-find % message) (remove keyword? (cons subject guidance)))
         (not (str/includes? message (pr-str rejected)))
         (or (not (string? rejected)) (empty? rejected)
             (not (str/includes? prose-without-choices rejected))))))

(defn- assert-invalid [{:keys [status error]} setting guidance rejected]
  (is (= 2 status))
  (is (diagnostic? error setting guidance rejected))
  (is (not (re-find #"private|secret|\u0000|unix:///socket|\b123\b" error))))

(deftest diagnostic-test
  (let [runtime? #(diagnostic? % :runtime runtime-values "docker")]
    (is (runtime? "Set :runtime to :auto, :docker or :podman."))
    (doseq [message [":docker-host requires :auto, :docker or :podman"
                     ":runtime requires :auto, :docker-host or :podman"
                     ":runtime requires :auto or :podman"
                     ":runtime requires :auto, :docker or :podman-extra"
                     ":runtime-extra requires :auto, :docker or :podman"
                     ":runtime requires :auto, :docker or :podman; got docker"]]
      (is (not (runtime? message)) message)))
  (is (not (diagnostic? "Set :runtime to a nonblank string." :docker-host nonblank-string "")))
  (is (not (diagnostic? ":architecture requires :native-extra" :architecture [:native] nil)))
  (doseq [value ["false" 0 "true" 1]
          echo [(str value) (pr-str value)]]
    (is (not (diagnostic? (str ":pull? requires boolean; got " echo) :pull? [#"boolean"] value)))))

(deftest invalid-settings-test
  ;; Invalid recognized settings fail even when a host or CLI flag would win.
  (doseq [opts [nil [] "private-options"]]
    (testing (pr-str opts)
      (assert-invalid (#'act/validate-invocation [] opts) #"(?i)options" [#"(?i)\bmap\b"] opts)))
  (doseq [[setting invalid-values guidance]
          [[:command [[] '("act") [123] ["act" 123]] [#"(?i)non[- ]?empty|at least one" #"vector" #"string"]]
           [:runtime [:private-runtime "docker"] runtime-values]
           [:docker-host ["" " \t" 123] nonblank-string]
           [:platforms [[] {123 "image"} {"label" :private-image}
                        (array-map "valid" "image" 123 "image")
                        (array-map "valid" "image" "label" :private-image)]
            [#"(?i)map" #"(?i)string.*string|string (?:keys and values|keys and vals)"]]
           [:architecture ["" " \t" :amd64 :linux/amd64 123] (conj nonblank-string :native)]
           [:network [:private-network] [#"(?i)string"]]
           [:pull? ["false" 0] [#"(?i)boolean|true.*false"]]
           [:mount-daemon-socket? ["true" 1] [#"(?i)boolean|true.*false"]]]
          value (conj invalid-values nil)]
    (testing (str "Expected validation of " setting " for " (pr-str value))
      (assert-invalid (#'act/validate-invocation ["--help" "--pull" "--network=host"
                                                  "--container-daemon-socket=/socket"
                                                  "--container-architecture=linux/amd64"
                                                  "--platform=label=image"]
                                                 (assoc {:docker-host "unix:///socket"} setting value))
                      setting guidance value))))

(deftest nul-and-argument-validation-test
  ;; Non-string arguments and NULs cannot cross the process boundary.
  (let [nul-value "private\u0000value"]
    (doseq [[setting value] [[:command [nul-value]]
                             [:command ["act" nul-value]]
                             [:platforms {nul-value "image"}]
                             [:platforms {"label" nul-value}]
                             [:docker-host nul-value]
                             [:architecture nul-value]
                             [:network nul-value]]]
      (testing (str "NUL in " (str/replace (pr-str [setting value]) "\u0000" "\\u0000"))
        (assert-invalid (#'act/validate-invocation [] {setting value}) setting remove-nul nul-value)))
    (assert-invalid (#'act/validate-invocation ["--help" "--" nul-value] {})
                    #"(?i)argument 3\b" remove-nul nul-value))
  (assert-invalid (#'act/validate-invocation ["--help" :private-value] {})
                  #"(?i)argument 2\b" [#"(?i)string"] :private-value))

(deftest daemon-free-arguments-test
  ;; Operations and malformed flags reach act without execution prerequisites.
  (doseq [argv [["--help"] ["--version"] ["--list"] ["--graph"] ["--validate"]
                ["--bug-report"] ["--man-page"] ["--list-options"] ["--dryrun"]
                ["pull_request" "-l"] ["push" "-qh"] ["-n"] ["-g"]
                ["--help=bad"] ["--help=bad" "--help=false"] ["--strict=TrUe"]
                ["--pull=bad" "--pull=false"] ["-W" "--" "-l"] ["--help" "--list=false"]
                ["--list=1"] ["--list=false" "--list=True"]
                ["--list="] ["-W"] ["--network"] ["--unknown" "-l"] ["-Xl"]]]
    (is (false? (:execution? (#'act/scan-argv argv))) (pr-str argv))))

(deftest execution-arguments-test
  ;; Operands and tokens beyond the separator cannot bypass prerequisites.
  (doseq [argv [[] ["-h=F"] ["-W" "-l"] ["-W-l"] ["--workflows=-l"]
                ["--list=1" "--list=false"] ["--list=True" "--list=false"]
                ["-l" "--list=false"] ["--" "-l" "--pull"]
                ["-qW" "-l"] ["-W" "--pull"] ["--unknown=-l"] ["-"]]]
    (is (true? (:execution? (#'act/scan-argv argv))) (pr-str argv))))

(deftest numeric-operands-test
  ;; D12: act owns numeric conversion; a separate operation still bypasses setup.
  (doseq [argv [["--concurrent-jobs=bad"] ["--cache-server-port=65536"]
                ["--concurrent-jobs" "bad"] ["--cache-server-port" "65536"]
                ["--concurrent-jobs" "-l"] ["--cache-server-port" "-l"]]]
    (testing (pr-str argv)
      (is (true? (:execution? (#'act/scan-argv argv))))
      (is (false? (:execution? (#'act/scan-argv (conj argv "--list"))))))))

(deftest argv-override-facts-test
  ;; Retain each mapping and distinguish flag-shaped values from real overrides.
  (is (= {:execution? true
          :flags {"workflows" ["--pull" "=" ""] "quiet" [true]
                  "platform" ["runner=first" "runner=second" "runner=third"]
                  "network" [""] "pull" [false]}}
         (#'act/scan-argv ["-W" "--pull" "-W=" "--workflows=" "-qPrunner=first" "-P=runner=second"
                           "--platform" "runner=third" "--network=" "-p=false"
                           "--" "--pull" "-l"]))))

(defn- command-for [opts argv host-arch]
  (#'act/command-argv (:settings (#'act/validate-invocation argv opts))
                      (#'act/scan-argv argv) argv host-arch))

(deftest command-preserves-invocation-test
  ;; Only the task's own flags are added; act still chooses the implicit event.
  (doseq [argv [[] ["-j" "verify"] ["-W" ".github/workflows/ci.yml"]
                ["push"] ["pull_request" "-l"]
                ["schedule" "-W" "space ; workflow.yml" "" "" "--no-skip-checkout"]]]
    (is (= (into ["/path with spaces/act" "--" ""
                  "--platform=ubuntu-latest=ghcr.io/catthehacker/ubuntu:act-24.04"
                  "--container-architecture=linux/arm64" "--network=bridge"
                  "--pull=false" "--container-daemon-socket" "-"]
                 argv)
           (command-for {:command ["/path with spaces/act" "--" ""]} argv "arm64"))
        (pr-str argv))))

(deftest command-runner-settings-test
  ;; Host aliases select the native runner only when the project delegates architecture.
  (doseq [[host flags] [["arm64" ["--container-architecture=linux/arm64"]]
                        ["aarch64" ["--container-architecture=linux/arm64"]]
                        ["amd64" ["--container-architecture=linux/amd64"]]
                        ["x86_64" ["--container-architecture=linux/amd64"]]
                        ["unknown" []]]]
    (is (= (into ["act"] (concat flags ["--network=bridge" "--pull=false"
                                        "--container-daemon-socket" "-"]))
           (command-for {:platforms {}} [] host))
        host))
  (is (= ["act" "--platform=ubuntu-latest=ghcr.io/catthehacker/ubuntu:act-24.04"
          "--network=bridge" "--pull=true" "--container-daemon-socket" "-"]
         (command-for {:pull? true} [] "unknown")))
  (doseq [arch ["linux/amd64" "unfamiliar/architecture" "--trust-project-actrc"]]
    (is (= ["act" (str "--container-architecture=" arch)
            "--network=--trust-project-actrc" "--pull=true"]
           (command-for {:platforms {} :architecture arch :network "--trust-project-actrc"
                         :pull? true :mount-daemon-socket? true}
                        [] "arm64"))
        arch)))

(deftest command-scalar-overrides-test
  ;; Only parsed CLI flags suppress settings; consumed and post-delimiter tokens do not.
  (is (= ["act" "--pull=true" "--container-daemon-socket" "-" "--network=host"]
         (command-for {:platforms {} :pull? true} ["--network=host"] "unknown")))
  (doseq [[flag expected]
          [["--network=host" ["act" "--container-architecture=linux/arm64" "--pull=false"
                              "--container-daemon-socket" "-"]]
           ["--container-architecture=linux/amd64"
            ["act" "--network=bridge" "--pull=false" "--container-daemon-socket" "-"]]
           ["--pull" ["act" "--container-architecture=linux/arm64" "--network=bridge"
                      "--container-daemon-socket" "-"]]
           ["--container-daemon-socket=/tmp/docker.sock"
            ["act" "--container-architecture=linux/arm64" "--network=bridge" "--pull=false"]]]]
    (is (= (conj expected flag) (command-for {:platforms {}} [flag] "arm64")) flag))
  (doseq [[pull? argv]
          [[false ["--container-architecture" "linux/arm64" "--network" "host"
                   "--pull" "--container-daemon-socket" "/tmp/docker.sock"]]
           [true ["--container-architecture=linux/arm64" "--network=host"
                  "--pull=false" "--container-daemon-socket=/tmp/docker.sock"]]
           [true ["--container-architecture=linux/arm64" "--network=host"
                  "-p=false" "--container-daemon-socket=-"]]]]
    (is (= (into ["act"] argv)
           (command-for {:platforms {} :architecture "linux/amd64" :network "custom" :pull? pull?}
                        argv "arm64"))
        (pr-str argv)))
  (doseq [argv [["-W" "--pull"] ["--" "--pull" "--network=host"]]]
    (is (= (into ["act" "--network=bridge" "--pull=false" "--container-daemon-socket" "-"]
                 argv)
           (command-for {:platforms {}} argv nil))
        (pr-str argv))))

(deftest command-platform-overrides-test
  ;; Preserve malformed multi-equals mappings without letting them win precedence.
  (let [opts {:platforms {"Runner" "old" "runner" "new" "İ" "project"
                          "Short" "project" "Long" "project"
                          "Linux" "project" "Extra" "image=tag"
                          "Zulu" "kept" "alpha" "kept"
                          "other" "untouched" "Other" "loses"}
              :mount-daemon-socket? true}
        argv ["-P" "linux=first" "--platform=LINUX=second" "-Pi=chosen"
              "-P" "short=cli" "--platform=long=cli"
              "-P" "RUNNER=image=extra" "--platform=Extra=cli"]]
    (is (= (into ["act" "--platform=Extra=image=tag" "--platform=Zulu=kept"
                  "--platform=alpha=kept" "--platform=other=untouched"
                  "--platform=runner=new" "--network=bridge" "--pull=false"]
                 argv)
           (command-for opts argv nil))))
  (testing "an empty map leaves platform choice entirely to act"
    (doseq [argv [[] ["-P" "custom=image"]]]
      (is (= (into ["act" "--network=bridge" "--pull=false" "--container-daemon-socket" "-"]
                   argv)
             (command-for {:platforms {}} argv nil))
          (pr-str argv)))))

(defn- runtime-fixture
  "Run selection with synthetic context output, reachable sockets and Podman result."
  [settings env {:keys [context reachable podman] :as fixture}]
  (let [observed (atom [])
        result (#'act/select-runtime
                settings env
                {:find-tool (fn [name probe-env]
                              (swap! observed conj [:find name probe-env])
                              (when (contains? fixture :context) "/fixture/docker"))
                 :inspect (fn [cmd probe-env]
                            (swap! observed conj [:inspect cmd probe-env])
                            context)
                 :ping (fn [probe-env]
                         (swap! observed conj [:ping probe-env])
                         (contains? reachable (get probe-env "DOCKER_HOST")))
                 :discover-podman (fn [probe-env _]
                                    (swap! observed conj [:podman probe-env])
                                    (or podman {:error "Podman unavailable."}))})]
    [result @observed]))

(deftest runtime-bindings-test
  ;; Bindings are opaque and must not trigger any discovery, even if unreachable.
  (doseq [runtime [:auto :docker :podman]]
    (testing (pr-str runtime)
      (is (= [{:docker-host "tcp://unreachable:1234"} []]
             (runtime-fixture {:runtime runtime :docker-host "tcp://unreachable:1234"}
                              {"DOCKER_HOST" "unix:///other.sock"} {})))))
  (doseq [inherited [" " "ssh://unreachable"]]
    (testing (pr-str inherited)
      (is (= [{:docker-host inherited} []]
             (runtime-fixture {:runtime :auto} {"DOCKER_HOST" inherited} {}))))))

(defn- docker-remedy? [error]
  (let [docker (str/join "\n" (remove #(re-find #"(?i)\bPodman\b" %) (str/split-lines error)))]
    (and (re-find #"(?i)(?<![:\w-])Docker(?: daemon)? (?:is )?(?:unavailable|not available|not running|unreachable)\b"
                  docker)
         (re-find #"(?i)start Docker|check [^.\n]*socket access|configure (?:a Unix Docker context|:docker-host)"
                  docker))))

(deftest runtime-discovery-precedence-test
  ;; Forced runtimes are isolated; auto considers Podman only after Docker fails.
  (let [docker "unix:///var/run/docker.sock"
        podman {:docker-host "unix:///podman.sock"}
        both {:reachable #{docker} :podman podman}]
    (doseq [env [{} {"DOCKER_HOST" ""}]]
      (testing (pr-str env)
        (is (= [{:docker-host docker}
                [[:find "docker" env] [:ping (assoc env "DOCKER_HOST" docker)]]]
               (runtime-fixture {:runtime :auto} env both)))))
    (let [env {"DOCKER_HOST" "inherited"}]
      (is (= [podman [[:podman env]]]
             (runtime-fixture {:runtime :podman} env both)))
      (let [[result observed] (runtime-fixture {:runtime :docker} env {:podman podman})]
        (is (docker-remedy? (:error result)))
        (is (= [[:find "docker" env] [:ping {"DOCKER_HOST" docker}]] observed))))
    (let [observed [[:find "docker" {}] [:ping {"DOCKER_HOST" docker}] [:podman {}]]]
      (is (= [podman observed] (runtime-fixture {:runtime :auto} {} {:podman podman})))
      (let [[result actual] (runtime-fixture {:runtime :auto} {} {})]
        (is (= observed actual))
        (is (docker-remedy? (:error result)))
        (is (re-find #"(?i)\bPodman (?:is )?unavailable" (:error result)))))))

(deftest docker-context-test
  ;; Installed tooling supplies the sole Docker candidate, independently of inherited host.
  (let [env {"DOCKER_HOST" "inherited" "DOCKER_CONTEXT" "local"}
        endpoint "unix:///path with spaces/docker.sock "
        observations [[:find "docker" env]
                      [:inspect ["/fixture/docker" "context" "inspect" "--format"
                                 "{{.Endpoints.docker.Host}}"]
                       (dissoc env "DOCKER_HOST")]]
        ping [:ping (assoc env "DOCKER_HOST" endpoint)]
        context {:exit 0 :out (str endpoint "\n")}]
    (is (= [{:docker-host endpoint} (conj observations ping)]
           (runtime-fixture {:runtime :docker} env {:context context :reachable #{endpoint}})))
    (testing "an empty inherited host allows auto to select the rootless Docker context"
      (let [rootless "unix:///run/user/501/docker.sock"]
        (is (= [{:docker-host rootless}
                [[:find "docker" {"DOCKER_HOST" ""}]
                 [:inspect ["/fixture/docker" "context" "inspect" "--format"
                            "{{.Endpoints.docker.Host}}"] {}]
                 [:ping {"DOCKER_HOST" rootless}]]]
               (runtime-fixture {:runtime :auto} {"DOCKER_HOST" ""}
                                {:context {:exit 0 :out (str rootless "\n")}
                                 :reachable #{rootless}})))))
    (doseq [[inspection expected] [[context (conj observations ping)]
                                   [nil observations]
                                   [(assoc context :exit 1) observations]
                                   [{:exit 0 :out "tcp://localhost:2375\n"} observations]
                                   [{:exit 0 :out "unix://relative\n"} observations]
                                   [{:exit 0 :out "unix:///one\nunix:///two\n"} observations]]]
      (let [[result actual] (runtime-fixture {:runtime :docker} env
                                             {:context inspection
                                              :reachable #{"unix:///var/run/docker.sock"}})]
        (is (docker-remedy? (:error result)) (pr-str inspection))
        (is (= expected actual) (pr-str inspection))))))

(deftest docker-socket-order-test
  ;; Without context tooling, only ordered absolute candidates are eligible.
  (let [env {"XDG_RUNTIME_DIR" "/run/user/42/" "HOME" "/home/user"}
        system "unix:///var/run/docker.sock"
        xdg "unix:///run/user/42/docker.sock"
        home "unix:///home/user/.docker/run/docker.sock"]
    (doseq [[base reachable candidates] [[env #{system xdg home} [system]]
                                         [env #{xdg home} [system xdg]]
                                         [env #{home} [system xdg home]]
                                         [{"XDG_RUNTIME_DIR" "relative" "HOME" ""}
                                          #{} [system]]]]
      (let [[result trace] (runtime-fixture {:runtime :docker} base {:reachable reachable})]
        (if (seq reachable)
          (is (= {:docker-host (peek candidates)} result))
          (is (docker-remedy? (:error result))))
        (is (= (into [[:find "docker" base]]
                     (map #(vector :ping (assoc base "DOCKER_HOST" %))) candidates)
               trace))))))

(deftest podman-observations-test
  ;; Production selection must use the current observations, even after a Docker failure.
  (doseq [runtime [:podman :auto] os ["Linux" "Mac OS X"]]
    (testing (pr-str [runtime os])
      (let [env {"XDG_RUNTIME_DIR" "/run/user/42"}
            mac? (= os "Mac OS X")
            path (if mac? "/machine" "/run/user/42/podman/podman.sock")
            host (str "unix://" path)
            state ["podman" "machine" "inspect" "--format" "{{.State}}"]
            socket (assoc state 4 "{{.ConnectionInfo.PodmanSocket.Path}}")
            trace (atom [])
            obs (assoc (#'act/local-observations)
                       :os-name (fn [] (swap! trace conj :os) os)
                       :find-tool (fn [tool _] (swap! trace conj tool) tool)
                       :inspect (fn [cmd _]
                                  (swap! trace conj cmd)
                                  {:exit 0 :out (cond (= state cmd) "running"
                                                      (= socket cmd) path
                                                      :else "unix:///docker")})
                       :ping (fn [{candidate "DOCKER_HOST"}]
                               (swap! trace conj candidate)
                               (= host candidate)))]
        (is (= {:docker-host host} (#'act/select-runtime {:runtime runtime} env obs)))
        (is (= (cond-> []
                 (= :auto runtime) (into ["docker" ["docker" "context" "inspect" "--format"
                                                    "{{.Endpoints.docker.Host}}"] "unix:///docker"])
                 true (conj :os)
                 mac? (into ["podman" state socket])
                 true (conj host))
               @trace))))))

(def ^:private directory-remedy [#"(?i)absolute" #"(?i)configure|set|specify" #":docker-host"])

(deftest linux-podman-runtime-directory-test
  ;; Invalid runtime directories must not reach any probe.
  (doseq [dir [nil "" "relative" "/bad\npath" "/bad\u0000path"]]
    (testing (pr-str dir)
      (assert-advice (:error (#'act/discover-podman "Linux" {"XDG_RUNTIME_DIR" dir} {}))
                     #"XDG_RUNTIME_DIR" directory-remedy))))

(defn- task-result [argv opts observations start]
  (let [err (java.io.StringWriter.)
        out (java.io.StringWriter.)
        result (binding [*err* err *out* out]
                 (try
                   {:status (#'act/run-task argv opts observations start)}
                   (catch Exception error {:thrown error})))]
    (assoc result :err (str err) :out (str out))))

(defn- unexpected [& _]
  (throw (AssertionError. "Unexpected host observation or child launch")))

(deftest task-validates-before-observing-test
  ;; Validation must not even read the environment or print on stdout.
  (doseq [[argv opts subject guidance]
          [[[] {:docker-host ""} :docker-host nonblank-string]
           [["--help"] {:docker-host "secret" :runtime :invalid} :runtime runtime-values]]]
    (let [{:keys [status err out]}
          (task-result argv opts {:environment unexpected} unexpected)]
      (assert-invalid {:status status :error err} subject guidance (get opts subject))
      (is (= "" out)))))

(defn- launch-fixture [env]
  (let [lookups (atom [])]
    {:environment (constantly env)
     :lookups lookups
     :find-tool (fn [name _]
                  (swap! lookups conj name)
                  (if (= "wrapper" name) "/found/wrapper" (unexpected)))
     :host-architecture unexpected
     :checkout-error unexpected
     :inspect unexpected
     :ping unexpected
     :discover-podman unexpected}))

(deftest task-bypass-launch-test
  ;; Malformed arguments bypass even without an independent host binding.
  (doseq [[bound? cases] [[true [["--help"] ["--version"] ["pull_request" "-l"] ["--graph"]
                                 ["--validate"] ["--bug-report"] ["--man-page"] ["--list-options"]
                                 ["-n"] ["push" "-qh"]]]
                          [false [["--help=bad" "--help=false"] ["-W"] ["--network"]]]]
          argv cases]
    (let [requests (atom [])
          env (cond-> {"UNRELATED" "retained"} bound? (assoc "DOCKER_HOST" "inherited"))
          opts (cond-> {:command ["wrapper" "missing-act" "--"] :platforms {}}
                 bound? (assoc :docker-host "chosen"))
          observations (assoc (launch-fixture env)
                              :host-architecture (constantly "arm64"))]
      (is (= {:status 7 :err "" :out ""}
             (task-result argv opts observations
                          #(do (swap! requests conj %) (delay {:exit 7})))) argv)
      (is (= ["wrapper"] @(:lookups observations)) argv)
      (is (= [{:cmd (into ["wrapper" "missing-act" "--" "--container-architecture=linux/arm64"
                           "--network=bridge" "--pull=false" "--container-daemon-socket" "-"] argv)
               :inherit true :env (cond-> env bound? (assoc "DOCKER_HOST" "chosen"))}]
             @requests) argv))))

(deftest task-setup-failure-test
  ;; Missing commands and unsafe checkouts fail before discovery, without a launch.
  (doseq [argv [["-l"] ["push"]]]
    (testing (pr-str argv)
      (let [{:keys [lookups] :as obs} (launch-fixture {})
            missing (fn [name _] (swap! lookups conj name) nil)
            result (task-result argv {:command ["runner-xyz"]}
                                (assoc obs :find-tool missing) unexpected)]
        (is (= ["runner-xyz"] @lookups))
        (is (= {:status 1 :out ""} (dissoc result :err)))
        (let [diagnosis (some #(when (re-find #"(?i)not found|cannot find|unavailable|missing executable" %)
                                 %)
                              (str/split (:err result) #"[.;]\s+|\r?\n"))]
          (is (re-find #"(?<![\w./-])runner-xyz(?![\w/-]|\.\S)" (or diagnosis ""))))
        (assert-advice (:err result) #"(?i)not found|cannot find|unavailable|missing executable"
                       [#"(?i)\binstall\b|(?:correct|configure|set|check)\s+:command\b"]))))
  (doseq [[argv opts] [[["-W" "-l"] {}] [["-l" "--list=false"] {}]
                       [["--" "-l" "--pull"] {}] [["-h=F"] {}]
                       [["--concurrent-jobs=bad"] {}] [["--cache-server-port=65536"] {}]
                       [["push"] {:docker-host "unix:///explicit.sock"}]]]
    (let [obs (assoc (launch-fixture {}) :checkout-error (constantly "Use a regular clone."))]
      (is (= {:status 1 :out "" :err "Use a regular clone.\n"}
             (task-result argv (assoc opts :command ["wrapper"]) obs unexpected)) argv)
      (is (= ["wrapper"] @(:lookups obs)) argv)))
  (let [obs (assoc (#'act/local-observations)
                   :environment (constantly {}) :os-name (constantly "Linux")
                   :find-tool (:find-tool (launch-fixture {})) :checkout-error (constantly nil)
                   :inspect unexpected :ping unexpected :host-architecture unexpected)
        result (task-result [] {:command ["wrapper"] :runtime :podman} obs unexpected)]
    (is (= {:status 1 :out ""} (dissoc result :err)))
    (assert-advice (:err result) #"XDG_RUNTIME_DIR" directory-remedy)
    (testing "automatic exhaustion reports both remedies"
      (let [pings (atom [])
            automatic (assoc obs :environment (constantly {"XDG_RUNTIME_DIR" "/run/user/42"})
                             :find-tool (fn [tool _] (when (= "wrapper" tool) tool))
                             :ping (fn [env] (swap! pings conj (get env "DOCKER_HOST")) false))
            failed (task-result [] {:command ["wrapper"]} automatic unexpected)]
        (is (= {:status 1 :out ""} (dissoc failed :err)))
        (is (docker-remedy? (:err failed)))
        (is (re-find #"Podman.*systemctl --user start podman.socket" (:err failed)))
        (is (= ["unix:///var/run/docker.sock" "unix:///run/user/42/docker.sock"
                "unix:///run/user/42/podman/podman.sock"] @pings))))))

(deftest task-launch-failure-test
  ;; Unreachable bindings are not probed or retried, and start and wait failures differ.
  (let [opts {:command ["wrapper" "--"] :docker-host "unix:///no-daemon"}
        obs (assoc (launch-fixture {}) :checkout-error (constantly nil))
        argv ["--container-architecture=custom"]]
    (doseq [phase [:start :wait]]
      (testing (name phase)
        (let [requests (atom [])
              failure (ex-info (str (name phase) " failed") {})
              result (task-result argv opts obs
                                  (fn [request]
                                    (swap! requests conj request)
                                    (if (= :start phase)
                                      (throw failure)
                                      (delay (throw failure)))))]
          (is (= [{"DOCKER_HOST" "unix:///no-daemon"}] (mapv :env @requests)))
          (if (= :start phase)
            (is (= {:status 1 :out "" :err "Could not run wrapper: start failed\n"} result))
            (do (is (identical? failure (:thrown result)))
                (is (= {:out "" :err ""} (dissoc result :thrown))))))))))

(deftest task-absolute-command-subprocess-test
  ;; Exercise the actual executable check and launch with no PATH or daemon.
  (let [observations (assoc (#'act/local-observations) :environment (constantly {}))
        opts {:command ["/bin/sh" "-c" "exit 7" "--"] :architecture "custom"}]
    (is (= {:status 7 :out "" :err ""}
           (task-result ["-l"] opts observations proc/process)))))

(deftest task-explicit-architecture-test
  ;; An explicit architecture does not read the host architecture.
  (let [env {"DOCKER_HOST" "inherited"}
        request (promise)
        opts {:command ["wrapper"] :architecture "linux/386"}]
    (is (= {:status 0 :err "" :out ""}
           (task-result ["-l"] opts (launch-fixture env)
                        #(do (deliver request %) (delay {:exit 0})))))
    (let [started (deref request 0 nil)]
      (is (= env (:env started)))
      (is (some #{"--container-architecture=linux/386"} (:cmd started))))))

(deftest bypass-launch-settings-test
  ;; A bypass can supply an explicit child binding but never selects a runtime.
  (let [scan (#'act/scan-argv ["--help"])
        env {"DOCKER_HOST" "inherited"}
        observations {:checkout-error unexpected :find-tool unexpected}]
    (is (= {:docker-host "explicit"}
           (#'act/launch-settings {:docker-host "explicit"} scan env observations)))
    (let [prepared (#'act/launch-settings {:runtime :docker} scan env observations)]
      (is (map? prepared))
      (is (nil? (:error prepared)))
      (is (nil? (:docker-host prepared))))))

(deftest command-wrapper-delimiter-test
  ;; The wrapper's delimiter does not shield the user architecture override from scanning.
  (let [prefix ["wrapper" "/path with spaces/act" "--"]
        argv ["-l" "--container-architecture" "linux/arm64"]]
    (is (= (into (into prefix ["--network=bridge" "--pull=false" "--container-daemon-socket" "-"])
                 argv)
           (command-for {:command prefix :platforms {} :architecture "linux/amd64"}
                        argv nil)))))

(deftest native-workflow-selection-test
  ;; Workflow and job selection leave the event implicit and keep runner defaults.
  (doseq [argv [["-W" ".github/workflows/matrix.yml"]
                ["-W" ".github/workflows/matrix.yml" "-j" "verify"]]]
    (is (= (into ["act"
                  "--platform=ubuntu-latest=ghcr.io/catthehacker/ubuntu:act-24.04"
                  "--container-architecture=linux/arm64"
                  "--network=bridge" "--pull=false" "--container-daemon-socket" "-"]
                 argv)
           (command-for {:runtime :podman} argv "aarch64")))))

(deftest project-podman-emulation-example-test
  ;; The registration example selects amd64 even on an arm64 host.
  (let [argv ["-j" "verify"]
        opts {:runtime :podman :architecture "linux/amd64"}]
    (is (= (into ["act"
                  "--platform=ubuntu-latest=ghcr.io/catthehacker/ubuntu:act-24.04"
                  "--container-architecture=linux/amd64"
                  "--network=bridge" "--pull=false" "--container-daemon-socket" "-"]
                 argv)
           (command-for opts argv "aarch64")))))
