-- liquibase formatted sql
-- Added after the release of plugin-appointment 4.0.0: they were first written in update_db_appointment_3.0.13-4.0.0.sql,
-- which a site already on 4.0.x never plays again. The preconditions read the schema, so a site that played them under their
-- former ids (3.0.13-4.0.0 file of a development version) marks them as ran.

-- changeset appointment:update_db_appointment_4.0.0-4.1.0-reservation-rule-enable.sql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:1 SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=database() AND table_name='appointment_reservation_rule' AND column_name='is_actif'
-- precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=database() AND table_name='appointment_reservation_rule' AND column_name='enable'
-- The 2.1.0 to 3.0.0 upgrade added the column is_actif to appointment_reservation_rule, while the create script and the plugin use enable:
-- on a database upgraded from 2.1.0 the typical weeks could not be read. The column keeps its values under the right name.
ALTER TABLE appointment_reservation_rule RENAME COLUMN is_actif TO enable;

-- changeset appointment:update_db_appointment_4.0.0-4.1.0-comment-notification-log.sql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=database() AND table_name='appointment_comment_notification_log'
-- The notifications of the comments, shown in the notification zone of the admin header.
CREATE TABLE IF NOT EXISTS appointment_comment_notification_log (
	id_notification INT AUTO_INCREMENT,
	notify_type VARCHAR(45) NOT NULL,
	id_form INT DEFAULT 0 NOT NULL,
	id_comment INT DEFAULT 0 NOT NULL,
	comment LONG VARCHAR,
	comment_user_creator VARCHAR(255),
	starting_validity_date DATE,
	ending_validity_date DATE,
	date_notification TIMESTAMP NOT NULL,
	PRIMARY KEY (id_notification),
	CONSTRAINT fk_appointment_comment_notification_log FOREIGN KEY (id_form) REFERENCES appointment_form (id_form)
);
CREATE INDEX idx_appointment_comment_notification_log_date ON appointment_comment_notification_log (date_notification);

-- changeset appointment:update_db_appointment_4.0.0-4.1.0-comment-notification-read.sql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=database() AND table_name='appointment_comment_notification_read'
-- The comment notifications each admin user has read: they are no longer shown to him.
CREATE TABLE IF NOT EXISTS appointment_comment_notification_read (
	id_notification INT NOT NULL,
	id_user INT NOT NULL,
	PRIMARY KEY (id_notification, id_user),
	CONSTRAINT fk_appointment_comment_notification_read FOREIGN KEY (id_notification) REFERENCES appointment_comment_notification_log (id_notification)
);

-- changeset appointment:update_db_appointment_4.0.0-4.1.0-slot-hold.sql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:1 SELECT COUNT(*) FROM appointment_slot_hold WHERE 1 = 0
-- The places of slots held while a booking form is filled in (LUT-32854): one row per session token and slot, counted by the
-- potential remaining places of the slot until expires_at (epoch milliseconds of the JVM). No foreign key to appointment_slot: the
-- holds are written under the lock of their slot and deleted with it. The precondition needs no information_schema (MySQL, MariaDB,
-- PostgreSQL, HSQLDB): it fails (MARK_RAN) when the table exists, it errors (the changeset runs) when it does not.
-- The column nb_potential_remaining_places of appointment_slot is no longer maintained: the potential remaining places are computed
-- when the slots are read (nb_remaining_places minus the places held).
CREATE TABLE IF NOT EXISTS appointment_slot_hold (
	id INT AUTO_INCREMENT,
	id_slot INT NOT NULL,
	nb_places INT DEFAULT 0 NOT NULL,
	token VARCHAR(64) NOT NULL,
	user_key VARCHAR(255) DEFAULT NULL,
	client_ip VARCHAR(64) DEFAULT NULL,
	expires_at BIGINT NOT NULL,
	PRIMARY KEY (id)
);
CREATE INDEX idx_appointment_slot_hold_slot_expires ON appointment_slot_hold (id_slot, expires_at);
CREATE INDEX idx_appointment_slot_hold_token ON appointment_slot_hold (token);
CREATE INDEX idx_appointment_slot_hold_user_key ON appointment_slot_hold (user_key);

-- changeset appointment:update_db_appointment_4.0.0-4.1.0-response-index.sql dbms:mariadb,mysql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = database() AND table_name = 'appointment_appointment_response' AND index_name = 'idx_appointment_appointment_response_id_response'
-- The answers of an appointment are deleted by id_response: without an index, each deletion locked the answers of the other appointments.
CREATE INDEX idx_appointment_appointment_response_id_response ON appointment_appointment_response (id_response);

-- changeset appointment:update_db_appointment_4.0.0-4.1.0-response-index-postgreSQL.sql dbms:postgresql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_appointment_appointment_response_id_response'
CREATE INDEX idx_appointment_appointment_response_id_response ON appointment_appointment_response (id_response);
