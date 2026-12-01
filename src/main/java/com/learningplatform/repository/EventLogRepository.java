package com.learningplatform.repository;

import com.learningplatform.domain.EventLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventLogRepository extends JpaRepository<EventLog, Long> {

    List<EventLog> findTop50ByOrderByEventDateDesc();
}