(ns hugoduncan.bb-task-lib.trailing-newline
  "Check and fix trailing newlines in text files.

  Usage: bb trailing-newline [--fix] [path ...]

  Paths default to src/ and test/ if none are given.")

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

(defn- append-newline [^bytes bs]
  (let [out (byte-array (inc (count bs)))]
    (System/arraycopy bs 0 out 0 (count bs))
    (aset-byte out (count bs) (int \newline))
    out))

(defn- trim-and-append [^bytes bs]
  (let [n     (count bs)
        start (loop [i n]
                (if (and (pos? i) (= \newline (char (aget bs (dec i)))))
                  (recur (dec i))
                  i))]
    (byte-array (concat (map byte (take start bs)) [(int \newline)]))))

(defn corrected-bytes
  "Return bytes with the trailing newline run normalised to exactly one:
  append a single newline when missing; strip the entire trailing run of
  newlines and append exactly one otherwise. Compliant, empty and binary
  inputs are returned unchanged. Idempotent by construction."
  [^bytes bs]
  (case (classify bs)
    :needs-append (append-newline bs)
    :needs-trim   (trim-and-append bs)
    bs))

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