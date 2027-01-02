ALTER TABLE users ALTER COLUMN preferred_ai_model SET DEFAULT 'gemini-3.5-flash-lite';
UPDATE users SET preferred_ai_model = 'gemini-3.5-flash-lite' WHERE preferred_ai_model IN ('gemini-3.8-flash', 'gemini-2.5-flash', 'gemini-2.0-flash');
