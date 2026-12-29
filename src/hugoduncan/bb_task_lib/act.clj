(ns hugoduncan.bb-task-lib.act
  "Run GitHub Actions locally with act."
  (:require [clojure.string :as str]))

(def ^:private defaults
  {:command ["act"]
   :runtime :auto
   :platforms {"ubuntu-latest" "ghcr.io/catthehacker/ubuntu:act-24.04"}
   :architecture :native
   :network "bridge"
   :pull? false
   :mount-daemon-socket? false})

(defn- nonblank-string? [value]
  (and (string? value) (not (str/blank? value))))

(def ^:private setting-rules
  [[:command #(and (vector? %) (seq %) (every? string? %))
    "a nonempty vector of strings"]
   [:runtime #{:auto :docker :podman} ":auto, :docker or :podman"]
   [:docker-host nonblank-string? "a nonblank string"]
   [:platforms #(and (map? %) (every? string? (keys %)) (every? string? (vals %)))
    "a map from strings to strings"]
   [:architecture #(or (= :native %) (nonblank-string? %))
    ":native or a nonblank string"]
   [:network string? "a string"]
   [:pull? boolean? "a boolean"]
   [:mount-daemon-socket? boolean? "a boolean"]])

(defn- contains-nul? [value]
  (and (string? value) (str/includes? value "\u0000")))

(defn- setting-strings [setting value]
  (case setting
    :command value
    :platforms (mapcat identity value)
    [value]))

(defn- setting-error [opts [setting valid? required-form]]
  (when (contains? opts setting)
    (let [value (get opts setting)]
      (cond
        (not (valid? value)) (str "Set " setting " to " required-form ".")
        (some contains-nul? (setting-strings setting value))
        (str "Remove NUL characters from " setting ".")))))

(defn- argument-error [argv]
  (some (fn [[index arg]]
          (let [label (str "argument " (inc index))]
            (cond
              (not (string? arg)) (str "Supply " label " as a string.")
              (contains-nul? arg) (str "Remove NUL characters from " label "."))))
        (map-indexed vector argv)))

(defn- validate-invocation
  "Return normalized settings or a status-2 error to report before observations."
  [argv opts]
  (if-let [message (if (map? opts)
                     (or (some #(setting-error opts %) setting-rules)
                         (argument-error argv))
                     "Supply act task options as a map.")]
    {:status 2 :error message}
    {:settings (merge defaults (select-keys opts (mapv first setting-rules)))}))

;;; Root flag arities from act v0.2.99, including Cobra's help and version.

(def ^:private bypass-flags
  #{"help" "version" "list" "graph" "validate" "bug-report" "man-page"
    "list-options" "dryrun"})

(def ^:private boolean-flags
  (into bypass-flags
        ["watch" "strict" "reuse" "bind" "pull" "rebuild" "detect-event"
         "privileged" "use-gitignore" "rm" "no-recurse" "verbose" "json"
         "log-prefix-job-id" "quiet" "insecure-secrets" "no-skip-checkout"
         "no-cache-server" "action-offline-mode" "use-new-action-cache"
         "trust-project-actrc"]))

(def ^:private value-flags
  #{"job" "remote-name" "secret" "var" "env" "input" "platform" "eventpath"
    "defaultbranch" "userns" "container-cap-add" "container-cap-drop"
    "replace-ghe-action-with-github-com" "replace-ghe-action-token-with-github-com"
    "matrix" "actor" "workflows" "directory" "secret-file" "var-file" "env-file"
    "input-file" "container-architecture" "container-daemon-socket" "container-options"
    "container-options-policy" "github-instance" "artifact-server-path"
    "artifact-server-addr" "artifact-server-port" "cache-server-path"
    "cache-server-external-url" "cache-server-addr" "cache-server-port"
    "action-cache-path" "network" "local-repository" "concurrent-jobs"})

(def ^:private short-flags
  {\h "help" \w "watch" \l "list" \g "graph" \j "job" \s "secret"
   \P "platform" \r "reuse" \b "bind" \p "pull" \e "eventpath" \a "actor"
   \W "workflows" \C "directory" \v "verbose" \q "quiet" \n "dryrun"})

