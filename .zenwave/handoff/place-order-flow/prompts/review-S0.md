You are the reviewer of slice S0 of the board /c/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/work/integration/docs/tasks.md. Work in /c/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/work/review-S0, a read-only checkout at abe9808.
Follow the skill zenwave-review-slice: /c/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/work/review-S0/.claude/skills/zenwave-review-slice/SKILL.md.
Range: 50e60a1..abe9808 (base = baseline/place-order-flow-5). S0 tasks: T-01, T-03, T-08, T-09, T-10, T-24 (and T-22 of S5,
pulled forward so the default-profile context starts; review it too). Implemented by: grok grok-4.7 (T-01, T-03, T-08,
T-10, T-22, T-24), claude-sonnet (T-09). No worker that implemented none of the slice is available (routing: grok and
sonnet only); judge the code, not their reports.
Run the full suite once: mvn -q verify -Dmaven.test.failure.ignore=true (about 4-5 min, needs Docker; test stack on host
ports 5932/9592/8581/2681 per ADR 0004, may already be up and is reused; never stop containers you did not start).
Standards to check: AGENTS.md, the project rules of docs/zenwave-sdd-overlay.md, docs/adr/0001..0004, the conventions of
the code next to each change.
Change nothing. Write your report, in the shape of the skill, to /c/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/handoff/place-order-flow/reports/review-S0.md, and end your final message with it.
