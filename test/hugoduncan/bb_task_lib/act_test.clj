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
