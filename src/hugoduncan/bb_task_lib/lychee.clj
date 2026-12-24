(ns hugoduncan.bb-task-lib.lychee
  "Check the links in documents with lychee."
  (:require [babashka.process :as process]
            [clojure.string :as str]
            [hugoduncan.bb-task-lib.default-paths :as default-paths]))

(def ^:private built-in-options ["--offline" "--include-fragments"])

(def ^:private built-in-paths ["."])

(defn- selected-paths
  "Resolve validated command-line paths against the project's defaults."
  [args {:keys [default-paths] :or {default-paths built-in-paths}}]
  (default-paths/resolve-paths args default-paths))

(defn- start-request
  "Return the process request that runs lychee on the selected paths."
  [paths {:keys [default-options] :or {default-options built-in-options}}]
  {:cmd (-> ["lychee"]
            (into default-options)
            (into paths))
   :inherit true})

(defn- start-lychee
  "Start the request, keeping launch exceptions separate from child results."
  [start-process request]
  (try
    {:child (start-process request)}
    (catch Exception error
      {:launch-error error})))

(defn- run-check
  "Run the request and return its status, reporting only a failed start."
  [request start-process]
  (let [{:keys [child launch-error]} (start-lychee start-process request)]
    (if launch-error
      (binding [*out* *err*]
        (println (str "Could not run lychee: " (ex-message launch-error)))
        1)
      (:exit @child))))

(defn- run-task
  "Check the paths in the arguments, or the default paths.

   Returns the exit status of the task."
  [args opts start-process]
  (if-let [invalid (some #(when (str/starts-with? % "-") %) args)]
    (binding [*out* *err*]
      (println (str "Invalid argument: " invalid))
      2)
    (let [{:keys [paths no-paths?]} (selected-paths args opts)]
      (if no-paths?
        (do (println "No paths to check.")
            0)
        (run-check (start-request paths opts) start-process)))))

(defn run
  "Check links with lychee and exit with its status.

   The command line accepts only paths, which replace the default paths.

   Opts:
     :default-options  lychee's options, one string for each argument.
                       Replaces all the built-in options, which are
                       [\"--offline\" \"--include-fragments\"].
     :default-paths    The paths to check without command-line paths,
                       [\".\"] if absent. Each is a literal file or
                       directory, not a glob. Those that do not exist
                       are dropped."
  ([] (run {}))
  ([opts]
   (System/exit (run-task *command-line-args* opts process/process))))
