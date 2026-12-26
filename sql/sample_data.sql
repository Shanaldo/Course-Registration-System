-- optional demo courses (add students through the program so they get a login)
USE course_registration;

INSERT INTO courses (course_id, name, credits, capacity) VALUES
('CMP1001', 'Programming One', 4, 30),
('CMP1002', 'Programming Two', 4, 2),
('CMP2001', 'Data Structures', 4, 25),
('CMP3001', 'Database Systems', 3, 25),
('MTH1001', 'Discrete Mathematics', 3, 40);

INSERT INTO course_prerequisites (course_id, prerequisite_id) VALUES
('CMP1002', 'CMP1001'),
('CMP2001', 'CMP1002'),
('CMP2001', 'MTH1001'),
('CMP3001', 'CMP1002');

INSERT INTO grading_components (course_id, name, weight) VALUES
('CMP1001', 'Coursework', 40), ('CMP1001', 'Final Exam', 60),
('CMP1002', 'Labs', 20), ('CMP1002', 'Project', 30), ('CMP1002', 'Final Exam', 50),
('CMP2001', 'Test 1', 15), ('CMP2001', 'Test 2', 15), ('CMP2001', 'Final Exam', 70),
('CMP3001', 'Group Project', 40), ('CMP3001', 'Final Exam', 60),
('MTH1001', 'Quizzes', 30), ('MTH1001', 'Final Exam', 70);
