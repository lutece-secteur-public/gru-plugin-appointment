-- liquibase formatted sql
--
-- Brings a database of the released 4.1.0 to 4.2.0. These changes were first written in update_db_appointment_4.0.0-4.1.0.sql, after 4.1.0
-- was built: a database already at 4.1.0 never runs a script whose target is 4.1.0. Each changeset is guarded on the state of the schema: a
-- database that already has the change marks it as ran.
--

-- changeset appointment:update_db_appointment_4.1.0-4.2.0-slot-hold.sql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:1 SELECT COUNT(*) FROM appointment_slot_hold WHERE 1 = 0
-- comment formerly update_db_appointment_4.0.0-4.1.0-slot-hold.sql
-- The places of slots held while a booking form is filled in (LUT-32854): one row per session token and slot, counted by the
-- potential remaining places of the slot until expires_at (epoch milliseconds of the JVM). No foreign key to appointment_slot: the
-- holds are written under the lock of their slot and deleted with it. The precondition needs no information_schema (MySQL, MariaDB,
-- PostgreSQL, HSQLDB): it fails (MARK_RAN) when the table exists, it errors (the block runs) when it does not.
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

-- changeset appointment:update_db_appointment_4.1.0-4.2.0-response-index.sql dbms:mariadb,mysql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema = database() AND table_name = 'appointment_appointment_response' AND index_name = 'idx_appointment_appointment_response_id_response'
-- comment formerly update_db_appointment_4.0.0-4.1.0-response-index.sql
-- The answers of an appointment are deleted by id_response: without an index, each deletion locked the answers of the other appointments.
CREATE INDEX idx_appointment_appointment_response_id_response ON appointment_appointment_response (id_response);

-- changeset appointment:update_db_appointment_4.1.0-4.2.0-response-index-postgreSQL.sql dbms:postgresql
-- preconditions onFail:MARK_RAN onError:WARN
-- precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_appointment_appointment_response_id_response'
-- comment formerly update_db_appointment_4.0.0-4.1.0-response-index-postgreSQL.sql
CREATE INDEX idx_appointment_appointment_response_id_response ON appointment_appointment_response (id_response);

-- changeset appointment:update_db_appointment_4.1.0-4.2.0.sql-postgresql dbms:postgresql
-- comment guarded copy of update_db_appointment_3.0.13-4.0.0.sql-postgresql, which stays in its script and which the released 4.0.0 and 4.1.0 did not have: with liquibase.failOnError=false, a PostgreSQL database went through these versions without these changes. No guard is needed: each statement can be played again, and changes only the values that were shipped
-- The coordinates of a form location keep the precision of the address service (FLOAT rounded them to about 5 m).
ALTER TABLE appointment_localization ALTER COLUMN longitude TYPE DOUBLE PRECISION, ALTER COLUMN longitude DROP DEFAULT, ALTER COLUMN longitude DROP NOT NULL;
ALTER TABLE appointment_localization ALTER COLUMN latitude TYPE DOUBLE PRECISION, ALTER COLUMN latitude DROP DEFAULT, ALTER COLUMN latitude DROP NOT NULL;
-- The default sender of the comment notifications was misspelt; a sender an administrator changed is kept.
UPDATE appointment_comment_notification_cf SET sender_name = 'noreply' WHERE sender_name = 'noreplay';
-- The group entry type named a Font Awesome icon the Tabler theme does not carry: the button showed no icon.
UPDATE genatt_entry_type SET icon_name = 'indent-increase' WHERE class_name = 'appointment.entryTypeGroup' AND icon_name = 'indent';
-- The shipped titles of the slot list templates missed their accents; a title an administrator changed is kept.
UPDATE appointment_calendar_template SET title = 'Liste des créneaux disponibles' WHERE id_calendar_template = 3 AND title = 'Liste des creneaux disponibles';
UPDATE appointment_calendar_template SET title = 'Liste des créneaux disponibles jours ouverts' WHERE id_calendar_template = 4 AND title = 'Liste des creneaux disponibles jours ouverts';
UPDATE appointment_calendar_template SET title = 'Liste des créneaux disponibles regroupés', description = 'Liste des créneaux disponibles regroupés' WHERE id_calendar_template = 5 AND title = 'Liste des creneaux disponible regroupés';
-- The comment management feature showed its name as its description.
UPDATE core_admin_right SET description = 'appointment.adminFeature.manageComment.description' WHERE id_right = 'APPOINTMENT_COMMENT_MANAGEMENT' AND description = 'appointment.adminFeature.manageComment.name';
