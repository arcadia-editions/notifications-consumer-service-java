Fix round 1 of T-20. Same clone (C:/Users/ivangsa/workspace/arcadia-editions/notifications-consumer-service-java/.zenwave/work/T-20), same rules as prompts/T-20.md (unit tests only, no mvn verify).
Your previous report: reports/T-20.md. Main code is accepted as is.
Test isolation bug: NotificationsConsumerServiceTest#*FailedTest call context.getNotificationDeliveryStub().failWith(...)
and nothing resets it: ServicesInMemoryConfig.reloadTestData() (the @BeforeEach) reloads rows only. The stub stays failing
and its request list keeps growing across tests, so sent-path tests that assert "SENT" or "requests().size() == 1" pass
only by method order. Fix it at the source: reset the stub in ServicesInMemoryConfig.reloadTestData() (every in-memory
test calls it), so each test starts on "sent" with an empty request list. Then prove it: run the class with
-Dsurefire.runOrder=reversealphabetical and with the default order; both green. Also run the other in-memory tests that
use the context: mvn -q test -Dtest='NotificationsConsumerServiceTest,*ConsumerServiceTest,NotificationDeliveryStubTest,ArchitectureTest'.
mvn spotless:apply. Overwrite reports/T-20.md with the updated report (add a FIX ROUND line) and end your final message with it.
