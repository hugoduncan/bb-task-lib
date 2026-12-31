(ns hugoduncan.bb-task-lib.launch
  "Start a program and return its completed result.

  This is the single owner of the launch rule: only a failed start is
  reported here, and the result of a started program passes through.")

(defn result
  "Call start-process once with the request, wait, and return the result map.

   If the start throws an exception, print a diagnostic that contains
   program-name to stderr and return nil. Otherwise return the result of
   the program unchanged. An exception during the wait propagates.

   The request is passed on as it is. start-process returns a value that
   gives a map with :exit when dereferenced."
  [request program-name start-process]
  (let [{:keys [child launch-error]}
        (try
          {:child (start-process request)}
          (catch Exception error
            {:launch-error error}))]
    (if launch-error
      (binding [*out* *err*]
        (println (str "Could not run " program-name ": "
                      (ex-message launch-error)))
        nil)
      ;; The wait is outside the handler, so that its exceptions are not
      ;; reported as a failed start.
      @child)))

(defn exit-status
  "Return the child exit status, or 1 if the program could not start."
  [request program-name start-process]
  (if-let [completed (result request program-name start-process)]
    (:exit completed)
    1))
