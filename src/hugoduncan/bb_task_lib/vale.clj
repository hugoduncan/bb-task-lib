(ns hugoduncan.bb-task-lib.vale
  "Route a Vale prose check."
  (:require [babashka.process :as process]
            [clojure.string :as str]
            [hugoduncan.bb-task-lib.default-paths :as default-paths]))

(defn- effective-paths
  "Resolve validated positional paths against the consumer's defaults."
  [{:keys [paths]} {:keys [default-paths] :or {default-paths ["."]}}]
  (default-paths/resolve-paths paths default-paths))

(defn- start-check
  "Start the command, keeping launch exceptions separate from child results."
  [start-process request]
  (try
    {:child (start-process request)}
    (catch Exception error
      {:launch-error error})))

(defn- run-check
  "Run the command on resolved paths and report only launch failures."
  [command paths start-process]
  (let [request {:cmd (into command paths) :inherit true}
        {:keys [child launch-error]} (start-check start-process request)]
    (if launch-error
      (binding [*out* *err*]
        (println (str "Could not run " (str/join " " command) ": "
                      (ex-message launch-error)))
        1)
      (:exit @child))))

(defn- run-task
  "Validate arguments and return the status of the prose check."
  [args opts start-process]
  (if-let [invalid (some #(when (str/starts-with? % "-") %) args)]
    (binding [*out* *err*]
      (println (str "Invalid argument: " invalid))
      2)
    (let [{:keys [paths no-paths?]} (effective-paths {:paths args} opts)]
      (if no-paths?
        (do (println "No paths to check.")
            0)
        (run-check (get opts :command ["vale"]) paths start-process)))))

(defn run
  "Check prose and exit with the check's status.

   Use :default-paths to replace the current directory default and
   :command to replace the default Vale command."
  ([] (run {}))
  ([opts]
   (System/exit (run-task *command-line-args* opts process/process))))
