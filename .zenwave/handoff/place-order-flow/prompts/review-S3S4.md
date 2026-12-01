You are the reviewer of slices S3 (orderCancelled) and S4 (notificationFailed) of the board .zenwave/work/integration/docs/tasks.md.
Work in /c/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/work/review-S3S4, a read-only checkout at 9096458. Follow the skill zenwave-review-slice: /c/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/work/review-S3S4/.claude/skills/zenwave-review-slice/SKILL.md.
Two slices, one full-suite run, one report with a VERDICT per slice.
S3: T-17, T-18, T-19. S4: T-20, T-21. Range: 5650652..9096458 (it also contains the S1 fixes T-25, T-26, already reviewed
PASS in review-S1-r2; mention them only if they break S3/S4). All five implemented by claude-sonnet; you implemented none.
Judge the code, not their reports.
Decided by the person (do not re-report): no unique key on (order_id, type), risk accepted; integration runs one at a time.
Model paths resolve from /c/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/..: arcadia-editions-architecture/business-flows/place-order-flow.zfl, notifications-consumer-api/domain-model.zdl.
Run the full suite once: mvn -q verify -Dmaven.test.failure.ignore=true (needs Docker; you hold the test stack alone,
host ports 5932/9592/8581/2681 per ADR 0004, already up and reused; never stop containers you did not start).
Standards: AGENTS.md, the project rules of docs/zenwave-sdd-overlay.md, docs/adr/0001..0004, the conventions of the code next to each change.
Change nothing in the checkout; keep any logs inside it (target/). Write your report to /c/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/handoff/place-order-flow/reports/review-S3S4.md, and end your final message with it.
