(ns hugoduncan.bb-task-lib.default-paths
  "Resolve effective paths from explicit (positional) paths and default paths.

  This is the single owner of the path-resolution convention: explicit paths
  take priority when present, otherwise defaults are filtered by existence."
  (:require [babashka.fs :as fs]))

(defn resolve-paths
  "Resolve effective paths. Explicit paths, when present, are returned
  unchanged (order preserved, never filtered). Otherwise defaults are
  returned filtered by existence. Returns {:paths [...] :no-paths? bool};
  :no-paths? is true only when defaults were used and none exist."
  [explicit defaults]
  (if (seq explicit)
    {:paths     (vec explicit)
     :no-paths? false}
    (let [existing (filterv #(fs/exists? %) defaults)]
      {:paths     existing
       :no-paths? (empty? existing)})))
