ALTER TABLE code_analyses ADD COLUMN IF NOT EXISTS input_tokens INT;
ALTER TABLE code_analyses ADD COLUMN IF NOT EXISTS output_tokens INT;
ALTER TABLE code_analyses ADD COLUMN IF NOT EXISTS total_tokens INT;
