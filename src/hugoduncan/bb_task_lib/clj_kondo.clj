(ns hugoduncan.bb-task-lib.clj-kondo
  "Lint Clojure source files using the clj-kondo command-line tool.

  Usage: bb clj-kondo [options] [paths...]

  By default lints src/ and test/.  Positional path arguments override the
  defaults and lint exactly those paths.

  Always passes --repro so home-directory configuration is ignored.
  Requires clj-kondo to be installed and on the PATH.

  Lint options:
    --parallel         Lint sources in parallel
    --fail-level LEVEL Minimum severity for non-zero exit: warning|error

  Init mode (copies exported configs from deps, does not lint project sources):
    --copy-configs     Copy configs from classpath dependencies
    --classpath CP     Classpath for --copy-configs (default: clojure -Spath)

  Project configuration via bb.edn:
    Pass {:default-paths [\"src\" \"dev\" \"test\"]} to run to replace defaults."
  (:require [babashka.fs      :as fs]
            [babashka.process :as proc]
            [clojure.string   :as str]
            [hugoduncan.bb-task-lib.default-paths :as default-paths]))

(defn- parse-opts [args]
  (loop [args          args
         parallel?     false
         fail-level    nil
         copy-configs? false
         classpath     nil
         paths         []]
    (if-let [arg (first args)]
      (cond
        (= arg "--parallel")
        (recur (next args) true fail-level copy-configs? classpath paths)

        (= arg "--fail-level")
        (if-let [v (second args)]
          (recur (nnext args) parallel? v copy-configs? classpath paths)
          (throw (ex-info "--fail-level requires an argument" {:args args})))

        (= arg "--copy-configs")
        (recur (next args) parallel? fail-level true classpath paths)

        (= arg "--classpath")
        (if-let [v (second args)]
          (recur (nnext args) parallel? fail-level copy-configs? v paths)
          (throw (ex-info "--classpath requires an argument" {:args args})))

        :else
        (recur (next args) parallel? fail-level copy-configs? classpath (conj paths arg)))
      {:parallel?     parallel?
       :fail-level    fail-level
       :copy-configs? copy-configs?
       :classpath     classpath
       :paths         paths})))

(defn- derive-classpath []
  (let [{:keys [exit out err]} (proc/sh "clojure" "-Spath")]
    (when-not (zero? exit)
      (throw (ex-info "Failed to derive classpath via clojure -Spath" {:err err})))
    (str/trim out)))

(defn- effective-paths
  "Test seam: resolve paths from parsed opts and run opts."
  [parsed-opts {:keys [default-paths]}]
  (default-paths/resolve-paths (:paths parsed-opts)
                               (or default-paths ["src" "test"])))

(defn run
  ([] (run {}))
  ([{:keys [default-paths] :as _opts}]
   (let [{:keys [parallel? fail-level copy-configs? classpath] :as parsed-opts}
         (parse-opts *command-line-args*)]
     (if copy-configs?
       (let [cp   (or classpath (derive-classpath))
             argv ["clj-kondo" "--repro"
                   "--copy-configs" "--dependencies" "--skip-lint"
                   "--lint" cp]]
         (System/exit (:exit (apply proc/shell {:continue true} argv))))
       (let [{:keys [paths no-paths?]}
             (effective-paths parsed-opts {:default-paths default-paths})]
         (when no-paths?
           (println "No paths to lint.")
           (System/exit 0))
         (let [argv (cond-> (into ["clj-kondo" "--repro" "--lint"] paths)
                      parallel?  (conj "--parallel")
                      fail-level (conj "--fail-level" fail-level))]
           (System/exit (:exit (apply proc/shell {:continue true} argv)))))))))
