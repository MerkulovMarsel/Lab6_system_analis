package com.learningplatform.repository;

import com.learningplatform.domain.SubscriptionHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionHistoryRepository extends JpaRepository<SubscriptionHistory, Long> {

    List<SubscriptionHistory> findBySubscriptionIdOrderByChangedAtAsc(Long subscriptionId);
}