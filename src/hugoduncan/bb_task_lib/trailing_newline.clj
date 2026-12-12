(ns hugoduncan.bb-task-lib.trailing-newline
  "Check and fix trailing newlines in text files.

  Usage: bb trailing-newline [--fix] [path ...]

  Paths default to src/ and test/ if none are given."
  (:require [babashka.fs :as fs]))

(defn- nul-in-first-window? [^bytes bs]
  (let [n (min (count bs) 8192)]
    (loop [i 0]
      (cond
        (= i n) false
        (zero? (aget bs i)) true
        :else   (recur (inc i))))))

(defn classify
  "Classify file bytes. Returns one of the keywords :empty, :binary,
  :needs-append, :needs-trim or :ok, with these rules in order: empty; NUL
  byte in the first 8192 bytes (git's heuristic); last byte not a newline;
  trailing run of newlines longer than one."
  [^bytes bs]
  (let [n (count bs)]
    (cond
      (zero? n) :empty
      (nul-in-first-window? bs) :binary
      (not= (char (aget bs (dec n))) \newline) :needs-append
      (< n 2) :ok                     ; a lone "\n" is fine
      (= (char (aget bs (- n 2))) \newline) :needs-trim
      :else :ok)))

(defn- new-with-trailing-newline
  "Copy the first n bytes of bs followed by a single newline."
  [^bytes bs n]
  (let [out (byte-array (inc n))]
    (System/arraycopy bs 0 out 0 n)
    (aset-byte out n (int \newline))
    out))

(defn corrected-bytes
  "Return bytes with the trailing newline run normalised to exactly one:
  append a single newline when missing; strip the entire trailing run of
  newlines and append exactly one otherwise. Compliant, empty and binary
  inputs are returned unchanged. Idempotent by construction."
  [^bytes bs status]
  (let [n     (count bs)
        start (if (= :needs-trim status)
                (loop [i n]
                  (if (and (pos? i) (= \newline (char (aget bs (dec i)))))
                    (recur (dec i))
                    i))
                n)]
    (case status
      :needs-append (new-with-trailing-newline bs n)
      :needs-trim   (new-with-trailing-newline bs start)
      bs)))

(defn- parse-opts [args]
  (loop [args  args
         fix?  false
         paths []]
    (if-let [arg (first args)]
      (cond
        (= arg "--fix") (recur (next args) true paths)
        :else           (recur (next args) fix? (conj paths arg)))
      (let [explicit (vec (distinct paths))]
        {:fix       fix?
         :paths     (if (seq explicit) explicit ["src" "test"])
         :defaults? (empty? explicit)}))))

;;; ---------------------------------------------------------------------------
;;; I/O layer (Step 2.1): walker mechanics, read/classify/act, factored seam
;;; ---------------------------------------------------------------------------

(defn- read-file-bytes
  "Read entire file as raw bytes (DS14: slurp mangles NUL on some bb builds)."
  [f]
  (fs/read-all-bytes f))

(defn- write-file-bytes
  "Write corrected bytes back to the file."
  [f ^bytes bs]
  (fs/write-bytes f bs))

(defn- interesting?
  "True when a classification status warrants an outcome entry (DS9c):
  only :needs-append and :needs-trim appear; :ok/:empty/:binary do not."
  [status]
  (#{:needs-append :needs-trim} status))

(defn- process-file!
  "Read, classify, and optionally fix one file. Returns an outcome entry map
  or nil when the file is uninteresting (DS9c). Read failures propagate with
  nil status; write failures keep the pre-repair status per DS10."
  [f fix?]
  (let [path   (str f)
        bytes  (read-file-bytes f)
        status (classify bytes)]
    (when (interesting? status)
      (when fix?
        (try
          (write-file-bytes f (corrected-bytes bytes status))
          (catch Exception e
            ;; DS10: failed write keeps pre-repair status with :error? true
            (throw (ex-info (ex-message e) {:path path :status status})))))
      {:path path :status status :error? false :message nil})))

(defn- walk-one-path!
  "Walk a single path argument, collecting outcome entries into outcomes atom.
  Returns the walker's own error entry if the walk itself fails (DS19 outer catch)."
  [path-arg outcomes fix?]
  (if-not (fs/exists? path-arg)
    ;; Explicit path missing → D7 error outcome with fixed message (DS24)
    (vswap! outcomes conj {:path path-arg :status nil :error? true
                           :message "no such file or directory"})
    (try
      (fs/walk-file-tree path-arg
                         {:follow-links true
                          :visit-file (fn [f _attrs]
                                        (when (fs/regular-file? f)
                                          (let [file-path (str f)]
                                            (try
                                              (when-let [outcome (process-file! f fix?)]
                                                (vswap! outcomes conj outcome))
                                              (catch Exception e
                                                ;; DS10: preserve pre-repair status from write failures
                                                (let [status (get (ex-data e) :status)
                                                      path   (or (:path (ex-data e)) file-path)]
                                                  (vswap! outcomes conj
                                                          {:path path :status status :error? true
                                                           :message (ex-message e)}))))))
                                        :continue)})
      (catch Exception e
        ;; Walker-internal failure only (DS19 outer catch)
        (vswap! outcomes conj {:path path-arg :status nil :error? true
                               :message (ex-message e)})))))

(defn check-files
  "Factored seam: walk paths, classify files, optionally fix, return outcome
  data. Returns {:outcomes [...] :no-paths? bool}. Outcomes are sorted by :path
  (DS23) and contain only interesting entries (DS9c): offending/repaired files
  and I/O-error entries."
  [{:keys [fix paths defaults?] :as _opts}]
  ;; Filter default paths with fs/exists?; explicit paths are never filtered (DS13)
  (let [effective-paths (if defaults?
                          (filterv #(fs/exists? %) paths)
                          paths)
        no-paths?       (and defaults? (empty? effective-paths))]
    (if no-paths?
      {:outcomes [] :no-paths? true}
      (let [outcomes (volatile! [])]
        (doseq [path-arg effective-paths]
          (walk-one-path! path-arg outcomes fix))
        {:outcomes (sort-by :path @outcomes)
         :no-paths? false}))))

(defn- report-outcome!
  "Report a single outcome to stderr per DS4/DS10 formats."
  [{:keys [path status error? message]}]
  (binding [*out* *err*]
    (cond
      error?     (println "trailing-newline: I/O error" path message)
      (= :needs-append status)
      (println "trailing-newline: missing final newline" path)
      (= :needs-trim status)
      (println "trailing-newline: surplus trailing newlines" path))))

(defn should-fail?
  "Exit predicate (DS6): true when the process must signal failure — in check
  mode when any outcome exists (all are offenders per DS9c), in fix mode only
  on I/O errors (:error?), since successful repairs exit 0 (D5/C9)."
  [outcomes fix?]
  (boolean (if fix?
             (some :error? outcomes)
             (seq outcomes))))

(defn run
  "Entry point for bb task. Parses args, checks/fixes files, reports results,
  and exits via should-fail?. Check mode: exits 1 if any offending files.
  Fix mode: exits non-zero only on I/O errors (D5/C9: successful repairs exit 0)."
  []
  (let [opts   (parse-opts *command-line-args*)
        result (check-files opts)]
    (if (:no-paths? result)
      (do
        (println "No paths to check.")
        (System/exit 0))
      (let [outcomes (:outcomes result)
            fix?     (:fix opts)]
        ;; Report each outcome (DS22 order: report then exit)
        (run! report-outcome! outcomes)
        (System/exit (if (should-fail? outcomes fix?) 1 0))))))
