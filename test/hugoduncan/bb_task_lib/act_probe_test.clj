(ns hugoduncan.bb-task-lib.act-probe-test
  (:require [babashka.fs :as fs]
            [babashka.process :as proc]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.bb-task-lib.act :as act]))

(def ^:private git-env
  (-> (into {} (remove (fn [[name _]] (str/starts-with? name "GIT_"))) (System/getenv))
      (assoc "GIT_CONFIG_NOSYSTEM" "1"
             "GIT_CONFIG_GLOBAL" "/dev/null"
             "GIT_AUTHOR_NAME" "Act Test"
             "GIT_AUTHOR_EMAIL" "act@example.test"
             "GIT_COMMITTER_NAME" "Act Test"
             "GIT_COMMITTER_EMAIL" "act@example.test")))

(defn- git! [root & args]
  (let [result @(proc/process (into ["git" "-C" (str root)] args)
                              {:env git-env :out :string :err :string})]
    (when-not (zero? (:exit result))
      (throw (ex-info (:err result) {:args args :exit (:exit result)})))
    (:out result)))

(defn- clone-with-edit! [base]
  (let [origin (fs/create-dir (fs/path base "origin"))
        clone (fs/path base "checkout with spaces")]
    (git! origin "init" "--template=")
    (spit (fs/file origin "tracked") "committed\n")
    (git! origin "add" "tracked")
    (git! origin "-c" "commit.gpgSign=false" "commit" "-m" "fixture")
    (git! base "clone" "--no-local" "--template=" (str origin) (str clone))
    (spit (fs/file clone "tracked") "edited\n")
    clone))

(defn- snapshot [root]
  (into {}
        (map (fn [path] [(str (fs/relativize root path))
                         (vec (fs/read-all-bytes path))]))
        (cons (fs/path root "tracked")
              (filter fs/regular-file? (fs/glob (fs/path root ".git") "{*,**/*}" {:hidden true})))))

(defn- refusal [root env]
  (let [error (#'act/check-checkout root env)]
    (is (re-find #"regular clone with the intended edits" (or error "")))
    (or error "")))

(deftest standalone-checkout-test
  ;; An ordinary clone does not depend on where it lives; an absent checkout is act's concern.
  (fs/with-temp-dir [base {}]
    (is (nil? (#'act/check-checkout base git-env)))
    (let [clone (clone-with-edit! base)
          before (snapshot clone)]
      (is (str/starts-with? (slurp (fs/file clone ".git/HEAD")) "ref: "))
      (is (nil? (#'act/check-checkout clone git-env)))
      (is (contains? before ".git/HEAD"))
      (is (= before (snapshot clone)))
      (let [copy (fs/path base "relocated")]
        (fs/copy-tree clone copy)
        (is (= (git! clone "rev-parse" "HEAD") (git! copy "rev-parse" "HEAD")))
        (is (= "edited\n" (slurp (fs/file copy "tracked"))))))))

(deftest effective-checkout-mismatch-test
  ;; A matching HEAD does not make a different Git directory safe.
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          origin (fs/path base "origin")
          nested (fs/create-dir (fs/path clone "nested"))
          before (snapshot clone)]
      (testing "parent discovery, even when hidden by a ceiling in the effective environment"
        (is (re-find #"outside the project root" (refusal nested git-env)))
        (is (re-find #"outside the project root"
                     (refusal nested (assoc git-env "GIT_CEILING_DIRECTORIES" (str clone))))))
      (testing "the same commit in another Git directory"
        (is (= (git! origin "rev-parse" "HEAD") (git! clone "rev-parse" "HEAD")))
        (is (re-find #"does not select"
                     (refusal clone (assoc git-env "GIT_DIR" (str (fs/path origin ".git")))))))
      (testing "an external object directory"
        (is (re-find #"does not select"
                     (refusal clone (assoc git-env "GIT_OBJECT_DIRECTORY"
                                           (str (fs/path origin ".git/objects")))))))
      (is (= before (snapshot clone))))))

(deftest linked-or-redirected-checkout-test
  ;; Refuse Git metadata that act could copy as a pointer instead of a repository.
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          linked (fs/path base "linked")
          redirected (fs/create-dir (fs/path base "redirected"))
          link (fs/path redirected ".git")]
      (git! clone "worktree" "add" "--detach" (str linked))
      (spit (fs/file linked "tracked") "linked edit\n")
      (let [before (snapshot clone)
            gitfile (slurp (fs/file linked ".git"))]
        (is (re-find #"linked worktrees" (refusal linked git-env)))
        (is (= gitfile (slurp (fs/file linked ".git"))))
        (is (= "linked edit\n" (slurp (fs/file linked "tracked"))))
        (doseq [target [(fs/path clone ".git") (fs/path base "missing")]]
          (fs/create-sym-link link target)
          (is (re-find #"not a direct directory" (refusal redirected git-env)))
          (is (= target (fs/read-link link)))
          (fs/delete link))
        (is (= before (snapshot clone)))))))

(deftest metadata-relocation-test
  ;; Current valid Git paths are insufficient if the copied metadata redirects them.
  (fs/with-temp-dir [base {}]
    (let [clone (clone-with-edit! base)
          common (fs/path base "origin/.git")]
      (testing "absolute core.worktree naming this checkout"
        (git! clone "config" "core.worktree" (str clone))
        (let [before (snapshot clone)]
          (is (re-find #"configuration" (refusal clone git-env)))
          (is (= before (snapshot clone))))
        (git! clone "config" "core.worktree" "..")
        (is (nil? (#'act/check-checkout clone git-env))))
      (doseq [[file value] [["commondir" common]
                            ["objects/info/alternates" (fs/path common "objects")]]]
        (testing file
          (let [path (fs/path clone ".git" file)]
            (spit (fs/file path) (str value "\n"))
            (let [before (snapshot clone)]
              (is (re-find #"redirected or unreadable" (refusal clone git-env)))
              (is (= before (snapshot clone))))
            (fs/delete path))))
      (testing "a malformed config leaves checkout identity uncertain"
        (spit (fs/file clone ".git/config") "[broken\n" :append true)
        (let [before (snapshot clone)]
          (is (re-find #"configuration" (refusal clone git-env)))
          (is (= before (snapshot clone))))))))

(deftest relocation-sensitive-config-test
  ;; Do not rely on copied configuration that can redirect by runner location.
  (doseq [entry ["core.worktree\n/tmp/checkout" "core.worktree\nref/../.."
                 "core.worktree" "include.path\nother" "includeif.gitdir:/tmp/.path\nother"
                 "extensions.partialclone\norigin" "remote.origin.promisor\ntrue"]]
    (is (#'act/unsafe-config-entry? entry) (pr-str entry)))
  (doseq [entry ["core.worktree\n.." "core.bare\nfalse" "remote.origin.url\n../origin"]]
    (is (not (#'act/unsafe-config-entry? entry)) (pr-str entry))))
