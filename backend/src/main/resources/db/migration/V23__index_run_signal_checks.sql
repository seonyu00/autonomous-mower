-- 같은 작업 안에서 다음 저장 순번을 찾고 중복 순번을 차단한다.
CREATE UNIQUE INDEX uq_run_position_index ON autonomous_run_position (run_id, position_index);
CREATE INDEX idx_run_signal_conflict ON stored_run_signal (run_id) WHERE conflict;
CREATE INDEX idx_run_signal_owner ON stored_run_signal (run_id, robot_id);
