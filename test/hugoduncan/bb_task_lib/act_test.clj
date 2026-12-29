(ns hugoduncan.bb-task-lib.act-test
  (:require [babashka.process :as proc]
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

(deftest invalid-settings-test
  ;; Invalid recognized settings fail even when a host or CLI flag would win.
  (doseq [opts [nil [] "private-options"]]
    (is (= {:status 2 :error "Supply act task options as a map."}
           (#'act/validate-invocation [] opts))))
  (doseq [[setting invalid-values required-form]
          [[:command [[] '("act") [123]] "a nonempty vector of strings"]
           [:runtime [:private-runtime "docker"] ":auto, :docker or :podman"]
           [:docker-host ["" " \t" 123] "a nonblank string"]
           [:platforms [[] {123 "image"} {"label" :private-image}] "a map from strings to strings"]
           [:architecture ["" " \t" :amd64 :linux/amd64 123] ":native or a nonblank string"]
           [:network [:private-network] "a string"]
           [:pull? ["false" 0] "a boolean"]
           [:mount-daemon-socket? ["true" 1] "a boolean"]]
          value (conj invalid-values nil)]
    (is (= {:status 2 :error (str "Set " setting " to " required-form ".")}
           (#'act/validate-invocation ["--help" "--pull" "--network=host"
                                       "--container-daemon-socket=/socket"
                                       "--container-architecture=linux/amd64"
                                       "--platform=label=image"]
                                      (assoc {:docker-host "unix:///socket"} setting value)))
        (str "Expected validation of " setting " for " (pr-str value)))))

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
      (is (= {:status 2 :error (str "Remove NUL characters from " setting ".")}
             (#'act/validate-invocation [] {setting value}))))
    (is (= {:status 2 :error "Remove NUL characters from argument 3."}
           (#'act/validate-invocation ["--help" "--" nul-value] {}))))
  (is (= {:status 2 :error "Supply argument 2 as a string."}
         (#'act/validate-invocation ["--help" :private-value] {}))))

(deftest daemon-free-arguments-test
  ;; Operations and malformed flags reach act without execution prerequisites.
  (doseq [argv [["--help"] ["--version"] ["--list"] ["--graph"] ["--validate"]
                ["--bug-report"] ["--man-page"] ["--list-options"] ["--dryrun"]
                ["pull_request" "-l"] ["push" "-qh"] ["-n"] ["-g"]
                ["--help=bad"] ["--help=bad" "--help=false"] ["--strict=TrUe"]
                ["--pull=bad" "--pull=false"]
                ["--list="] ["-W"] ["--network"] ["--unknown" "-l"] ["-Xl"]]]
    (is (false? (:execution? (#'act/scan-argv argv))) (pr-str argv))))

(deftest execution-arguments-test
  ;; Operands and tokens beyond the separator cannot bypass prerequisites.
  (doseq [argv [[] ["-h=F"] ["-W" "-l"] ["-W-l"] ["--workflows=-l"]
                ["-l" "--list=false"] ["--" "-l" "--pull"]
                ["-W" "--" "push"] ["-W" "--pull"] ["--unknown=-l"] ["-"]]]
    (is (true? (:execution? (#'act/scan-argv argv))) (pr-str argv))))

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
  (doseq [arch ["linux/amd64" "unfamiliar/architecture" "--trust-project-actrc"]]
    (is (= ["act" (str "--container-architecture=" arch)
            "--network=--trust-project-actrc" "--pull=true"]
           (command-for {:platforms {} :architecture arch :network "--trust-project-actrc"
                         :pull? true :mount-daemon-socket? true}
                        [] "arm64"))
        arch)))

(deftest command-scalar-overrides-test
  ;; Only parsed CLI flags suppress settings; consumed and post-delimiter tokens do not.
  (doseq [argv [["--container-architecture" "linux/arm64" "--network" "host"
                 "--pull" "--container-daemon-socket" "/tmp/docker.sock"]
                ["--container-architecture=linux/arm64" "--network=host"
                 "--pull=false" "--container-daemon-socket=/tmp/docker.sock"]
                ["--container-architecture=linux/arm64" "--network=host"
                 "-p=false" "--container-daemon-socket=-"]]]
    (is (= (into ["act"] argv)
           (command-for {:platforms {} :architecture "linux/amd64" :network "custom"}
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
                          "Linux" "project" "Extra" "image=tag"
                          "other" "untouched" "Other" "loses"}
              :mount-daemon-socket? true}
        argv ["-P" "linux=first" "--platform=LINUX=second" "-Pi=chosen"
              "-P" "RUNNER=image=extra" "--platform=Extra=cli"]]
    (is (= (into ["act" "--platform=Extra=image=tag" "--platform=other=untouched"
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
  [settings env {:keys [context reachable podman]}]
  (let [observed (atom [])
        result (#'act/select-runtime
                settings env
                {:find-tool (fn [name probe-env]
                              (swap! observed conj [:find name probe-env])
                              (when context "/fixture/docker"))
                 :inspect (fn [cmd probe-env]
                            (swap! observed conj [:inspect cmd probe-env])
                            context)
                 :ping (fn [probe-env]
                         (swap! observed conj [:ping probe-env])
                         (contains? reachable (get probe-env "DOCKER_HOST")))
                 :discover-podman (fn [probe-env]
                                    (swap! observed conj [:podman probe-env])
                                    (or podman {:error "Podman unavailable."}))})]
    [result @observed]))

(deftest runtime-bindings-test
  ;; Bindings are opaque and must not trigger any discovery, even if unreachable.
  (doseq [runtime [:auto :docker :podman]]
    (is (= [{:docker-host "tcp://unreachable:1234"} []]
           (runtime-fixture {:runtime runtime :docker-host "tcp://unreachable:1234"}
                            {"DOCKER_HOST" "unix:///other.sock"} {}))))
  (doseq [inherited [" " "ssh://unreachable"]]
    (is (= [{:docker-host inherited} []]
           (runtime-fixture {:runtime :auto} {"DOCKER_HOST" inherited} {})))))

(deftest runtime-discovery-precedence-test
  ;; Forced runtimes are isolated; auto considers Podman only after Docker fails.
  (let [docker "unix:///var/run/docker.sock"
        podman {:docker-host "unix:///podman.sock"}
        both {:reachable #{docker} :podman podman}]
    (doseq [env [{} {"DOCKER_HOST" ""}]]
      (is (= [{:docker-host docker}
              [[:find "docker" env] [:ping (assoc env "DOCKER_HOST" docker)]]]
             (runtime-fixture {:runtime :auto} env both))))
    (let [env {"DOCKER_HOST" "inherited"}]
      (is (= [podman [[:podman env]]]
             (runtime-fixture {:runtime :podman} env both)))
      (let [[result observed] (runtime-fixture {:runtime :docker} env {:podman podman})]
        (is (re-find #"Docker is unavailable" (:error result)))
        (is (= [[:find "docker" env] [:ping {"DOCKER_HOST" docker}]] observed))))
    (let [observed [[:find "docker" {}] [:ping {"DOCKER_HOST" docker}] [:podman {}]]]
      (is (= [podman observed] (runtime-fixture {:runtime :auto} {} {:podman podman})))
      (let [[result actual] (runtime-fixture {:runtime :auto} {} {})]
        (is (= observed actual))
        (is (re-find #"Docker is unavailable.*\nPodman unavailable" (:error result)))))))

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
        (is (= {:docker-host rootless}
               (first (runtime-fixture {:runtime :auto} {"DOCKER_HOST" ""}
                                       {:context {:exit 0 :out (str rootless "\n")}
                                        :reachable #{rootless}}))))))
    (doseq [[inspection expected] [[context (conj observations ping)]
                                   [(assoc context :exit 1) observations]
                                   [{:exit 0 :out "tcp://localhost:2375\n"} observations]
                                   [{:exit 0 :out "unix://relative\n"} observations]
                                   [{:exit 0 :out "unix:///one\nunix:///two\n"} observations]]]
      (let [[result actual] (runtime-fixture {:runtime :docker} env
                                             {:context inspection
                                              :reachable #{"unix:///var/run/docker.sock"}})]
        (is (re-find #"Docker is unavailable" (:error result)) (pr-str inspection))
        (is (= expected actual) (pr-str inspection))))))

(deftest docker-socket-order-test
  ;; Without context tooling, only ordered absolute candidates are eligible.
  (doseq [[env candidates] [[{"XDG_RUNTIME_DIR" "/run/user/42/" "HOME" "/home/user"}
                             ["unix:///var/run/docker.sock" "unix:///run/user/42/docker.sock"
                              "unix:///home/user/.docker/run/docker.sock"]]
                            [{"XDG_RUNTIME_DIR" "relative" "HOME" ""}
                             ["unix:///var/run/docker.sock"]]]]
    (let [endpoint (peek candidates)]
      (is (= [{:docker-host endpoint}
              (into [[:find "docker" env]]
                    (map #(vector :ping (assoc env "DOCKER_HOST" %))) candidates)]
             (runtime-fixture {:runtime :docker} env {:reachable #{endpoint}}))))))

(deftest linux-podman-runtime-directory-test
  ;; Invalid runtime directories must not reach any probe.
  (doseq [dir [nil "" "relative" "/bad\npath" "/bad\u0000path"]]
    (is (= {:error "Podman discovery requires an absolute XDG_RUNTIME_DIR; set it or configure :docker-host."}
           (#'act/discover-podman "Linux" {"XDG_RUNTIME_DIR" dir} {}))
        (pr-str dir))))

(defn- task-result [argv opts observations start]
  (let [err (java.io.StringWriter.)
        out (java.io.StringWriter.)
        status (binding [*err* err *out* out]
                 (#'act/run-task argv opts observations start))]
    {:status status :err (str err) :out (str out)}))

(defn- unexpected [& _]
  (throw (AssertionError. "Unexpected host observation or child launch")))

(deftest task-validates-before-observing-test
  ;; Validation must not even read the environment or print on stdout.
  (doseq [[argv opts] [[[] {:docker-host ""}]
                       [["--help"] {:docker-host "secret" :runtime :invalid}]]]
    (let [{:keys [status err out]}
          (task-result argv opts {:environment unexpected} unexpected)]
      (is (= 2 status))
      (is (re-find #"^Set :(docker-host|runtime) to .+\n$" err))
      (is (not (re-find #"secret|:invalid" err)))
      (is (= "" out)))))

(defn- launch-fixture [env]
  {:environment (constantly env)
   :find-tool (fn [name _] (get {"wrapper" "/found/wrapper"} name))
   :host-architecture unexpected
   :checkout-error unexpected
   :inspect unexpected
   :ping unexpected
   :discover-podman unexpected})

(deftest task-bypass-launch-test
  ;; Bypass preserves opaque prefix and user args without requiring a checkout or daemon.
  (doseq [argv [["--help"] ["--version"] ["pull_request" "-l"] ["--graph"]
                ["--validate"] ["--bug-report"] ["--man-page"] ["--list-options"]
                ["-n"] ["push" "-qh"] ["--help=bad" "--help=false"]
                ["-W"] ["--network"]]]
    (let [requests (atom [])
          env {"DOCKER_HOST" "inherited" "UNRELATED" "retained"}
          opts {:command ["wrapper" "missing-act" "--"]
                :docker-host "chosen" :platforms {}}
          observations (assoc (launch-fixture env)
                              :host-architecture (constantly "arm64"))]
      (is (= {:status 7 :err "" :out ""}
             (task-result argv opts observations
                          #(do (swap! requests conj %) (delay {:exit 7})))) argv)
      (is (= [{:cmd (into ["wrapper" "missing-act" "--" "--container-architecture=linux/arm64"
                           "--network=bridge" "--pull=false" "--container-daemon-socket" "-"] argv)
               :inherit true :env (assoc env "DOCKER_HOST" "chosen")}]
             @requests) argv))))

(deftest task-setup-failure-test
  ;; Missing commands and unsafe checkouts fail before discovery, without a launch.
  (let [obs (launch-fixture {})]
    (is (= {:status 1 :out ""
            :err "Executable not found: missing. Install act or correct :command.\n"}
           (task-result ["-l"] {:command ["missing"]}
                        (assoc obs :find-tool (constantly nil)) unexpected)))
    (doseq [argv [["-W" "-l"] ["-l" "--list=false"] ["--" "-l" "--pull"] ["-h=F"]]]
      (is (= {:status 1 :out "" :err "Use a regular clone.\n"}
             (task-result argv {:command ["wrapper"]}
                          (assoc obs :checkout-error (constantly "Use a regular clone."))
                          unexpected)) argv))
    (is (= {:status 1 :out ""
            :err "Podman discovery requires an absolute XDG_RUNTIME_DIR; set it or configure :docker-host.\n"}
           (task-result [] {:command ["wrapper"] :runtime :podman}
                        (assoc obs :checkout-error (constantly nil)
                               :discover-podman #(#'act/discover-podman "Linux" % {}))
                        unexpected)))))

(deftest task-launch-failure-test
  ;; Unreachable bindings are not probed or retried, and start and wait failures differ.
  (let [opts {:command ["wrapper" "--"] :docker-host "unix:///no-daemon"}
        obs (assoc (launch-fixture {}) :checkout-error (constantly nil))
        argv ["--container-architecture=custom"]
        starts (atom 0)]
    (is (= {:status 1 :out "" :err "Could not run wrapper: start failed\n"}
           (task-result argv opts obs
                        (fn [_]
                          (swap! starts inc)
                          (throw (ex-info "start failed" {}))))))
    (is (= 1 @starts))
    (is (thrown-with-msg? Exception #"^wait failed$"
                          (task-result argv opts obs
                                       (fn [_] (delay (throw (ex-info "wait failed" {})))))))))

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
    (is (= {:docker-host nil}
           (#'act/launch-settings {:runtime :docker} scan env observations)))))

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
