-- Performance indexes for user-scoped queries added after the initial schema.
-- Every table is queried per user; these cover the filters used by the services.

CREATE INDEX idx_notifications_user_read_sched ON notifications(user_id, is_read, scheduled_at);
CREATE INDEX idx_push_subscriptions_user ON push_subscriptions(user_id);
CREATE INDEX idx_savings_contrib_goal ON savings_contributions(goal_id);
CREATE INDEX idx_reading_logs_user_date ON reading_logs(user_id, log_date);
CREATE INDEX idx_practice_sessions_user_date ON practice_sessions(user_id, session_date);
CREATE INDEX idx_learning_sessions_user_date ON learning_sessions(user_id, session_date);
CREATE INDEX idx_focus_sessions_user_start ON focus_sessions(user_id, start_at);
CREATE INDEX idx_personal_care_tasks_user ON personal_care_tasks(user_id);
CREATE INDEX idx_academic_exams_subject ON academic_exams(subject_id);
CREATE INDEX idx_assignments_user_due ON academic_assignments(user_id, due_date);
CREATE INDEX idx_books_user ON books(user_id);
CREATE INDEX idx_social_commitments_user_date ON social_commitments(user_id, event_date);
