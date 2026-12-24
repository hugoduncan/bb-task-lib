(ns hugoduncan.bb-task-lib.outdated
  "Report and upgrade outdated dependencies with antq."
  (:require [babashka.process :as process]))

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

(defn- start-antq
  "Start the request, keeping launch exceptions separate from child results."
  [start-process request]
  (try
    {:child (start-process request)}
    (catch Exception error
      {:launch-error error})))

(defn- run-task
  "Run antq on the arguments and return its status.

   Reports only a failure to start the program."
  [args opts start-process]
  (let [{:keys [child launch-error]}
        (start-antq start-process (start-request args opts))]
    (if launch-error
      (binding [*out* *err*]
        (println (str "Could not run clojure: " (ex-message launch-error)))
        1)
      (:exit @child))))

(defn run
  "Run antq on the command-line arguments and exit with its status.

   Use :antq-version to replace the default antq version, 2.11.1276."
  ([] (run {}))
  ([opts]
   (System/exit (run-task *command-line-args* opts process/process))))
