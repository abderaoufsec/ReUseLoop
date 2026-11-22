INSERT INTO users (email, password_hash, full_name, role, status, department)
VALUES
  ('owner@test.edu', 'pbkdf2-sha256$10000$Udl4yAnIL_DaHvg53fXXQw$VfcX2fbBlvbftBTNNi9CVQGvGIUnlhHj7of2bGfppBs', 'Owner Student', 'student', 'active', 'Computer Science'),
  ('staff@test.edu', 'pbkdf2-sha256$10000$v84X9FSDc48B7zkL4ssTCA$gMXepOzs4dK0O-dH_2B_37EpHyvAo7HEbOXRCEjxZkA', 'Staff User', 'department_staff', 'active', 'Computer Science'),
  ('admin@test.edu', 'pbkdf2-sha256$10000$jYvE4LvQIq3krQQpSL-hgg$Q9AAkwUymXyDPp2zV6WEdYemLO1sK_gGg2lRJJvwEPo', 'Admin User', 'admin', 'active', NULL)
ON CONFLICT (email) DO UPDATE SET password_hash = EXCLUDED.password_hash, role = EXCLUDED.role, status = 'active';
SELECT email, role, status FROM users WHERE email IN ('owner@test.edu','staff@test.edu','admin@test.edu') ORDER BY email;
