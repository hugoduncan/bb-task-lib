(ns hugoduncan.bb-task-lib.api-docs-test
  (:require [babashka.fs :as fs]
            [clojure.test :refer [deftest is]]
            [hugoduncan.bb-task-lib.api-docs :as docs]))

(deftest generate-and-check
  (fs/with-temp-dir [dir {}]
    (let [path (str (fs/path dir "doc/API.md"))
          text "# Résumé\n"
          run #(docs/execute % path (constantly text))]
      (binding [*err* (java.io.StringWriter.)]
        (is (= 1 (run ["--check"])))
        (is (= 2 (run ["--unknown"])))
        (is (not (fs/exists? path)))
        (is (zero? (run [])))
        (is (= text (slurp path :encoding "UTF-8")))
        (is (zero? (run ["--check"])))
        (spit path (str text "\n"))
        (is (= 1 (run ["--check"])))
        (is (= (str text "\n") (slurp path)))))))
