-- Migration: Add reading duration and completed book counters to existing D1 users table
ALTER TABLE users ADD COLUMN read_minutes INTEGER DEFAULT 0;
ALTER TABLE users ADD COLUMN books_read INTEGER DEFAULT 0;
