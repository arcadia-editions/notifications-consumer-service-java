package com.arcadiaeditions.notifications.consumer.core.outbound.jpa;

import com.arcadiaeditions.notifications.consumer.core.domain.*;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the Notification entity.
 */
@SuppressWarnings("unused")
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** One notification per orderId and type: the redelivery key (ADR 0002). */
    Optional<Notification> findByOrderIdAndType(String orderId, NotificationType type);
}
