(ns hugoduncan.bb-task-lib.api-docs
  "Generate or check a Markdown API reference."
  (:require [babashka.process :as proc]
            [clojure.java.io :as io])
  (:import [java.nio.file Files]
           [java.util Arrays]))

(def ^:private quickdoc-deps
  {:deps {'io.github.borkdude/quickdoc
          {:git/tag "v0.2.6" :git/sha "ce8678000afa5f835639dd7267dc191fd90495a2"}}})

(defn- render [{:keys [generator quickdoc intro]}]
  (let [form (if generator
               `((requiring-resolve '~generator))
               `(:markdown ((requiring-resolve 'quickdoc.api/quickdoc)
                            '~(assoc quickdoc :outfile false))))
        cmd (cond-> ["clojure" "-Srepro"]
              (not generator) (into ["-Sdeps" (pr-str quickdoc-deps)])
              true (into [(if generator "-M:quickdoc" "-M") "-e"
                          (pr-str `(let [text# ~form]
                                     (when-not (string? text#)
                                       (throw (ex-info "Expected Markdown" {})))
                                     (print text#)))]))]
    (str intro (:out (apply proc/shell {:out :string} cmd)))))

(defn- report [status message]
  (binding [*out* *err*] (println message))
  status)

(defn execute
  "Run with explicit arguments and a Markdown supplier. Return the exit status."
  [args output markdown]
  (case (vec args)
    [] (let [text (markdown)]
         (io/make-parents output)
         (spit output text :encoding "UTF-8")
         0)
    ["--check"]
    (let [file (io/file output)]
      (if (and (.isFile file)
               (Arrays/equals (.getBytes ^String (markdown) "UTF-8")
                              (Files/readAllBytes (.toPath file))))
        0
        (report 1 (str output " is missing or stale. Run `bb api-docs`."))))
    (report 2 "Usage: bb api-docs [--check]")))

(defn run
  "Generate :output with :quickdoc options or a qualified :generator symbol."
  ([] (run {}))
  ([{:keys [output] :or {output "doc/API.md"} :as opts}]
   (let [status (execute *command-line-args* output #(render opts))]
     (when-not (zero? status) (System/exit status)))))
