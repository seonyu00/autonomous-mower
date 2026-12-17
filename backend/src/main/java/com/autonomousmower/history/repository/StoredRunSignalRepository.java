package com.autonomousmower.history.repository;

import java.util.*;
import com.autonomousmower.history.entity.StoredRunSignal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StoredRunSignalRepository extends JpaRepository<StoredRunSignal, UUID> {
    // 일반 실행 계획에서도 인덱스의 양 끝만 확인한다. 둘 다 같은 로봇이면 중간 값도 같다.
    @Query(value = """
            select exists(select 1 from stored_run_signal where run_id = :runId and conflict)
                or coalesce((select min(robot_id) <> :robotId or max(robot_id) <> :robotId
                             from stored_run_signal where run_id = :runId), false)
            """, nativeQuery = true)
    boolean hasConflictOrDifferentRobot(UUID runId, String robotId);
    List<StoredRunSignal> findByRunIdOrderByObservedAtAsc(UUID runId);
    @Query("""
            select s from StoredRunSignal s where s.robotId = :robotId
              and (not exists (select r.id from AutonomousRun r where r.id = s.runId)
                   or s.runId in (select c.runId from StoredRunSignal c where c.robotId = :robotId and c.conflict = true))
            order by s.observedAt
            """)
    List<StoredRunSignal> findPendingOrConflicting(String robotId);
}
