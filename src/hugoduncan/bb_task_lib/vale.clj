(ns hugoduncan.bb-task-lib.vale
  "Route a Vale prose check."
  (:require [clojure.string :as str]
            [hugoduncan.bb-task-lib.default-paths :as default-paths]))

(defn- effective-paths
  "Resolve validated positional paths against the consumer's defaults."
  [{:keys [paths]} {:keys [default-paths] :or {default-paths ["."]}}]
  (default-paths/resolve-paths paths default-paths))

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
        (let [command (get opts :command ["vale"])
              child (start-process {:cmd (into command paths) :inherit true})]
          (:exit @child))))))
