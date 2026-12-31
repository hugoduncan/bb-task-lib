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

(defn- matches? [actual & parts]
  (boolean (re-matches (re-pattern (apply str parts)) actual)))

(defn- occurrence [number name outcome]
  (str "(?i:" #"[\p{Ps} ]*" number #"[\p{P} ]+" name #"[\p{P} ]+" outcome #"[\p{P} ]*\n" ")"))

(defn- passed [number name]
  (occurrence number name "(?:passed|ok|succeeded)"))

(def overall #"(?i:(?:verification|all checks)[\p{P} ]+(?:passed|ok|succeeded)[\p{P} ]*\n)")

(defn- lint-failed [status]
  (occurrence 2 "lint" (str #"failed[\p{P} ]+(?:exit|status)[ :()=\[\]]+" status)))

(defn- skipped [number name]
  (occurrence number name "(?:not[- ]run|skipped)"))

(defn- counted [line n]
  (let [line (java.util.regex.Pattern/quote line)
        count-text (str #"[ (){}\[\]:,]*(?:[x×]|count|repeated)?[ :]*" n
                        #" *(?:times|[x×])?[ (){}\[\]:,]*")]
    (str "(?:" line count-text "|" count-text line ")\n")))

(deftest preflight-test
  ;; An invalid tail prevents even the first external side effect.
  (doseq [entries [[] #{(first checks)}]]
    (let [{:keys [err] :as result} (fixture entries [])]
      (is (= {:status 2 :out "" :events []} (dissoc result :err)))
      (is (re-matches #"(?i)(?=.*non[- ]?empty)(?=.*sequential).*\n" err))))
  (let [a {:name "A" :cmd ["a"]}
        b (sorted-map :name "B" :cmd ["b"])]
    (is (= 0 (:status (fixture [a b] (repeat (constantly (completed 0 "" "")))))))
    (doseq [[invalid field]
            [[(sorted-map "name" "B" "cmd" ["b"]) "name"]
             [[] "map"]
             [(assoc (first checks) :name " ") "name"]
             [(assoc (first checks) :name "a\nb") "name"]
             [(assoc (first checks) :cmd '("format")) "cmd"]
             [(assoc (first checks) :cmd []) "cmd"]
             [(assoc (first checks) :cmd ["" "ok"]) "cmd"]
             [(assoc (first checks) :cmd ["format" 1]) "cmd"]
             [(assoc (first checks) :cmd ["format" "a\u0000b"]) "cmd"]
             [(assoc (first checks) :progress-line "") "progress-line"]
             [(assoc (first checks) :progress-line "a\rb") "progress-line"]
             [(assoc (first checks) :progress-line nil) "progress-line"]
             [(assoc (first checks) :typo true) "typo"]]]
      (testing (pr-str invalid)
        (let [{:keys [err] :as result} (fixture [a invalid] [])]
          (is (= {:status 2 :out "" :events []} (dissoc result :err)))
          (is (matches? err #"(?i)(?=.*\b2\b)" "(?=.*\\b" field "\\b)"
                        (if (= field "typo") #".*(?:unexpected|unknown|extra).*\n"
                            #".*(?:expected|invalid|required|must|missing).*\n"))))))))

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
        first-pass (get-in events [2 2])
        second-pass (get-in events [4 2])]
    (is (= ["formatting" "lint" "formatting"] @realised))
    (is (= [[:start (request ["format" ""]) "" ""] [:wait]
            [:start (request ["lint" "a b"]) first-pass "notice\n"] [:wait]
            [:start (request ["format" ""]) second-pass "notice\n"] [:wait]]
           events))
    (is (= 0 status))
    (is (matches? first-pass "formatted\n" (passed 1 "formatting")))
    (is (matches? second-pass (java.util.regex.Pattern/quote first-pass) (passed 2 "lint")))
    (is (matches? out (java.util.regex.Pattern/quote second-pass) "again\n" (passed 3 "formatting") overall))
    (is (= "notice\npartial\n" err))))

(deftest failure-stops-test
  ;; Only a failed start gets a launch diagnostic; the suffix never starts.
  (doseq [[response expected-status tool-out expected-error]
          [[(constantly (completed 1 "lint detail\n" "lint warning"))
            1 "lint detail\n" (str "lint warning\n" (lint-failed 1))]
           [(IOException. "not found")
            1 "" (str "Could not run lint-tool: not found\n"
                      (occurrence 2 "lint" "(?:unable[- ]to[- ]start|could[- ]not[- ]start)"))]
           [(constantly (completed 127 "wrapper detail\n" "tool missing\n"))
            127 "wrapper detail\n" (str "tool missing\n" (lint-failed 127))]]]
    (testing expected-error
      (let [tool (if (instance? IOException response) "lint-tool" "lint")
            entries (assoc-in checks [1 :cmd 0] tool)
            {:keys [status out err events]}
            (fixture entries [(constantly (completed 0 "" "")) response])]
        (is (= expected-status status))
        (is (matches? out (passed 1 "formatting") tool-out))
        (is (matches? err expected-error (skipped 3 "tests") (skipped 4 "links")))
        (is (= [["format" ""] [tool "a b"]]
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
            summary (str (counted line before) warning (counted line after))
            path "Changed: src/a file.clj\n"
            exact-path (java.util.regex.Pattern/quote path)
            [tool-out tool-err] (if progress-on-stdout? [progress path] [path progress])
            [expected-out expected-err] (if progress-on-stdout? [summary exact-path] [exact-path summary])
            entries [(assoc (first checks) :progress-line line)]
            {:keys [status out err]}
            (fixture entries [(constantly (completed 0 tool-out tool-err))])]
        (is (= 0 status))
        (is (matches? out expected-out (passed 1 "formatting") overall))
        (is (matches? err expected-err))))))

(defn- utf8 [s]
  (.getBytes s "UTF-8"))

(deftest opaque-progress-output-test
  ;; Only complete exact LF runs on success may change, even with invalid UTF-8.
  (let [prefix (vec (concat (utf8 "work\nwork \nwork\r\n") [-1 0 -128 10]))
        raw (byte-array (concat prefix (utf8 "work\nwork\nwork")))
        ;; Locate the exact child bytes before decoding either report fragment.
        reports (fn [^ByteArrayOutputStream stream child]
                  (let [bytes (.toByteArray stream)
                        offset (.indexOf (.toString stream "ISO-8859-1")
                                         (String. child "ISO-8859-1"))
                        end (+ offset (alength child))]
                    (when-not (neg? offset)
                      [(String. bytes 0 offset "UTF-8")
                       (String. bytes end (- (alength bytes) end) "UTF-8")])))
        condensed (str (counted "work" 2) "work")]
    (doseq [[status declaration child expected]
            [[0 {:progress-line "work"} (byte-array prefix) condensed]
             [0 {} raw ""]
             [1 {:progress-line "work"} raw ""]]]
      (testing (str "exit " status ", declaration " (pr-str declaration))
        (let [out (ByteArrayOutputStream.)
              err (ByteArrayOutputStream.)
              lint (merge (second checks) declaration)
              entries (if (zero? status) [lint] [(first checks) lint (checks 2)])
              start (fn [{:keys [cmd]}]
                      (delay (case (first cmd)
                               "format" (completed 0 "" "")
                               "lint" {:exit status :out raw :err raw})))
              pass? (zero? status)]
          (is (= status (@#'verify/run-task entries start out err)))
          (let [[before-out after-out] (reports out child)
                [before-err after-err] (reports err child)]
            (is (and before-out
                     (matches? before-out (when-not pass? (passed 1 "formatting")))
                     (matches? after-out expected "\n" (when pass? (str (passed 1 "lint") overall))))
                "stdout bytes and report")
            (is (and (= "" before-err)
                     (matches? after-err expected "\n"
                               (when-not pass? (str (lint-failed 1) (skipped 3 "tests")))))
                "stderr bytes and report")))))))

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
          (let [output (String. ^bytes (:out result) "ISO-8859-1")
                expected (apply str (repeat repetitions (str line "\n")))]
            (is (and (.startsWith output expected)
                     (matches? (subs output (count expected)) (passed 1 "noisy") overall))
                "stdout retains every line before the reports"))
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
                  (is (matches? (:out result) #"Changed: src/a file\.clj\n"
                                (passed 1 "formatting") "Lint detail\n"
                                (when (zero? lint-exit)
                                  (str (passed 2 "lint") (passed 3 "tests") overall))))
                  (is (matches? (:err result) "Lint warning\n"
                                (when (pos? lint-exit)
                                  (str (lint-failed 1) (skipped 3 "tests")))))
                  (is (= (str "formatting\nlint\n" (when (zero? lint-exit) "tests\n"))
                         (when (fs/exists? starts) (slurp (str starts)))))
                  (if (zero? lint-exit)
                    (is (= "started\n" (when (fs/exists? marker) (slurp (str marker)))))
                    (is (not (fs/exists? marker))))))
              (finally (process/destroy-tree child))))
          (finally (fs/delete-tree dir)))))))
