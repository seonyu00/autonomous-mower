package com.autonomousmower.history.repository;

import com.autonomousmower.history.entity.AutonomousRun;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.time.Instant;

public interface AutonomousRunRepository extends JpaRepository<AutonomousRun, UUID> {
    @Query("""
            select r from AutonomousRun r where r.robotId = :robotId
              and (cast(:toTime as instant) is null or r.startedAt <= :toTime)
              and (cast(:fromTime as instant) is null or r.endedAt is null or r.endedAt >= :fromTime)
            order by r.startedAt desc
            """)
    List<AutonomousRun> findOverlapping(String robotId, Instant fromTime, Instant toTime);

    // 호출자는 같은 트랜잭션에서 작업 행을 먼저 잠근다. 측정 시각은 재생 순서에만 사용한다.
    @Modifying
    @Query(value = """
            insert into autonomous_run_position(run_id, measured_at, latitude, longitude, position_index)
            select :runId, :measuredAt, :latitude, :longitude, coalesce(max(position_index), -1) + 1
            from autonomous_run_position where run_id = :runId
            on conflict (run_id, measured_at) do nothing
            """, nativeQuery = true)
    int appendPosition(UUID runId, Instant measuredAt, Double latitude, Double longitude);

    @Query(value = """
            select exists(select 1 from autonomous_run_position
                where run_id = :runId and measured_at = :measuredAt
                  and latitude is not distinct from :latitude and longitude is not distinct from :longitude)
            """, nativeQuery = true)
    boolean matchesPosition(UUID runId, Instant measuredAt, Double latitude, Double longitude);
}