(def ^:private bool-values
  {"1" true "t" true "T" true "true" true "TRUE" true "True" true
   "0" false "f" false "F" false "false" false "FALSE" false "False" false})

(defn- short-flag [shorts]
  (let [flag (short-flags (first shorts))
        suffix (subs shorts 1)]
    (cond
      (and (< 1 (count suffix)) (str/starts-with? suffix "="))
      [flag (subs suffix 1)]
      (empty? suffix) [flag]
      (value-flags flag) [flag suffix]
      :else [flag nil suffix])))

(defn- scan-argv
  "Record CLI overrides and whether execution preconditions are needed."
  [argv]
  (loop [[arg & more :as remaining] (seq argv), shorts nil, flags {}, invalid? false]
    (if (and (nil? shorts) (or (nil? arg) (= "--" arg)))
      {:flags flags
       :execution? (not (or invalid? (some #(true? (peek (get flags %))) bypass-flags)))}
      (let [[flag attached suffix] (cond
                                     shorts (short-flag shorts)
                                     (str/starts-with? arg "--")
                                     (str/split (subs arg 2) #"=" 2)
                                     (and (str/starts-with? arg "-") (< 1 (count arg)))
                                     (short-flag (subs arg 1)))
            tail (if shorts remaining more)]
        (cond
          (boolean-flags flag)
          (let [value (if (nil? attached) true (bool-values attached))]
            (recur tail suffix (update flags flag (fnil conj []) value)
                   (or invalid? (nil? value))))

          (value-flags flag)
          (if-some [value (or attached (first tail))]
            (recur (if (some? attached) tail (next tail)) nil
                   (update flags flag (fnil conj []) value) invalid?)
            {:flags flags :execution? false})

          :else (recur tail suffix flags invalid?))))))

(defn- mapping-label [mapping]
  (let [[label image extra] (str/split mapping #"=" 3)]
    (when (and (some? image) (nil? extra))
      ;; Go lowers individual code points without locale rules or expansions.
      (let [lower (StringBuilder.)]
        (doseq [cp (.. ^String label codePoints toArray)]
          (.appendCodePoint lower (Character/toLowerCase (int cp))))
        (str lower)))))

(defn- platform-args [platforms cli-mappings]
  (let [cli-labels (into #{} (keep mapping-label) cli-mappings)
        mappings (mapv (fn [[label image]]
                         (let [mapping (str label "=" image)]
                           [(mapping-label mapping) mapping]))
                       (sort-by key platforms))
        ;; Overwrite in original label order so the greatest spelling wins.
        winners (into {} mappings)]
    (into [] (keep (fn [[label mapping]]
                     (when (or (nil? label)
                               (and (not (contains? cli-labels label))
                                    (= mapping (get winners label))))
                       (str "--platform=" mapping))))
          mappings)))

(def ^:private native-architectures
  {"aarch64" "linux/arm64" "arm64" "linux/arm64"
   "amd64" "linux/amd64" "x86_64" "linux/amd64"})

(defn- command-argv
  "Build the literal child command from validated settings and scanned user argv.
   Host architecture is only needed for an unsuppressed :native setting."
  [{:keys [command platforms architecture network pull? mount-daemon-socket?]}
   {:keys [flags]} argv host-arch]
  (let [runner-arch (when-not (contains? flags "container-architecture")
                      (if (= :native architecture)
                        (get native-architectures host-arch)
                        architecture))]
    (into (cond-> (into command (platform-args platforms (get flags "platform")))
            runner-arch (conj (str "--container-architecture=" runner-arch))
            (not (contains? flags "network")) (conj (str "--network=" network))
            (not (contains? flags "pull")) (conj (str "--pull=" pull?))
            (and (not mount-daemon-socket?) (not (contains? flags "container-daemon-socket")))
            (conj "--container-daemon-socket" "-"))
          argv)))
