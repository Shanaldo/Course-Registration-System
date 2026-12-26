-- Course Registration System - MySQL schema
-- Author: Shanaldo Carty
-- The program creates these tables itself on start-up; this file is for reference.

CREATE DATABASE IF NOT EXISTS course_registration;
USE course_registration;

-- students (each one also has a login in users)
CREATE TABLE IF NOT EXISTS students (
    student_id  CHAR(7)      PRIMARY KEY,          -- exactly 7 digits
    name        VARCHAR(100) NOT NULL,
    email       VARCHAR(150) NOT NULL UNIQUE,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- login accounts for admins and students (student username = student ID)
CREATE TABLE IF NOT EXISTS users (
    user_id              INT AUTO_INCREMENT PRIMARY KEY,
    username             VARCHAR(50)  NOT NULL UNIQUE,
    password_hash        VARCHAR(255) NOT NULL,      -- PBKDF2, salted
    role                 ENUM('ADMIN','STUDENT') NOT NULL,
    email                VARCHAR(150) NOT NULL,
    admin_level          TINYINT NULL,               -- 1 Admin, 2 Senior Admin, 3 Master Admin (admins only)
    student_id           CHAR(7) NULL UNIQUE,        -- set for students only
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    failed_attempts      INT NOT NULL DEFAULT 0,
    locked_until         DATETIME NULL,
    CONSTRAINT fk_users_student FOREIGN KEY (student_id)
        REFERENCES students(student_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS courses (
    course_id  CHAR(7)      PRIMARY KEY,             -- e.g. CMP1001
    name       VARCHAR(100) NOT NULL,
    credits    INT NOT NULL CHECK (credits >= 0),
    capacity   INT NOT NULL CHECK (capacity > 0)
);

-- a course can have many prerequisites
CREATE TABLE IF NOT EXISTS course_prerequisites (
    course_id        CHAR(7) NOT NULL,
    prerequisite_id  CHAR(7) NOT NULL,
    PRIMARY KEY (course_id, prerequisite_id),
    CONSTRAINT fk_prereq_course FOREIGN KEY (course_id)
        REFERENCES courses(course_id) ON DELETE CASCADE
    -- no foreign key on prerequisite_id: a prerequisite may be a course
    -- that will be created later
);

-- grading components (weights add up to 100 per course)
CREATE TABLE IF NOT EXISTS grading_components (
    component_id  INT AUTO_INCREMENT PRIMARY KEY,
    course_id     CHAR(7)      NOT NULL,
    name          VARCHAR(100) NOT NULL,
    weight        INT NOT NULL CHECK (weight BETWEEN 0 AND 100),
    CONSTRAINT fk_component_course FOREIGN KEY (course_id)
        REFERENCES courses(course_id) ON DELETE CASCADE
);

-- one row per registration; status says enrolled, waiting, completed, failed or dropped
CREATE TABLE IF NOT EXISTS enrollments (
    enrollment_id    INT AUTO_INCREMENT PRIMARY KEY,
    student_id       CHAR(7) NOT NULL,
    course_id        CHAR(7) NOT NULL,
    status           ENUM('ENROLLED','PRIORITY','WAITLISTED','COMPLETED','FAILED','DROPPED') NOT NULL,
    requested_at     TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    final_percentage DECIMAL(5,2) NULL,
    letter_grade     VARCHAR(2)   NULL,
    updated_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_enrollment_student FOREIGN KEY (student_id)
        REFERENCES students(student_id) ON DELETE CASCADE,
    CONSTRAINT fk_enrollment_course FOREIGN KEY (course_id)
        REFERENCES courses(course_id) ON DELETE CASCADE,
    INDEX idx_course_status (course_id, status, requested_at),
    INDEX idx_student (student_id)
);

-- removed courses and their records are kept here
CREATE TABLE IF NOT EXISTS archived_courses (
    archive_id     INT AUTO_INCREMENT PRIMARY KEY,
    course_id      CHAR(7)      NOT NULL,
    name           VARCHAR(100) NOT NULL,
    credits        INT NOT NULL,
    capacity       INT NOT NULL,
    prerequisites  VARCHAR(500) NULL,
    grading        VARCHAR(500) NULL,
    archived_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    archived_by    VARCHAR(50)  NULL
);

CREATE TABLE IF NOT EXISTS archived_enrollments (
    archived_enrollment_id INT AUTO_INCREMENT PRIMARY KEY,
    archive_id       INT NOT NULL,
    student_id       CHAR(7) NOT NULL,
    course_id        CHAR(7) NOT NULL,
    course_name      VARCHAR(100) NOT NULL,
    credits          INT NOT NULL,
    status           ENUM('ENROLLED','PRIORITY','WAITLISTED','COMPLETED','FAILED','DROPPED') NOT NULL,
    requested_at     TIMESTAMP(3) NULL,
    final_percentage DECIMAL(5,2) NULL,
    letter_grade     VARCHAR(2)   NULL,
    updated_at       TIMESTAMP NULL,
    CONSTRAINT fk_archived_course FOREIGN KEY (archive_id)
        REFERENCES archived_courses(archive_id) ON DELETE CASCADE,
    CONSTRAINT fk_archived_student FOREIGN KEY (student_id)
        REFERENCES students(student_id) ON DELETE CASCADE,
    INDEX idx_archived_student (student_id)
);

-- notifications shown to students at login
CREATE TABLE IF NOT EXISTS notifications (
    notification_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id      CHAR(7) NOT NULL,
    message         VARCHAR(500) NOT NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    seen            BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_notification_student FOREIGN KEY (student_id)
        REFERENCES students(student_id) ON DELETE CASCADE,
    INDEX idx_notification_student (student_id, seen)
);

-- password reset codes (hashed, expire after 10 minutes)
CREATE TABLE IF NOT EXISTS password_resets (
    reset_id    INT AUTO_INCREMENT PRIMARY KEY,
    user_id     INT NOT NULL,
    code_hash   VARCHAR(255) NOT NULL,
    expires_at  DATETIME NOT NULL,
    attempts    INT NOT NULL DEFAULT 0,
    used        BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_reset_user FOREIGN KEY (user_id)
        REFERENCES users(user_id) ON DELETE CASCADE
);

-- no default admin: the program asks for one on the first run
