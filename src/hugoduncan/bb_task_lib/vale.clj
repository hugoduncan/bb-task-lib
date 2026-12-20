(ns hugoduncan.bb-task-lib.vale
  "Select paths for a Vale prose check."
  (:require [hugoduncan.bb-task-lib.default-paths :as default-paths]))

(defn- effective-paths
  "Resolve validated positional paths against the consumer's defaults."
  [{:keys [paths]} {:keys [default-paths] :or {default-paths ["."]}}]
  (default-paths/resolve-paths paths default-paths))
