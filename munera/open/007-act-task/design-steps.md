- [ ] SCOPE_QUESTION: Task requester (R6–R7, D1–D2; design.md:19,30): With `:platforms {}`, no CLI mapping and no `.actrc`, act 0.2.99 prompts for an image (cmd/root.go:569–585,753–763). Does explicit clearing delegate that prompt to act, or must the task remain non-interactive, and if so what should it do without supplying a mapping?
  Answer:
- [ ] SCOPE_QUESTION: Task requester (R3, R5, D3; scope.md:39–40,58–59; design.md:69–74): Connecting to an already listening rootless `podman.socket` can activate an inactive `podman.service` (podman-system-service(1), systemd socket activation). Is this on-demand activation by a discovery ping or by act permitted, or must the task avoid even this service-state change?
  Answer:
- [ ] SCOPE_QUESTION: Task requester (R1, R8, D1, D4; design.md:56–62): In workflows using `actions/checkout`, act 0.2.99 accepts `--no-skip-checkout` on the CLI or in `.actrc` and can check out committed content instead of local edits (cmd/root.go:121; cmd/actrc.go:54). Must the task refuse native checkout substitution to preserve source fidelity, or does explicit native substitution put the resulting checkout outside R8's guarantee?
  Answer:
