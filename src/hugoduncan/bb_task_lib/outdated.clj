(ns hugoduncan.bb-task-lib.outdated
  "Report and upgrade outdated dependencies with antq.")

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
