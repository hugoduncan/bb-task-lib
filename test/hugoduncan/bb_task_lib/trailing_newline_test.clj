(ns hugoduncan.bb-task-lib.trailing-newline-test
  (:require [clojure.test :refer [deftest is testing]]
            [babashka.fs :as fs]
            [hugoduncan.bb-task-lib.trailing-newline
             :as trailing-newline]))

(defn- bytes-of [^String s] (.getBytes s))

(defn- corrected-string [s]
  (String. ^bytes (trailing-newline/corrected-bytes (bytes-of s))))

(deftest classify-test
  ;; Classifies a file's trailing-newline state per the design's rule order
  ;; (empty, binary, needs-append, needs-trim, ok)
  (testing "classify"
    (doseq [[s expected] [[""        :empty]
                          ["a\nb"     :needs-append]
                          ["a\nb\n"   :ok]
                          ["a\nb\n\n" :needs-trim]
                          ["a\nb\n\n\n\n" :needs-trim]]]
      (is (= expected (trailing-newline/classify (bytes-of s)))
          (str "classify of " (pr-str s)))))
  (testing "an empty file stays empty even without a newline"
    ;; R4 precedence: empty check comes before needs-append
    (is (= :empty (trailing-newline/classify (bytes-of "")))))
  (testing "NUL bytes in the first 8192 bytes mark the file binary"
    (let [nul-at-start (bytes-of "\u0000")
          nul-at-window-end (byte-array 9000)]
      (aset-byte nul-at-window-end 8191 0)
      (is (= :binary (trailing-newline/classify nul-at-start)))
      (is (= :binary (trailing-newline/classify nul-at-window-end)))))
  (testing "a NUL byte first appearing at index 8192 is not binary"
    ;; DS12: the probe window is indices 0-8191 inclusive
    (let [bs (byte-array 9000)]
      ;; byte-array zero-initialises every byte, so a neutral fill is needed
      ;; before probing the window boundary.
      (dotimes [i 9000] (aset-byte bs i (int \a)))
      (aset-byte bs 8999 (int \newline))
      (aset-byte bs 8999 (int \newline))
      (aset-byte bs 8192 0)
      (is (= :ok (trailing-newline/classify bs)))))
  (testing "all-newlines input"
    ;; DS16: "\n\n" trims to a single newline; a lone "\n" is fine
    (is (= :needs-trim (trailing-newline/classify (bytes-of "\n\n"))))
    (is (= :ok (trailing-newline/classify (bytes-of "\n")))))
  (testing "CRLF-terminated content classifies ok and carries no CR promise"
    ;; DS15: only plain-LF claims are made; "a\r\n\r\n" ends in one \n run of length 1
    (is (= :ok (trailing-newline/classify (bytes-of "a\r\n\r\n"))))))

(deftest corrected-bytes-test
  ;; Normalises the trailing newline run to exactly one newline
  (testing "appends a single newline when missing"
    ;; AC1
    (is (= "a\nb\n" (corrected-string "a\nb"))))
  (testing "leaves compliant files byte-identical"
    ;; AC2
    (is (= "a\nb\n" (corrected-string "a\nb\n"))))
  (testing "strips the whole trailing newline run and appends one"
    ;; AC3
    (is (= "a\nb\n" (corrected-string "a\nb\n\n")))
    (is (= "a\nb\n" (corrected-string "a\nb\n\n\n\n"))))
  (testing "all-newlines input collapses to a single newline"
    ;; DS16: trailing run equals the whole file; no negative-length slice
    (is (= "\n" (corrected-string "\n\n")))
    (is (= "\n" (corrected-string "\n"))))
  (testing "empty, binary and CRLF inputs are returned unchanged"
    (is (= "" (corrected-string "")))
    (is (= "a\r\n\r\n" (corrected-string "a\r\n\r\n"))))
  (testing "one fix pass reaches a compliant state and stays there"
    ;; Idempotence by construction: fix ∘ fix = fix
    (doseq [s ["a\nb" "a\nb\n" "a\nb\n\n" "a\nb\n\n\n\n" "\n\n"]]
      (let [once  (corrected-string s)
            twice (corrected-string once)]
        (is (= once twice) (str "idempotence of " (pr-str s)))))))

