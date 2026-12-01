Fix round 1 of T-11. Same clone (C:/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/work/T-11), same rules as prompts/T-11.md.
Your previous report: reports/T-11.md. The orchestrator verified RED (stub fails the 3 tests) and GREEN; keep everything else.
1. Test data: data.sql A-04 says customer e-mails are customer0nn@example.com, so C-12's customerEmail is
   customer012@example.com (T-22 already uses it). Your tests use customer12@example.com: use the fixture value in every
   T-11 test (C-12 first delivery; check the C-01 redelivery test uses C-01's row values too).
2. Review S0 SHOULD FIX (reports/review-S0.md): drop the package-private Clock clock() accessor from
   NotificationsConsumerServiceImpl, and the test serviceBuiltForTestsUsesTheFixedInstant that needs it:
   sendOrderConfirmationTest now asserts createdAt/sentAt = 2026-10-14T10:00:00Z, which proves the fixed Clock is used.
   Keep springTestContextSuppliesTheFixedClock and mainClockIsSystemUtc.
Focused tests: mvn -q test -Dtest='NotificationsConsumerServiceTest,ArchitectureTest'. mvn spotless:apply.
Overwrite reports/T-11.md with the updated report (add a FIX ROUND line) and end your final message with it.
