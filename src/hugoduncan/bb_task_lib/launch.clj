(ns hugoduncan.bb-task-lib.launch
  "Start a program and return its exit status.

  This is the single owner of the launch rule: only a failed start is
  reported here, and the result of a started program passes through.")

(defn exit-status
  "Call start-process once with the request, wait, and return the status.

   If the start throws an exception, print a diagnostic that contains
   program-name to stderr and return 1. Otherwise return the exit status of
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
        1)
      ;; The wait is outside the handler, so that its exceptions are not
      ;; reported as a failed start.
      (:exit @child))))
