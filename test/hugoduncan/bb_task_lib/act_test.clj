(ns hugoduncan.bb-task-lib.act-test
  (:require [clojure.test :refer [deftest is testing]]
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
