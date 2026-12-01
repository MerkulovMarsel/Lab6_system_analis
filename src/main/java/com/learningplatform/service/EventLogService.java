package com.learningplatform.service;

import com.learningplatform.domain.EventLog;
import com.learningplatform.domain.EventType;
import com.learningplatform.domain.User;
import com.learningplatform.repository.EventLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes events into the journal (spec, item 12). */
@Service
@RequiredArgsConstructor
public class EventLogService {

    private final EventLogRepository eventLogRepository;

    /**
     * A separate transaction (REQUIRES_NEW): the event is saved even if the
     * main operation fails (e.g. ACCESS_DENIED — the journal entry survives
     * the rollback of the access attempt).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(User user, EventType type, String details) {
        eventLogRepository.save(new EventLog(user, type, details));
    }
}