# Task decisions — Task 002

- **R1, R2, R5:** Validate raw CLI arguments before the private path seam.
  Reusing a tool option parser could consume the very argument to reject.
- **R3, R4:** Start a process with a single options map containing `:cmd`
  and `:inherit`. In Babashka 1.13.231, passing a vector as a second argument
  after the options map treated the vector as a string. The `:cmd` form
  preserved argument boundaries and separate streams for exits 0–3.
- **Testing:** Inject only the starter into the private task function. Keep
  waiting outside the launch handler so tests can distinguish failed starts
  from child failures without trapping `System/exit`.
