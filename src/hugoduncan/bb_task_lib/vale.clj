(ns hugoduncan.bb-task-lib.vale
  "Route a Vale prose check."
  (:require [babashka.process :as process]
            [clojure.string :as str]
            [hugoduncan.bb-task-lib.default-paths :as default-paths]
            [hugoduncan.bb-task-lib.launch :as launch]))

(defn- effective-paths
  "Resolve validated positional paths against the consumer's defaults."
  [{:keys [paths]} {:keys [default-paths] :or {default-paths ["."]}}]
  (default-paths/resolve-paths paths default-paths))

(defn- run-check
  "Run the command on resolved paths and return its status."
  [command paths start-process]
  (launch/exit-status {:cmd (into command paths) :inherit true}
                      (str/join " " command)
                      start-process))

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
