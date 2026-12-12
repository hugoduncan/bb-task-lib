(ns hugoduncan.bb-task-lib.trailing-newline-test
  (:require [clojure.test :refer [deftest is testing]]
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