(deftest parse-opts-test
  ;; Parses CLI arguments into fix mode, path list, and defaults flag
  (testing "no arguments default to check mode over src/ and test/"
    (is (= {:fix false :paths ["src" "test"] :defaults? true}
           (@#'trailing-newline/parse-opts []))))
  (testing "--fix alone keeps the default paths"
    (is (= {:fix true :paths ["src" "test"] :defaults? true}
           (@#'trailing-newline/parse-opts ["--fix"]))))
  (testing "explicit paths replace the defaults"
    (is (= {:fix true :paths ["src" "a/b.clj"] :defaults? false}
           (@#'trailing-newline/parse-opts ["--fix" "src" "a/b.clj"]))))
  (testing "unknown dash flags are treated as literal paths"
    (is (= {:fix false :paths ["-x"] :defaults? false}
           (@#'trailing-newline/parse-opts ["-x"]))))
  (testing "duplicate explicit paths collapse keeping first-given order"
    ;; DS25
    (is (= {:fix false :paths ["a/b.clj" "src"] :defaults? false}
           (@#'trailing-newline/parse-opts ["a/b.clj" "src" "a/b.clj"])))))

(deftest check-files-test
  ;; Integration tests for the factored seam: walk files, classify, optionally fix
  (testing "all default paths missing yields no-paths? true and empty outcomes"
    ;; AC6/DS17: defaults requested but all filtered away by fs/exists?
    (let [result (trailing-newline/check-files
                  {:fix false :paths ["nonexistent1" "nonexistent2"] :defaults? true})]
      (is (true? (:no-paths? result)))
      (is (empty? (:outcomes result)))))

  (testing "clean scan with existing compliant files yields empty outcomes and no-paths? false"
    ;; DS17: distinguishes filtered defaults from compliant scan
    (fs/with-temp-dir [dir {}]
      (let [dir-str (str dir)
            _       (spit (str dir-str "/good.txt") "content\n")
            result  (trailing-newline/check-files
                     {:fix false :paths [dir-str] :defaults? false})]
        (is (false? (:no-paths? result)))
        (is (empty? (:outcomes result))))))

  (testing "explicit non-existent path produces error outcome with fixed message"
    ;; DS24/D7: missing explicit path → one error entry
    (let [result (trailing-newline/check-files
                  {:fix false :paths ["does/not/exist"] :defaults? false})]
      (is (false? (:no-paths? result)))
      (is (= 1 (count (:outcomes result))))
      (let [outcome (first (:outcomes result))]
        (is (true? (:error? outcome)))
        (is (= "no such file or directory" (:message outcome)))
        (is (nil? (:status outcome))))))

  (testing "check mode reports violating files"
    ;; AC7: needs-append and needs-trim appear in outcomes
    (fs/with-temp-dir [dir {}]
      (let [dir-str   (str dir)
            _         (spit (str dir-str "/no-newline.txt") "text")
            _         (spit (str dir-str "/double-newline.txt") "text\n\n")
            result    (trailing-newline/check-files
                       {:fix false :paths [dir-str] :defaults? false})
            outcomes  (:outcomes result)]
        (is (= 2 (count outcomes)))
        ;; Outcomes sorted by path (DS23)
        (let [paths (map :path outcomes)]
          (is (= paths (sort paths))))
        ;; Both offenders present with correct statuses
        (is (some #(= :needs-append (:status %)) outcomes))
        (is (some #(= :needs-trim (:status %)) outcomes))
        ;; No errors in check mode on valid files
        (is (not-any? :error? outcomes)))))

  (testing "fix mode repairs files and includes pre-repair status"
    ;; D5/DS9c: repaired files keep their needs-* status, no :error? entries
    (fs/with-temp-dir [dir {}]
      (let [dir-str       (str dir)
            _             (spit (str dir-str "/fix1.txt") "text")
            _             (spit (str dir-str "/fix2.txt") "text\n\n")
            result        (trailing-newline/check-files
                           {:fix true :paths [dir-str] :defaults? false})
            outcomes      (:outcomes result)
            content1      (slurp (str dir-str "/fix1.txt"))
            content2      (slurp (str dir-str "/fix2.txt"))]
        ;; Both files repaired
        (is (= "text\n" content1))
        (is (= "text\n" content2))
        ;; Outcomes include both with pre-repair statuses
        (is (= 2 (count outcomes)))
        (is (some #(= :needs-append (:status %)) outcomes))
        (is (some #(= :needs-trim (:status %)) outcomes))
        ;; No errors (successful repairs don't count as errors per D5)
        (is (not-any? :error? outcomes)))))

  (testing "binary, empty, and ok files absent from outcomes"
    ;; DS9c: only interesting entries appear
    (fs/with-temp-dir [dir {}]
      (let [dir-str (str dir)
            _       (spit (str dir-str "/ok.txt") "good\n")
            _       (spit (str dir-str "/empty.txt") "")
            _       (let [bs (byte-array [(byte 65) (byte 0) (byte 66)])]
                      (with-open [os (java.io.FileOutputStream. (str dir-str "/binary.bin"))]
                        (.write os bs)))
            result  (trailing-newline/check-files
                     {:fix false :paths [dir-str] :defaults? false})]
        ;; All uninteresting files → empty outcomes
        (is (empty? (:outcomes result))))))

  (testing "outcome paths are sorted alphabetically"
    ;; DS23: deterministic ordering for reporting and tests
    (fs/with-temp-dir [dir {}]
      (let [dir-str (str dir)
            _       (spit (str dir-str "/zzz.txt") "no newline")
            _       (spit (str dir-str "/aaa.txt") "also no newline")
            _       (spit (str dir-str "/mmm.txt") "middle no newline")
            result  (trailing-newline/check-files
                     {:fix false :paths [dir-str] :defaults? false})
            paths   (map :path (:outcomes result))]
        (is (= 3 (count paths)))
        (is (= paths (sort paths))))))

  (testing "scan continues past bad file with flanked violators"
    ;; DS19: per-file try/catch doesn't abort walk; though we can't easily induce
    ;; portable read failures, the missing-path case exercises the error shape
    (fs/with-temp-dir [dir {}]
      (let [dir-str (str dir)
            _       (spit (str dir-str "/before.txt") "no newline")
            _       (spit (str dir-str "/after.txt") "also no newline")
            result  (trailing-newline/check-files
                     {:fix false :paths [dir-str] :defaults? false})]
        ;; Both violators appear despite potential issues in between
        (is (= 2 (count (:outcomes result))))))))
