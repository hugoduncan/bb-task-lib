(ns hugoduncan.bb-task-lib.outdated
  "Report and upgrade outdated dependencies with antq."
  (:require [babashka.process :as process]
            [hugoduncan.bb-task-lib.launch :as launch]))

(def ^:private default-antq-version "2.11.1276")

(defn- start-request
  "Return the process request that runs antq on the arguments.

   The alias replaces the project's dependencies and paths, so that a
   dependency that cannot be resolved does not prevent the report."
  [args {:keys [antq-version] :or {antq-version default-antq-version}}]
  (let [antq-deps {'com.github.liquidz/antq {:mvn/version antq-version}}
        sdeps {:aliases {:bb-task-lib/antq {:replace-deps antq-deps
                                            :replace-paths []}}}]
    {:cmd (into ["clojure" "-Sdeps" (pr-str sdeps)
                 "-M:bb-task-lib/antq" "-m" "antq.core"]
                args)
     :inherit true}))

(defn- run-task
  "Run antq on the arguments and return its status."
  [args opts start-process]
  (launch/exit-status (start-request args opts) "clojure" start-process))

(defn run
  "Run antq on the command-line arguments and exit with its status.

   Use :antq-version to replace the default antq version, 2.11.1276."
  ([] (run {}))
  ([opts]
   (System/exit (run-task *command-line-args* opts process/process))))
