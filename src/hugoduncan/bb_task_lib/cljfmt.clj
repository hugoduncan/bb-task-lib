(ns hugoduncan.bb-task-lib.cljfmt
  "Check or fix Clojure formatting using the cljfmt command-line tool.

  Usage: bb cljfmt [check|fix] [options] [paths...]

  Subcommands (default: check):
    check   Report formatting errors; exits non-zero if any file differs (CI-safe)
    fix     Rewrite files in place to correct formatting errors

  By default runs on src/ and test/.  Positional path arguments override the
  defaults and format exactly those paths.

  Requires cljfmt to be installed and on PATH.
  Configuration is auto-discovered from .cljfmt.edn; use --config to override.

  Options:
    --parallel     Process files in parallel
    --config FILE  Path to cljfmt config file (default: auto-discovered .cljfmt.edn)

  Project configuration via bb.edn:
    Pass {:default-paths [\"src\" \"dev\" \"test\"]} to run to replace defaults."
  (:require [babashka.fs      :as fs]
            [babashka.process :as proc]
            [hugoduncan.bb-task-lib.default-paths :as default-paths]))

(def ^:private subcommands #{"check" "fix"})

(defn- parse-opts [args]
  (loop [args      args
         cmd       nil
         parallel? false
         config    nil
         paths     []]
    (if-let [arg (first args)]
      (cond
        (and (nil? cmd) (subcommands arg))
        (recur (next args) arg parallel? config paths)

        (= arg "--parallel")
        (recur (next args) cmd true config paths)

        (= arg "--config")
        (if-let [v (second args)]
          (recur (nnext args) cmd parallel? v paths)
          (throw (ex-info "--config requires an argument" {:args args})))

        :else
        (recur (next args) cmd parallel? config (conj paths arg)))
      {:cmd       (or cmd "check")
       :parallel? parallel?
       :config    config
       :paths     paths})))

(defn- effective-paths
  "Test seam: resolve paths from parsed opts and run opts."
  [parsed-opts {:keys [default-paths]}]
  (default-paths/resolve-paths (:paths parsed-opts)
                               (or default-paths ["src" "test"])))

(defn run
  ([] (run {}))
  ([{:keys [default-paths] :as _opts}]
   (let [{:keys [cmd parallel? config] :as parsed-opts}
         (parse-opts *command-line-args*)
         {:keys [paths no-paths?]}
         (effective-paths parsed-opts {:default-paths default-paths})]
     (when no-paths?
       (println "No paths to format.")
       (System/exit 0))
     (let [argv (cond-> ["cljfmt" cmd]
                  parallel? (conj "--parallel")
                  config    (conj "--config" config)
                  true      (into paths))]
       (System/exit (:exit (apply proc/shell {:continue true} argv)))))))
