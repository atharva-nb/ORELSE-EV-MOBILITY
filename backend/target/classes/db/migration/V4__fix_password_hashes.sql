-- ============================================================================
-- V4: Update user password hashes to valid BCrypt hash for 'password123'
-- ============================================================================

UPDATE users 
SET password_hash = '$2a$10$5A8h0fmUvRSEYBmLDUgqWOobulRf3g5Ws/d4nS4bA99qh6efQKWna';
