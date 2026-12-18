(ns hugoduncan.bb-task-lib.trailing-newline-test
  (:require [clojure.test :refer [deftest is testing]]
            [babashka.fs :as fs]
            [hugoduncan.bb-task-lib.trailing-newline
             :as trailing-newline]))

(defn- bytes-of [^String s] (.getBytes s "UTF-8"))

(defn- corrected-string [s]
  (let [bs (bytes-of s)]
    (String. ^bytes (trailing-newline/corrected-bytes bs
                                                      (trailing-newline/classify bs))
             "UTF-8")))

(deftest classify-test
  ;; Classifies a file's trailing-newline state per the rule order
  ;; (empty, binary, needs-append, needs-trim, ok)
  (testing "classify"
    (doseq [[s expected] [[""        :empty]
                          ["a\nb"     :needs-append]
                          ["a\nb\n"   :ok]
                          ["a\nb\n\n" :needs-trim]
                          ["a\nb\n\n\n\n" :needs-trim]]]
      (is (= expected (trailing-newline/classify (bytes-of s)))
          (str "classify of " (pr-str s)))))
  (testing "NUL bytes in the first 8192 bytes mark the file binary"
    (let [nul-at-start (bytes-of "\u0000")
          ;; byte-array is zero-initialised, so fill with a non-NUL byte
          ;; first — otherwise every byte is NUL and the test proves nothing
          nul-at-window-end (byte-array 9000)]
      (dotimes [i 9000] (aset-byte nul-at-window-end i (int \a)))
      (aset-byte nul-at-window-end 8191 (int 0))
      (is (= :binary (trailing-newline/classify nul-at-start)))
      (is (= :binary (trailing-newline/classify nul-at-window-end)))))
  (testing "a NUL byte first appearing at index 8192 is not binary"
    ;; The probe window is indices 0-8191 inclusive
    (let [bs (byte-array 9000)]
      (dotimes [i 9000] (aset-byte bs i (int \a)))
      (aset-byte bs 8999 (int \newline))
      (aset-byte bs 8192 0)
      (is (= :ok (trailing-newline/classify bs)))))
  (testing "all-newlines input"
    ;; "\n\n" trims to a single newline; a lone "\n" is fine
    (is (= :needs-trim (trailing-newline/classify (bytes-of "\n\n"))))
    (is (= :ok (trailing-newline/classify (bytes-of "\n")))))
  (testing "CRLF-terminated content classifies ok and carries no CR promise"
    ;; Only plain-LF claims are made; "a\r\n\r\n" ends in one \n run of length 1
    (is (= :ok (trailing-newline/classify (bytes-of "a\r\n\r\n")))))
  (testing "trailing high bytes (>= 0x80) classify correctly, not as errors"
    ;; Byte arrays are signed: comparing via (char (aget ...)) used to throw
    ;; IllegalArgumentException on bytes 0x80-0xFF. Build fixtures with aset-byte
    ;; using the UTF-8 encoding of "é" (bytes 0xC3 0xA9) so they remain valid
    ;; even while the defect is being fixed. -61 and -87 are the signed byte
    ;; forms of 0xC3 and 0xA9 (Clojure's `byte` rejects literals > 127).
    (let [c3          (byte -61)   ;; 0xC3 in two's-complement
          a9          (byte -87)   ;; 0xA9 in two's-complement
          ok-high     (byte-array [(byte \a) c3 a9 (byte \newline)])
          append-high (byte-array [(byte \a) c3 a9])
          trim-high   (byte-array [c3 a9 (byte \newline) (byte \newline)])]
      (is (= :ok (trailing-newline/classify ok-high)))
      (is (= :needs-append (trailing-newline/classify append-high)))
      (is (= :needs-trim (trailing-newline/classify trim-high))))))

(deftest corrected-bytes-test
  ;; Normalises the trailing newline run to exactly one newline
  (testing "appends a single newline when missing"
    (is (= "a\nb\n" (corrected-string "a\nb"))))
  (testing "leaves compliant files byte-identical"
    (is (= "a\nb\n" (corrected-string "a\nb\n"))))
  (testing "strips the whole trailing newline run and appends one"
    (is (= "a\nb\n" (corrected-string "a\nb\n\n")))
    (is (= "a\nb\n" (corrected-string "a\nb\n\n\n\n"))))
  (testing "all-newlines input collapses to a single newline"
    ;; Trailing run equals the whole file; no negative-length slice
    (is (= "\n" (corrected-string "\n\n")))
    (is (= "\n" (corrected-string "\n"))))
  (testing "empty and CRLF inputs are returned unchanged"
    (is (= "" (corrected-string "")))
    (is (= "a\r\n\r\n" (corrected-string "a\r\n\r\n"))))
  (testing "high-byte tails round-trip through corrected-bytes"
    ;; UTF-8 "é" tail: previously the trim loop threw on signed bytes >= 0x80
    (is (= "é\n" (corrected-string "é")))
    (is (= "é\n" (corrected-string "é\n\n"))))
  (testing "one fix pass reaches a compliant state and stays there"
    ;; Idempotence by construction: fix ∘ fix = fix
    (doseq [s ["a\nb" "a\nb\n" "a\nb\n\n" "a\nb\n\n\n\n" "\n\n"]]
      (let [once  (corrected-string s)
            twice (corrected-string once)]
        (is (= once twice) (str "idempotence of " (pr-str s)))))))

(deftest parse-opts-test
  ;; Parses CLI arguments into fix mode and explicit path list
  (testing "no arguments default to check mode with no explicit paths"
    (is (= {:fix false :paths []}
           (@#'trailing-newline/parse-opts []))))
  (testing "--fix alone keeps no explicit paths"
    (is (= {:fix true :paths []}
           (@#'trailing-newline/parse-opts ["--fix"]))))
  (testing "explicit paths replace the defaults"
    (is (= {:fix true :paths ["src" "a/b.clj"]}
           (@#'trailing-newline/parse-opts ["--fix" "src" "a/b.clj"]))))
  (testing "unknown dash flags are treated as literal paths"
    (is (= {:fix false :paths ["-x"]}
           (@#'trailing-newline/parse-opts ["-x"]))))
  (testing "duplicate explicit paths collapse keeping first-given order"
    (is (= {:fix false :paths ["a/b.clj" "src"]}
           (@#'trailing-newline/parse-opts ["a/b.clj" "src" "a/b.clj"])))))

(deftest check-files-test
  ;; Integration tests for the factored seam: walk files, classify, optionally fix
  (testing "all default paths missing yields no-paths? true and empty outcomes"
    ;; Pre-resolved with no-paths? true (helper would have filtered these away)
    (let [result (trailing-newline/check-files
                  {:fix false :paths [] :no-paths? true})]
      (is (true? (:no-paths? result)))
      (is (empty? (:outcomes result)))))

  (testing "defaults mode reports offenders under an existing default dir"
    ;; Offender under a surviving default dir appears; missing dirs are
    ;; filtered and never reported. Arrange-act-assert shape: create the
    ;; offender up front, then run check once.
    (fs/with-temp-dir [dir {}]
      (let [dir-str (str dir)]
        (spit (str dir-str "/bad.txt") "text")
        (let [result   (trailing-newline/check-files
                        {:fix false :paths [dir-str] :no-paths? false})
              outcomes (:outcomes result)]
          (is (false? (:no-paths? result)))
          ;; Full path assertion: ensures directory prefix is correct, not just filename
          (is (= [[(str dir-str "/bad.txt") :needs-append]]
                 (map (juxt :path :status) outcomes)))))))

  (testing "defaults composition: two existing dirs, offender in only one"
    ;; AC6 end-to-end: both default dirs exist but only one has an offender;
    ;; the clean dir contributes nothing. Complements the previous case which
    ;; tests a missing dir alongside an existing one.
    (fs/with-temp-dir [dir {}]
      (let [src   (str dir "/src")
            test-d (str dir "/test")
            _     (fs/create-dirs src)
            _     (fs/create-dirs test-d)
            _     (spit (str src "/bad.txt") "no newline")
            result (trailing-newline/check-files
                    {:fix false :paths [src test-d] :no-paths? false})]
        (is (false? (:no-paths? result)))
        (is (= [[(str src "/bad.txt") :needs-append]]
               (map (juxt :path :status) (:outcomes result)))))))

  (testing "clean scan with existing compliant files yields empty outcomes and no-paths? false"
    ;; Distinguishes filtered defaults from a compliant scan
    (fs/with-temp-dir [dir {}]
      (let [dir-str (str dir)
            _       (spit (str dir-str "/good.txt") "content\n")
            result  (trailing-newline/check-files
                     {:fix false :paths [dir-str] :no-paths? false})]
        (is (false? (:no-paths? result)))
        (is (empty? (:outcomes result))))))

  (testing "explicit non-existent path produces error outcome with fixed message"
    ;; Missing explicit path → one error entry with our own fixed message,
    ;; not a JDK exception text — exact equality is appropriate here.
    ;; Use a temp-dir-relative missing path for robustness.
    (fs/with-temp-dir [dir {}]
      (let [missing-path (str dir "/does-not-exist")
            result       (trailing-newline/check-files
                          {:fix false :paths [missing-path] :no-paths? false})]
        (is (false? (:no-paths? result)))
        (is (= 1 (count (:outcomes result))))
        (let [outcome (first (:outcomes result))]
          (is (true? (:error? outcome)))
          ;; This message is pinned by our own code, not a JDK exception,
          ;; so exact equality is safe and preserves signal
          (is (= "no such file or directory" (:message outcome)))
          (is (nil? (:status outcome)))))))

  (testing "check mode reports violating files"
    ;; needs-append and needs-trim appear in outcomes; a nested file pins
    ;; recursive walker descent — top-level-only scanning would miss it
    (fs/with-temp-dir [dir {}]
      (let [dir-str   (str dir)
            _         (spit (str dir-str "/no-newline.txt") "text")
            _         (fs/create-dirs (str dir-str "/sub"))
            _         (spit (str dir-str "/sub/bad.txt") "nested no newline\n\n")
            result    (trailing-newline/check-files
                       {:fix false :paths [dir-str] :no-paths? false})
            outcomes  (:outcomes result)]
        ;; Exact sorted path→status vector with full paths; the :error? false
        ;; and :message nil rows shown here are pinned for these two offender
        ;; entries only.
        (is (= [[(str dir-str "/no-newline.txt") :needs-append false nil]
                [(str dir-str "/sub/bad.txt")    :needs-trim   false nil]]
               (map (juxt :path :status :error? :message) outcomes))))))

  (testing "fix mode repairs files and includes pre-repair status"
    ;; Repaired files keep their needs-* status, no :error? entries
    (fs/with-temp-dir [dir {}]
      (let [dir-str       (str dir)
            _             (spit (str dir-str "/fix1.txt") "text")
            _             (spit (str dir-str "/fix2.txt") "text\n\n")
            result        (trailing-newline/check-files
                           {:fix true :paths [dir-str] :no-paths? false})
            outcomes      (:outcomes result)
            content1      (slurp (str dir-str "/fix1.txt"))
            content2      (slurp (str dir-str "/fix2.txt"))]
        ;; Both files repaired
        (is (= "text\n" content1))
        (is (= "text\n" content2))
        ;; Exact sorted path→status vector with full paths; no error entries
        (is (= [[(str dir-str "/fix1.txt") :needs-append]
                [(str dir-str "/fix2.txt") :needs-trim]]
               (map (juxt :path :status) outcomes)))
        ;; Post-fix rescan: a fix pass that left files re-offending fails here
        (is (empty? (:outcomes (trailing-newline/check-files
                                {:fix true :paths [dir-str] :no-paths? false})))))))

  (testing "binary, empty, and ok files: absent from outcomes and unchanged in fix mode"
    ;; One shared fixture for both obligations: only interesting entries
    ;; appear in outcomes (check mode), and uninteresting files are never
    ;; modified (fix mode).
    (fs/with-temp-dir [dir {}]
      (let [dir-str    (str dir)
            ok-file    (str dir-str "/ok.txt")
            empty-file (str dir-str "/empty.txt")
            bin-file   (str dir-str "/binary.bin")
            _          (spit ok-file "good\n")
            _          (spit empty-file "")
            _          (fs/write-bytes bin-file (byte-array [65 0 66]))]
        (testing "absent from outcomes in check mode"
          (let [result (trailing-newline/check-files
                        {:fix false :paths [dir-str] :no-paths? false})]
            (is (empty? (:outcomes result)))))
        (testing "unchanged in fix mode"
          (let [result (trailing-newline/check-files
                        {:fix true :paths [dir-str] :no-paths? false})]
            (is (empty? (:outcomes result)))
            (is (= "good\n" (slurp ok-file)))
            (is (= "" (slurp empty-file)))
            (is (= [65 0 66] (vec (fs/read-all-bytes bin-file)))))))))

  (testing "outcome paths are sorted alphabetically"
    ;; Deterministic ordering for reporting and tests
    (fs/with-temp-dir [dir {}]
      (let [dir-str (str dir)
            _       (spit (str dir-str "/zzz.txt") "no newline")
            _       (spit (str dir-str "/aaa.txt") "also no newline")
            _       (spit (str dir-str "/mmm.txt") "middle no newline")
            result  (trailing-newline/check-files
                     {:fix false :paths [dir-str] :no-paths? false})
            paths   (map :path (:outcomes result))]
        ;; Full paths asserted: a wrong directory prefix cannot pass here
        (is (= [(str dir-str "/aaa.txt")
                (str dir-str "/mmm.txt")
                (str dir-str "/zzz.txt")]
               paths)))))

  (testing "overlapping explicit path arguments are scanned once"
    ;; Canonical-form dedup: `dir` plus its subdir `dir/sub` reports each
    ;; offending file once, not twice — sub/bad.txt is found by both the dir
    ;; walk and the direct walk of dir/sub.
    (fs/with-temp-dir [dir {}]
      (let [dir-str   (str dir)
            _         (fs/create-dirs (str dir-str "/sub"))
            _         (spit (str dir-str "/bad.txt") "text")
            _         (spit (str dir-str "/sub/bad.txt") "text")
            result    (trailing-newline/check-files
                       {:fix false :paths [dir-str (str dir-str "/sub")] :no-paths? false})
            outcomes  (:outcomes result)]
        (is (= [[(str dir-str "/bad.txt")     :needs-append]
                [(str dir-str "/sub/bad.txt") :needs-append]]
               (map (juxt :path :status) outcomes)))))))

(deftest should-fail?-test
  ;; Exit predicate, table-tested in both modes
  (let [offender [{:path "a" :status :needs-append :error? false :message nil}]
        repaired [{:path "a" :status :needs-trim   :error? false :message nil}]
        err      [{:path "a" :status nil :error? true :message "boom"}]
        mixed    (conj offender err)]
    (doseq [[outcomes fix? expected message]
            [[[]         false false "clean check-mode scan passes"]
             [offender   false true  "check mode fails on offenders"]
             [err        false true  "check mode fails on error entries alone"]
             [repaired   true  false "fix mode exits 0 after successful repairs"]
             [err        true  true  "fix mode fails on I/O errors"]
             [mixed      false true  "check mode fails when errors are present too"]]]
      (is (= expected (@#'trailing-newline/should-fail? outcomes fix?)) message))))

(deftest effective-paths-test
  ;; Seam tests covering AC4-AC6 for trailing-newline path resolution
  (testing "AC4 - zero-arg defaults with both src and test existing"
    (fs/with-temp-dir [dir {}]
      (let [src-path (str dir "/src")
            test-path (str dir "/test")
            _ (fs/create-dirs src-path)
            _ (fs/create-dirs test-path)
            parsed {:paths []}
            result (@#'trailing-newline/effective-paths parsed {})]
        ;; When defaults exist, they are used (filtered by existence)
        (is (false? (:no-paths? result)))
        (is (some? (:paths result))))))

  (testing "AC5 - custom default-paths via opts"
    (fs/with-temp-dir [dir {}]
      (let [dev-path (str dir "/dev")
            _ (fs/create-dirs dev-path)
            parsed {:paths []}
            run-opts {:default-paths [dev-path]}
            result (@#'trailing-newline/effective-paths parsed run-opts)]
        ;; Custom defaults are used when provided
        (is (= [dev-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "AC5 - custom default-paths overridden by positional"
    (fs/with-temp-dir [dir {}]
      (let [lib-path (str dir "/lib")
            dev-path (str dir "/dev")
            _ (fs/create-dirs lib-path)
            _ (fs/create-dirs dev-path)
            parsed {:paths [lib-path]}
            run-opts {:default-paths [dev-path]}
            result (@#'trailing-newline/effective-paths parsed run-opts)]
        ;; Positional paths override defaults entirely
        (is (= [lib-path] (:paths result)))
        (is (false? (:no-paths? result))))))

  (testing "AC6 - missing explicit path is not dropped"
    (fs/with-temp-dir [dir {}]
      (let [missing-path (str dir "/does-not-exist")
            parsed {:paths [missing-path]}
            result (@#'trailing-newline/effective-paths parsed {})]
        ;; Explicit paths are never filtered, even if missing
        (is (= [missing-path] (:paths result)))
        (is (false? (:no-paths? result)))))))
