(ns hugoduncan.bb-task-lib.verify-test
  (:require [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.verify :as verify])
  (:import [java.io ByteArrayOutputStream IOException]))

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
