(ns hugoduncan.bb-task-lib.verify
  "Run a project's named checks in order, stopping at the first failure."
  (:require [babashka.process :as process]
            [clojure.string :as str]
            [hugoduncan.bb-task-lib.launch :as launch])
  (:import [java.io OutputStream StringWriter]))

(defn- single-line? [value]
  (and (string? value) (not (re-find #"[\r\n]" value))))

(defn- invalid-field [check]
  (if-not (map? check)
    "expected a check map"
    (let [{:keys [name cmd progress-line]} check]
      (cond
        (not (and (single-line? name) (not (str/blank? name)))) "invalid :name"
        (not (and (vector? cmd)
                  (seq cmd)
                  (every? #(and (string? %) (not (str/includes? % "\u0000"))) cmd)
                  (not (empty? (first cmd))))) "invalid :cmd"
        (and (contains? check :progress-line)
             (not (and (single-line? progress-line) (seq progress-line))))
        "invalid :progress-line"
        :else (when-let [extra (seq (remove #{:name :cmd :progress-line} (keys check)))]
                (str "unexpected keys " (pr-str (vec extra))))))))

(defn- invalid-check [checks]
  (if (empty? checks)
    "Expected a nonempty sequential collection of checks"
    (some (fn [[index check]]
            (when-let [problem (invalid-field check)]
              (str "Check " (inc index) ": " problem)))
          (map-indexed vector checks))))

(defn- write-text [^OutputStream stream line]
  (let [bytes (.getBytes line "UTF-8")]
    (.write stream bytes 0 (alength bytes))
    (.flush stream)))

(defn- report [stream line]
  (write-text stream (str line "\n")))

(defn- line-end [^bytes capture start length]
  (loop [index start]
    (if (or (= index length) (= 10 (aget capture index)))
      index
      (recur (inc index)))))

(defn- matches-line? [^bytes capture start end ^bytes pattern]
  (and (= (- end start) (alength pattern))
       (loop [index 0]
         (or (= index (alength pattern))
             (and (= (aget capture (+ start index)) (aget pattern index))
                  (recur (inc index)))))))

(defn- write-run [^OutputStream stream ^bytes pattern progress-line repetitions]
  (cond
    (= 1 repetitions) (do (.write stream pattern 0 (alength pattern))
                          (.write stream 10))
    (> repetitions 1) (report stream (str progress-line " (x" repetitions ")"))))

(defn- replay-progress [^OutputStream stream ^bytes capture length progress-line]
  (let [pattern (.getBytes progress-line "UTF-8")]
    ;; Only the current run is pending; other lines go straight to their stream.
    (loop [start 0, repetitions 0]
      (if (= start length)
        (write-run stream pattern progress-line repetitions)
        (let [end (line-end capture start length)]
          (if (and (< end length) (matches-line? capture start end pattern))
            (recur (inc end) (inc repetitions))
            (let [next-start (min length (inc end))]
              (write-run stream pattern progress-line repetitions)
              (.write stream capture start (- next-start start))
              (recur next-start 0))))))))

(defn- replay [^OutputStream stream ^bytes capture progress-line]
  (let [length (alength capture)]
    (when (pos? length)
      (if progress-line
        (replay-progress stream capture length progress-line)
        (.write stream capture 0 length))
      ;; Condensation never changes whether the capture ends in LF.
      (when (not= 10 (aget capture (dec length)))
        (.write stream 10))
      (.flush stream))))

(defn- label [index check]
  (str (inc index) ". " (:name check)))

(defn- check-status [{:keys [cmd] :as check} index start-process out err]
  (let [request {:cmd cmd :in :inherit :out :bytes :err :bytes}
        diagnostic (StringWriter.)
        completed (binding [*err* diagnostic]
                    (launch/result request (first cmd) start-process))
        occurrence (label index check)]
    (if completed
      (let [status (:exit completed)
            progress-line (when (zero? status) (:progress-line check))]
        (replay out (:out completed) progress-line)
        (replay err (:err completed) progress-line)
        (if (zero? status)
          (report out (str occurrence " passed"))
          (report err (str occurrence " failed (exit " status ")")))
        status)
      (do
        (write-text err (str diagnostic))
        (report err (str occurrence " unable to start"))
        1))))

(defn- run-task [entries start-process out err]
  (let [checks (when (sequential? entries)
                 (mapv #(if (map? %) (into {} %) %) entries))]
    (if-let [problem (invalid-check checks)]
      (do (report err problem) 2)
      (loop [index 0]
        (if (= index (count checks))
          (do (report out "Verification passed") 0)
          (let [status (check-status (checks index) index start-process out err)]
            (if (zero? status)
              (recur (inc index))
              (do
                (doseq [remaining (range (inc index) (count checks))]
                  (report err (str (label remaining (checks remaining)) " not run")))
                status))))))))

(defn run
  "Run the supplied named command vectors and exit with the verification status."
  [checks]
  (System/exit (run-task checks process/process System/out System/err)))
