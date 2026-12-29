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
