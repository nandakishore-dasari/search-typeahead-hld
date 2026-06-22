-- Database schema for Search Typeahead HLD System

-- Main search queries table storing cumulative historical search counts
CREATE TABLE IF NOT EXISTS search_query (
    id BIGSERIAL PRIMARY KEY,
    query VARCHAR(255) NOT NULL UNIQUE,
    search_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexing for fast search prefix lookups
CREATE INDEX IF NOT EXISTS idx_search_query_query ON search_query(query);
-- Indexing for fast retrieval of top search results ranked by popularity
CREATE INDEX IF NOT EXISTS idx_search_query_count ON search_query(search_count DESC);

-- Activity table storing timestamped logs of searches for calculating recent velocity (trending)
CREATE TABLE IF NOT EXISTS search_activity (
    id BIGSERIAL PRIMARY KEY,
    query VARCHAR(255) NOT NULL,
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexing for query-specific activity counts
CREATE INDEX IF NOT EXISTS idx_search_activity_query ON search_activity(query);
-- Indexing for cleaning up older activities (pruning) and fetching records in the last 24 hours
CREATE INDEX IF NOT EXISTS idx_search_activity_timestamp ON search_activity(timestamp DESC);
