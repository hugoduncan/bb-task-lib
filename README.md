# BB Task Lib

A library of babashka tasks, usable standalone. Consume the tasks from any
project via a local/path dependency on this repo:

```edn
{:deps {hugoduncan/bb-task-lib {:local/root "/path/to/bb-task-lib"}}}
```

Task implementations live in `src/hugoduncan/bb_task_lib/` and are wired up as
babashka tasks via bb's own dependency resolution mechanisms.
