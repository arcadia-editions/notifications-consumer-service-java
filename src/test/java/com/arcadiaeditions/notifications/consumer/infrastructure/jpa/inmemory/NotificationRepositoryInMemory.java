package com.arcadiaeditions.notifications.consumer.infrastructure.jpa.inmemory;

import com.arcadiaeditions.notifications.consumer.core.domain.*;
import com.arcadiaeditions.notifications.consumer.core.outbound.jpa.NotificationRepository;
import java.math.*;
import java.time.*;
import java.util.*;

public class NotificationRepositoryInMemory extends InMemoryJpaRepository<Notification>
        implements NotificationRepository {

    @Override
    public Optional<Notification> findByOrderIdAndType(String orderId, NotificationType type) {
        return findByField("orderId", orderId).stream()
                .filter(notification -> notification.getType() == type)
                .findFirst();
    }
}
