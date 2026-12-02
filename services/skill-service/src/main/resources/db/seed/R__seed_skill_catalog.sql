-- Fixed starter catalog for the Skill service (BE-025). Loaded when skill.catalog-seed.enabled=true: the
-- default in application.yml (every environment), false in the test profile. Admins can still add, rename or
-- deactivate entries through the API; this file never overwrites their changes.
--
-- Repeatable migration: Flyway re-runs it when this file changes, so every statement is idempotent.
-- Fixed ids so the frontend, Newman tests and other services can use the same subject/grade on every machine:
--   subjects 00000000-0000-4000-a000-0000000001xx, grades ...2xx, skills ...3xx.
-- ON CONFLICT DO NOTHING never overwrites rows an admin created or edited (same code = kept as is).

INSERT INTO subjects (id, code, name, description, status) VALUES
    ('00000000-0000-4000-a000-000000000101', 'MATH',        'Toán',      'Toán học phổ thông',               'ACTIVE'),
    ('00000000-0000-4000-a000-000000000102', 'LITERATURE',  'Ngữ văn',   'Ngữ văn phổ thông',                'ACTIVE'),
    ('00000000-0000-4000-a000-000000000103', 'ENGLISH',     'Tiếng Anh', 'Tiếng Anh phổ thông và giao tiếp', 'ACTIVE'),
    ('00000000-0000-4000-a000-000000000104', 'PHYSICS',     'Vật lý',    'Vật lý phổ thông',                 'ACTIVE'),
    ('00000000-0000-4000-a000-000000000105', 'CHEMISTRY',   'Hóa học',   'Hóa học phổ thông',                'ACTIVE'),
    ('00000000-0000-4000-a000-000000000106', 'BIOLOGY',     'Sinh học',  'Sinh học phổ thông',               'ACTIVE'),
    ('00000000-0000-4000-a000-000000000107', 'HISTORY',     'Lịch sử',   'Lịch sử phổ thông',                'ACTIVE'),
    ('00000000-0000-4000-a000-000000000108', 'GEOGRAPHY',   'Địa lý',    'Địa lý phổ thông',                 'ACTIVE'),
    ('00000000-0000-4000-a000-000000000109', 'INFORMATICS', 'Tin học',   'Tin học và lập trình',             'ACTIVE'),
    ('00000000-0000-4000-a000-000000000110', 'IELTS',       'IELTS',     'Luyện thi chứng chỉ IELTS',        'ACTIVE')
ON CONFLICT DO NOTHING;

INSERT INTO grades (id, code, name, status, sort_order) VALUES
    ('00000000-0000-4000-a000-000000000201', 'GRADE_1',       'Lớp 1',        'ACTIVE', 1),
    ('00000000-0000-4000-a000-000000000202', 'GRADE_2',       'Lớp 2',        'ACTIVE', 2),
    ('00000000-0000-4000-a000-000000000203', 'GRADE_3',       'Lớp 3',        'ACTIVE', 3),
    ('00000000-0000-4000-a000-000000000204', 'GRADE_4',       'Lớp 4',        'ACTIVE', 4),
    ('00000000-0000-4000-a000-000000000205', 'GRADE_5',       'Lớp 5',        'ACTIVE', 5),
    ('00000000-0000-4000-a000-000000000206', 'GRADE_6',       'Lớp 6',        'ACTIVE', 6),
    ('00000000-0000-4000-a000-000000000207', 'GRADE_7',       'Lớp 7',        'ACTIVE', 7),
    ('00000000-0000-4000-a000-000000000208', 'GRADE_8',       'Lớp 8',        'ACTIVE', 8),
    ('00000000-0000-4000-a000-000000000209', 'GRADE_9',       'Lớp 9',        'ACTIVE', 9),
    ('00000000-0000-4000-a000-000000000210', 'GRADE_10',      'Lớp 10',       'ACTIVE', 10),
    ('00000000-0000-4000-a000-000000000211', 'GRADE_11',      'Lớp 11',       'ACTIVE', 11),
    ('00000000-0000-4000-a000-000000000212', 'GRADE_12',      'Lớp 12',       'ACTIVE', 12),
    ('00000000-0000-4000-a000-000000000213', 'UNIVERSITY',    'Đại học',      'ACTIVE', 13),
    ('00000000-0000-4000-a000-000000000214', 'WORKING_ADULT', 'Người đi làm', 'ACTIVE', 14)
ON CONFLICT DO NOTHING;

INSERT INTO skills (id, name, description, status) VALUES
    ('00000000-0000-4000-a000-000000000301', 'Luyện thi THPT Quốc gia', 'Ôn thi tốt nghiệp THPT',        'ACTIVE'),
    ('00000000-0000-4000-a000-000000000302', 'Luyện thi vào lớp 10',    'Ôn thi tuyển sinh lớp 10',      'ACTIVE'),
    ('00000000-0000-4000-a000-000000000303', 'Bồi dưỡng học sinh giỏi', 'Ôn thi học sinh giỏi các cấp',  'ACTIVE'),
    ('00000000-0000-4000-a000-000000000304', 'IELTS Speaking',          'Kỹ năng nói IELTS',             'ACTIVE'),
    ('00000000-0000-4000-a000-000000000305', 'IELTS Writing',           'Kỹ năng viết IELTS',            'ACTIVE'),
    ('00000000-0000-4000-a000-000000000306', 'Lập trình cơ bản',        'Nhập môn lập trình',            'ACTIVE')
ON CONFLICT DO NOTHING;

-- Links use subject codes, so they also work when an admin created the subject with another id.
INSERT INTO subject_skills (subject_id, skill_id)
SELECT s.id, k.id::uuid
FROM (VALUES
        ('MATH',        '00000000-0000-4000-a000-000000000301'),
        ('LITERATURE',  '00000000-0000-4000-a000-000000000301'),
        ('ENGLISH',     '00000000-0000-4000-a000-000000000301'),
        ('PHYSICS',     '00000000-0000-4000-a000-000000000301'),
        ('CHEMISTRY',   '00000000-0000-4000-a000-000000000301'),
        ('BIOLOGY',     '00000000-0000-4000-a000-000000000301'),
        ('MATH',        '00000000-0000-4000-a000-000000000302'),
        ('LITERATURE',  '00000000-0000-4000-a000-000000000302'),
        ('ENGLISH',     '00000000-0000-4000-a000-000000000302'),
        ('MATH',        '00000000-0000-4000-a000-000000000303'),
        ('PHYSICS',     '00000000-0000-4000-a000-000000000303'),
        ('CHEMISTRY',   '00000000-0000-4000-a000-000000000303'),
        ('IELTS',       '00000000-0000-4000-a000-000000000304'),
        ('IELTS',       '00000000-0000-4000-a000-000000000305'),
        ('INFORMATICS', '00000000-0000-4000-a000-000000000306')
     ) AS link(subject_code, skill_id)
JOIN subjects s ON s.code = link.subject_code
JOIN (SELECT id FROM skills) k ON k.id = link.skill_id::uuid
ON CONFLICT DO NOTHING;
