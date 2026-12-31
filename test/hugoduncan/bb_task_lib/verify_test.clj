(ns hugoduncan.bb-task-lib.verify-test
  (:require [babashka.fs :as fs]
            [babashka.process :as process]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.verify :as verify])
  (:import [java.io ByteArrayOutputStream IOException]
           [java.util Arrays]))

(def ^:private checks
  [{:name "formatting" :cmd ["format" ""]}
   {:name "lint" :cmd ["lint" "a b"]}
   {:name "tests" :cmd ["test"]}
   {:name "links" :cmd ["links"]}])

(defn- text [^ByteArrayOutputStream stream]
  (.toString stream "UTF-8"))

(defn- completed [status out err]
  {:exit status :out (.getBytes out "UTF-8") :err (.getBytes err "UTF-8")})

(defn- fixture [entries responses]
  (let [out (ByteArrayOutputStream.)
        err (ByteArrayOutputStream.)
        events (atom [])
        remaining (atom responses)
        start (fn [request]
                (swap! events conj [:start request (text out) (text err)])
                (let [[response] (first (swap-vals! remaining next))]
                  (when (instance? IOException response) (throw response))
                  (reify clojure.lang.IDeref
                    (deref [_]
                      (swap! events conj [:wait])
                      (response)))))
        status (try (@#'verify/run-task entries start out err)
                    (catch Exception error error))]
    {:status status :out (text out) :err (text err) :events @events}))

(deftest preflight-test
  ;; An invalid tail prevents even the first external side effect.
  (doseq [[entries message]
          [[[] "Expected a nonempty sequential collection of checks"]
           [{} "Expected a nonempty sequential collection of checks"]]]
    (is (= {:status 2 :out "" :err (str message "\n") :events []}
           (fixture entries []))))
  (doseq [[invalid field]
          [[[] "expected a check map"]
           [(assoc (first checks) :name " ") "invalid :name"]
           [(assoc (first checks) :name "a\nb") "invalid :name"]
           [(assoc (first checks) :cmd '("format")) "invalid :cmd"]
           [(assoc (first checks) :cmd []) "invalid :cmd"]
           [(assoc (first checks) :cmd ["" "ok"]) "invalid :cmd"]
           [(assoc (first checks) :cmd ["format" 1]) "invalid :cmd"]
           [(assoc (first checks) :cmd ["format" "a\u0000b"]) "invalid :cmd"]
           [(assoc (first checks) :progress-line "") "invalid :progress-line"]
           [(assoc (first checks) :progress-line "a\rb") "invalid :progress-line"]
           [(assoc (first checks) :progress-line nil) "invalid :progress-line"]
           [(assoc (first checks) :typo true) "unexpected keys [:typo]"]]]
    (testing (pr-str invalid)
      (is (= {:status 2 :out "" :err (str "Check 2: " field "\n") :events []}
             (fixture [(first checks) invalid] []))))))

(deftest ordered-success-test
  ;; Repeated occurrences get separate passes only after output and completion.
  (let [[formatting lint] checks
        realised (atom [])
        entries (map #(do (swap! realised conj (:name %)) %) [formatting lint formatting])
        {:keys [status out err events]}
        (fixture entries [(constantly (completed 0 "formatted" "notice\n"))
                          (constantly (completed 0 "" ""))
                          (constantly (completed 0 "again\n" "partial"))])
        request (fn [cmd] {:cmd cmd :in :inherit :out :bytes :err :bytes})
        first-pass "formatted\n1. formatting passed\n"
        second-pass (str first-pass "2. lint passed\n")]
    (is (= ["formatting" "lint" "formatting"] @realised))
    (is (= [[:start (request ["format" ""]) "" ""] [:wait]
            [:start (request ["lint" "a b"]) first-pass "notice\n"] [:wait]
            [:start (request ["format" ""]) second-pass "notice\n"] [:wait]]
           events))
    (is (= 0 status))
    (is (= (str second-pass "again\n3. formatting passed\nVerification passed\n") out))
    (is (= "notice\npartial\n" err))))

(deftest failure-stops-test
  ;; Only a failed start gets a launch diagnostic; the suffix never starts.
  (doseq [[response expected-status tool-out expected-error]
          [[(constantly (completed 1 "lint detail\n" "lint warning"))
            1 "lint detail\n" "lint warning\n2. lint failed (exit 1)\n"]
           [(IOException. "not found")
            1 "" "Could not run lint: not found\n2. lint unable to start\n"]
           [(constantly (completed 127 "wrapper detail\n" "tool missing\n"))
            127 "wrapper detail\n" "tool missing\n2. lint failed (exit 127)\n"]]]
    (testing expected-error
      (let [{:keys [status out err events]}
            (fixture checks [(constantly (completed 0 "" "")) response])]
        (is (= expected-status status))
        (is (= (str "1. formatting passed\n" tool-out) out))
        (is (= (str expected-error "3. tests not run\n4. links not run\n") err))
        (is (= [["format" ""] ["lint" "a b"]]
               (into [] (comp (filter #(= :start (first %))) (map (comp :cmd second))) events)))))))

(deftest exceptions-stop-test
  ;; Unexpected errors escape unchanged, without a success or launch report.
  (let [error (ex-info "unavailable" {})]
    (testing "realising a lazy tail"
      (let [{:keys [status out err events]}
            (fixture (cons (first checks) (lazy-seq (throw error))) [])]
        (is (identical? error status))
        (is (= ["" "" []] [out err events]))))
    (testing "waiting on a started child"
      (let [{:keys [status out err events]} (fixture checks [#(throw error)])]
        (is (identical? error status))
        (is (= ["" ""] [out err]))
        (is (= [:start :wait] (mapv first events)))))
    (testing "reporting before the next start"
      (let [broken-output (proxy [java.io.OutputStream] []
                            (write ([_] (throw error))
                              ([_ _ _] (throw error))))
            err (ByteArrayOutputStream.)
            started (atom [])
            start (fn [{:keys [cmd]}]
                    (swap! started conj cmd)
                    (delay (completed 0 "" "")))]
        (is (identical? error (try
                                (@#'verify/run-task checks start broken-output err)
                                (catch Exception caught caught))))
        (is (= [["format" ""]] @started))
        (is (= "" (text err)))))))

(deftest successful-progress-test
  ;; Large runs remain readable without moving diagnostics between streams.
  (doseq [size [10 1000]
          progress-on-stdout? [true false]]
    (testing (str size " lines, progress on " (if progress-on-stdout? "stdout" "stderr"))
      (let [line "Working…"
            before (quot size 3)
            after (- size before)
            warning "Warning: check configuration\n"
            progress (str (apply str (repeat before (str line "\n")))
                          warning
                          (apply str (repeat after (str line "\n"))))
            summary (str line " (x" before ")\n" warning line " (x" after ")\n")
            path "Changed: src/a file.clj\n"
            [tool-out tool-err] (if progress-on-stdout? [progress path] [path progress])
            [expected-out expected-err] (if progress-on-stdout? [summary path] [path summary])
            entries [(assoc (first checks) :progress-line line)]
            {:keys [status out err]}
            (fixture entries [(constantly (completed 0 tool-out tool-err))])]
        (is (= 0 status))
        (is (= (str expected-out "1. formatting passed\nVerification passed\n") out))
        (is (= expected-err err))))))

(defn- utf8 [s]
  (.getBytes s "UTF-8"))

(deftest opaque-progress-output-test
  ;; Only complete exact LF runs on success may change, even with invalid UTF-8.
  (let [prefix (vec (concat (utf8 "work\nwork \nwork\r\n") [-1 0 -128 10]))
        raw (byte-array (concat prefix (utf8 "work\nwork\nwork")))
        condensed (concat prefix (utf8 "work (x2)\nwork"))]
    (doseq [[status declaration expected]
            [[0 {:progress-line "work"} condensed]
             [0 {} raw]
             [1 {:progress-line "work"} raw]]]
      (testing (str "exit " status ", declaration " (pr-str declaration))
        (let [out (ByteArrayOutputStream.)
              err (ByteArrayOutputStream.)
              lint (merge (second checks) declaration)
              entries (if (zero? status) [lint] (subvec checks 0 3))
              start (fn [{:keys [cmd]}]
                      (delay (case (first cmd)
                               "format" (completed 0 "" "")
                               "lint" {:exit status :out raw :err raw})))
              pass? (zero? status)]
          (is (= status (@#'verify/run-task entries start out err)))
          (is (= (concat (when-not pass? (utf8 "1. formatting passed\n"))
                         expected (utf8 (if pass? "\n1. lint passed\nVerification passed\n" "\n")))
                 (seq (.toByteArray out)))
              "stdout bytes and report")
          (is (= (concat expected
                         (utf8 (if pass? "\n" "\n2. lint failed (exit 1)\n3. tests not run\n")))
                 (seq (.toByteArray err)))
              "stderr bytes and report"))))))

(deftest large-dual-stream-capture-test
  ;; A real child alternates writes to both pipes; neither stream can be drained last.
  (let [line (apply str (repeat 1024 "o"))
        warning (apply str (repeat 1024 "e"))
        repetitions 1024
        script (format "(dotimes [_ %d] (println %s) (binding [*out* *err*] (println %s)))"
                       repetitions (pr-str line) (pr-str warning))
        expression (pr-str (list 'hugoduncan.bb-task-lib.verify/run
                                 [{:name "noisy" :cmd ["bb" "-e" script]}]))
        child (process/process {:out :bytes :err :bytes :cmd
                                ["bb" "-cp" "src" "-e"
                                 (str "(require 'hugoduncan.bb-task-lib.verify) " expression)]})]
    (try
      (let [result (deref child 15000 ::timeout)]
        (is (not= ::timeout result) "verify must drain both pipes before the timeout")
        (when (map? result)
          (is (= 0 (:exit result)))
          (is (Arrays/equals ^bytes (utf8 (str (apply str (repeat repetitions (str line "\n")))
                                               "1. noisy passed\nVerification passed\n"))
                             ^bytes (:out result))
              "stdout retains every line before the reports")
          (is (Arrays/equals ^bytes (utf8 (apply str (repeat repetitions (str warning "\n"))))
                             ^bytes (:err result))
              "stderr retains every line")))
      (finally (process/destroy-tree child)))))

(def ^:private readme-verify-entry
  ;; Keep this entry identical to the optional README example.
  '{verify
    {:doc "Check formatting, lint and run all tests"
     :requires ([hugoduncan.bb-task-lib.verify :as verify])
     :task (verify/run [{:name "formatting" :cmd ["bb" "cljfmt" "check"]}
                        {:name "lint" :cmd ["bb" "clj-kondo"]}
                        {:name "tests" :cmd ["bb" "test"]}])}})

(defn- consumer-config
  "Build a consumer with real tasks that record their starts independently."
  [library-root lint-exit]
  {:deps {'hugoduncan/bb-task-lib {:local/root library-root}}
   :tasks (merge
           readme-verify-entry
           {'cljfmt {:task '(do (spit "starts" "formatting\n" :append true)
                                (assert (= ["check"] *command-line-args*))
                                (println "Changed: src/a file.clj"))}
            'clj-kondo {:task `(do (spit "starts" "lint\n" :append true)
                                   (println "Lint detail")
                                   (binding [*out* *err*] (println "Lint warning"))
                                   (System/exit ~lint-exit))}
            'test {:task '(do (spit "starts" "tests\n" :append true)
                              (spit "test-start" "started\n" :append true))}})})

(deftest readme-consumer-test
  ;; The published entry works as a root command and stops CI on lint failure.
  (doseq [lint-exit [0 1]]
    (testing (str "lint exit " lint-exit)
      (let [library-root (str (fs/absolutize "."))
            dir (fs/create-temp-dir {:prefix "verify-consumer"})]
        (try
          (spit (str (fs/path dir "bb.edn")) (pr-str (consumer-config library-root lint-exit)))
          (let [child (process/process {:cmd ["bb" "verify"] :dir (str dir)
                                        :out :string :err :string})]
            (try
              (let [result (deref child 15000 ::timeout)
                    marker (fs/path dir "test-start")
                    starts (fs/path dir "starts")]
                (is (not= ::timeout result) "bb verify must finish before the timeout")
                (when (map? result)
                  (is (= lint-exit (:exit result)))
                  (is (= (str "Changed: src/a file.clj\n1. formatting passed\nLint detail\n"
                              (when (zero? lint-exit)
                                "2. lint passed\n3. tests passed\nVerification passed\n"))
                         (:out result)))
                  (is (= (str "Lint warning\n"
                              (when (pos? lint-exit)
                                "2. lint failed (exit 1)\n3. tests not run\n"))
                         (:err result)))
                  (is (= (str "formatting\nlint\n" (when (zero? lint-exit) "tests\n"))
                         (when (fs/exists? starts) (slurp (str starts)))))
                  (if (zero? lint-exit)
                    (is (= "started\n" (when (fs/exists? marker) (slurp (str marker)))))
                    (is (not (fs/exists? marker))))))
              (finally (process/destroy-tree child))))
          (finally (fs/delete-tree dir)))))))
