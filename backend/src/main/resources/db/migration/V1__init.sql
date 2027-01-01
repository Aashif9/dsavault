-- DSA Vault Initial PostgreSQL Schema

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    api_token_hash VARCHAR(128) UNIQUE,
    api_token_prefix VARCHAR(16),
    preferred_ai_model VARCHAR(80) NOT NULL DEFAULT 'gemini-2.5-flash',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE leetcode_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    username VARCHAR(100) NOT NULL,
    profile_url VARCHAR(500) NOT NULL,
    total_solved INT NOT NULL DEFAULT 0,
    easy_solved INT NOT NULL DEFAULT 0,
    medium_solved INT NOT NULL DEFAULT 0,
    hard_solved INT NOT NULL DEFAULT 0,
    last_synced_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_leetcode_profile_user_username UNIQUE (user_id, username)
);

CREATE TABLE problems (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    leetcode_id INT,
    title VARCHAR(300) NOT NULL,
    title_slug VARCHAR(300) NOT NULL,
    url VARCHAR(500) NOT NULL,
    difficulty VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN',
    primary_submission_id UUID,
    revision_status VARCHAR(30) NOT NULL DEFAULT 'NOT_REVISED',
    is_bookmarked BOOLEAN NOT NULL DEFAULT FALSE,
    is_difficult BOOLEAN NOT NULL DEFAULT FALSE,
    revision_count INT NOT NULL DEFAULT 0,
    last_revised_at TIMESTAMPTZ,
    next_revision_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_problem_user_slug UNIQUE (user_id, title_slug)
);

CREATE INDEX idx_problems_user_status ON problems(user_id, revision_status);
CREATE INDEX idx_problems_user_difficulty ON problems(user_id, difficulty);
CREATE INDEX idx_problems_user_next_rev ON problems(user_id, next_revision_at);

CREATE TABLE submissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    problem_id UUID NOT NULL REFERENCES problems(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    leetcode_submission_id VARCHAR(80) NOT NULL,
    language VARCHAR(40) NOT NULL DEFAULT 'java',
    status VARCHAR(40) NOT NULL DEFAULT 'Accepted',
    runtime VARCHAR(60),
    memory VARCHAR(60),
    source_code TEXT,
    code_hash VARCHAR(64),
    submitted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_submission_user_lc_id UNIQUE (user_id, leetcode_submission_id)
);

CREATE INDEX idx_submissions_problem ON submissions(problem_id);
CREATE INDEX idx_submissions_code_hash ON submissions(code_hash);

ALTER TABLE problems
    ADD CONSTRAINT fk_problems_primary_submission
    FOREIGN KEY (primary_submission_id) REFERENCES submissions(id) ON DELETE SET NULL;

CREATE TABLE code_analyses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id UUID NOT NULL REFERENCES submissions(id) ON DELETE CASCADE,
    problem_id UUID NOT NULL REFERENCES problems(id) ON DELETE CASCADE,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    ai_model VARCHAR(80),
    analysis_version INT NOT NULL DEFAULT 1,
    problem_understanding TEXT,
    detected_approach VARCHAR(150),
    secondary_technique VARCHAR(150),
    data_structures_used TEXT,
    dsa_pattern VARCHAR(150),
    intuition TEXT,
    step_by_step TEXT,
    why_it_works TEXT,
    brute_force TEXT,
    optimized_approach TEXT,
    time_complexity VARCHAR(120),
    time_complexity_explanation TEXT,
    space_complexity VARCHAR(120),
    space_complexity_explanation TEXT,
    edge_cases TEXT,
    code_walkthrough TEXT,
    common_mistakes TEXT,
    revision_summary TEXT,
    related_patterns TEXT,
    error_message TEXT,
    analyzed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_code_analyses_submission ON code_analyses(submission_id);
CREATE INDEX idx_code_analyses_problem ON code_analyses(problem_id);
CREATE INDEX idx_code_analyses_status ON code_analyses(status);
CREATE INDEX idx_code_analyses_pattern ON code_analyses(dsa_pattern);

CREATE TABLE topics (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL UNIQUE,
    slug VARCHAR(100) NOT NULL UNIQUE,
    description TEXT,
    when_to_use TEXT,
    how_to_recognize TEXT
);

CREATE TABLE problem_topics (
    problem_id UUID NOT NULL REFERENCES problems(id) ON DELETE CASCADE,
    topic_id UUID NOT NULL REFERENCES topics(id) ON DELETE CASCADE,
    source VARCHAR(20) NOT NULL DEFAULT 'AI',
    PRIMARY KEY (problem_id, topic_id)
);

CREATE TABLE revision_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    problem_id UUID NOT NULL REFERENCES problems(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status VARCHAR(30) NOT NULL,
    notes TEXT,
    revised_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_revision_records_problem ON revision_records(problem_id);

CREATE TABLE personal_notes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    problem_id UUID NOT NULL REFERENCES problems(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    content TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_personal_note_problem_user UNIQUE (problem_id, user_id)
);

CREATE TABLE revision_collections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(150) NOT NULL,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_revision_collection_user_name UNIQUE (user_id, name)
);

CREATE TABLE revision_collection_items (
    collection_id UUID NOT NULL REFERENCES revision_collections(id) ON DELETE CASCADE,
    problem_id UUID NOT NULL REFERENCES problems(id) ON DELETE CASCADE,
    added_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (collection_id, problem_id)
);

CREATE TABLE import_jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    leetcode_username VARCHAR(100),
    source_type VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    profile_verified BOOLEAN NOT NULL DEFAULT FALSE,
    problems_discovered INT NOT NULL DEFAULT 0,
    submissions_discovered INT NOT NULL DEFAULT 0,
    codes_extracted INT NOT NULL DEFAULT 0,
    analyses_completed INT NOT NULL DEFAULT 0,
    analyses_failed INT NOT NULL DEFAULT 0,
    error_message TEXT,
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ
);

CREATE INDEX idx_import_jobs_user ON import_jobs(user_id, started_at DESC);

CREATE TABLE import_job_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    import_job_id UUID NOT NULL REFERENCES import_jobs(id) ON DELETE CASCADE,
    problem_slug VARCHAR(300) NOT NULL,
    leetcode_submission_id VARCHAR(80),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE export_jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    export_type VARCHAR(40) NOT NULL,
    filter_summary VARCHAR(500),
    problem_count INT NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'COMPLETED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
