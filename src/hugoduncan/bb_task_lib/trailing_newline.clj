(ns hugoduncan.bb-task-lib.trailing-newline
  "Check and fix trailing newlines in text files.

  Usage: bb trailing-newline [--fix] [path ...]

  Paths default to src/ and test/ if none are given.

  Project configuration via bb.edn:
    Pass {:default-paths [\"src\" \"dev\" \"test\"]} to run to replace defaults."
  (:require [babashka.fs :as fs]
            [hugoduncan.bb-task-lib.default-paths :as default-paths]))

(def ^:private binary-probe-size 8192)

(defn- nul-in-first-window? [^bytes bs]
  (let [n (min (count bs) binary-probe-size)]
    (loop [i 0]
      (cond
        (= i n) false
        (zero? (aget bs i)) true
        :else   (recur (inc i))))))

(defn classify
  "Classify file bytes. Returns one of the keywords :empty, :binary,
  :needs-append, :needs-trim or :ok, with these rules in order: empty; NUL
  byte within the first 8 KiB (git's heuristic); last byte not a newline;
  trailing run of newlines longer than one."
  [^bytes bs]
  (let [n (count bs)]
    (cond
      (zero? n) :empty
      (nul-in-first-window? bs) :binary
      ;; Compare raw byte values: bytes are signed, so (char (aget ...))
      ;; throws on trailing bytes >= 0x80
      (not= (byte \newline) (aget bs (dec n))) :needs-append
      (< n 2) :ok                     ; a lone "\n" is fine
      (= (byte \newline) (aget bs (- n 2))) :needs-trim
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
  inputs are returned unchanged. Idempotent by construction. `status` must
  be the result of `classify` on those same bytes."
  [^bytes bs status]
  (let [n     (count bs)
        start (if (= :needs-trim status)
                (loop [i n]
                  ;; raw byte comparison: signed bytes must not go via char
                  (if (and (pos? i) (= (byte \newline) (aget bs (dec i))))
                    (recur (dec i))
                    i))
                n)]
    (if (#{:needs-append :needs-trim} status)
      ;; both branches append exactly one trailing newline; only the copy
      ;; start differs (trim strips the whole trailing run first)
      (new-with-trailing-newline bs (if (= :needs-trim status) start n))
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
        {:fix   fix?
         :paths explicit}))))

;;; ---------------------------------------------------------------------------
;;; I/O layer: walker mechanics, read/classify/act, factored seam
;;; ---------------------------------------------------------------------------

(defn- read-file-bytes
  "Read entire file as raw bytes (slurp would mangle NUL bytes on some builds)."
  [f]
  (fs/read-all-bytes f))

(defn- write-file-bytes
  "Write corrected bytes back to the file."
  [f ^bytes bs]
  (fs/write-bytes f bs))

(defn- interesting?
  "True when a classification status warrants an outcome entry:
  only :needs-append and :needs-trim appear; :ok/:empty/:binary do not."
  [status]
  (#{:needs-append :needs-trim} status))

(defn- process-file!
  "Read, classify, and optionally fix one file. Returns an outcome entry map
  or nil when the file is uninteresting. Read failures propagate; a failed
  write returns an error outcome keeping the pre-repair status."
  [f fix?]
  (let [path   (str f)
        bytes  (read-file-bytes f)
        status (classify bytes)]
    (when (interesting? status)
      (if fix?
        (try
          (write-file-bytes f (corrected-bytes bytes status))
          {:path path :status status :error? false :message nil}
          (catch Exception e
            ;; failed write keeps pre-repair status with :error? true
            {:path path :status status :error? true
             :message (ex-message e)}))
        {:path path :status status :error? false :message nil}))))

(defn- canonical-key
  "Canonicalised dedup key for a path, as a string. Falls back to lexical
  normalisation on the rare failure (POSIX canonicalize practically never
  throws; the fallback is defensive coding)."
  [p]
  (try (str (fs/canonicalize p))
       (catch Exception _ (str (fs/normalize p)))))

(defn- visit-file!
  "Process one regular file: skip if already seen (by canonical key), else
  classify/fix and conj any outcome."
  [f outcomes seen-files fix?]
  (let [file-path (str f)
        key       (canonical-key file-path)]
    (when-not (contains? @seen-files key)
      (vswap! seen-files conj key)
      (try
        (when-let [outcome (process-file! f fix?)]
          (vswap! outcomes conj outcome))
        (catch Exception e
          ;; process-file! owns write errors; this catch owns discovery/read
          ;; (and unexpected classify) errors for one file
          (vswap! outcomes conj {:path file-path :status nil :error? true
                                 :message (ex-message e)}))))))

(defn- walk-one-path!
  "Walk a single path argument, conjing outcome entries onto the outcomes
  atom. Files already recorded in seen-files (by canonical key) are skipped,
  so overlapping arguments read each file at most once. Returns nil."
  [path-arg outcomes seen-files fix?]
  (let [path-str (str path-arg)]
    (if-not (fs/exists? path-arg)
      ;; Explicit path missing → one error outcome with a fixed message
      (vswap! outcomes conj {:path path-str :status nil :error? true
                             :message "no such file or directory"})
      (try
        (fs/walk-file-tree path-arg
                           {:follow-links true
                            :visit-file (fn [f _attrs]
                                          (when (fs/regular-file? f)
                                            (visit-file! f outcomes seen-files fix?))
                                          :continue)})
        (catch Exception e
          ;; walker-internal failure only (outer catch)
          (vswap! outcomes conj {:path path-str :status nil :error? true
                                 :message (ex-message e)}))))))

(defn- effective-paths
  "Test seam: resolve paths from parsed opts and run opts."
  [parsed-opts {:keys [default-paths]}]
  (default-paths/resolve-paths (:paths parsed-opts)
                               (or default-paths ["src" "test"])))

(defn check-files
  "Factored seam: walk paths, classify files, optionally fix, return outcome
  data. Returns {:outcomes [...] :no-paths? bool}. Outcomes are sorted by :path
  and contain only interesting entries: offending/repaired files
  and I/O-error entries. Overlapping path arguments (e.g. `src` plus
  `src/foo.clj`) read each file at most once: files are tracked by canonical
  form as they are visited."
  [{:keys [fix paths no-paths?] :as _opts}]
  ;; Canonical-form dedup: keep the first spelling of each path
  ;; (canonical-key's normalise fallback rarely fails).
  (let [effective-paths (loop [[p & more] paths kept #{} acc []]
                          (if p
                            (let [k (canonical-key p)]
                              (recur more (conj kept k)
                                     (if (contains? kept k) acc (conj acc p))))
                            (vec acc)))]
    (if no-paths?
      {:outcomes [] :no-paths? true}
      (let [outcomes   (volatile! [])
            seen-files (volatile! #{})]
        (doseq [path-arg effective-paths]
          (walk-one-path! path-arg outcomes seen-files fix))
        {:outcomes (sort-by :path @outcomes)
         :no-paths? false}))))

(defn- report-outcome!
  "Report a single outcome to stderr."
  [{:keys [path status error? message]}]
  (binding [*out* *err*]
    (cond
      error?     (println "trailing-newline: I/O error" path message)
      (= :needs-append status)
      (println "trailing-newline: missing final newline" path)
      (= :needs-trim status)
      (println "trailing-newline: surplus trailing newlines" path))))

(defn should-fail?
  "Exit predicate: true when the process must signal failure — in check
  mode when any outcome exists (all are offenders), in fix mode only
  on I/O errors (:error?), since successful repairs exit 0."
  [outcomes fix?]
  (boolean (if fix?
             (some :error? outcomes)
             (seq outcomes))))

(defn run
  "Entry point for bb task. Parses args, checks/fixes files, reports results,
  and exits via should-fail?. Check mode: exits 1 if any offending files.
  Fix mode: exits non-zero only on I/O errors; successful repairs exit 0."
  ([] (run {}))
  ([{:keys [default-paths] :as _opts}]
   (let [opts     (parse-opts *command-line-args*)
         resolved (effective-paths opts {:default-paths default-paths})
         result   (check-files (assoc opts
                                      :paths (:paths resolved)
                                      :no-paths? (:no-paths? resolved)))]
     (if (:no-paths? result)
       (do
         (println "No paths to check.")
         (System/exit 0))
       (let [outcomes (:outcomes result)
             fix?     (:fix opts)]
         ;; Report each outcome, then exit
         (run! report-outcome! outcomes)
         (System/exit (if (should-fail? outcomes fix?) 1 0)))))))
