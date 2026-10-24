-- The project migration tool records exact file checksums and refuses changed/repeated DDL.
CREATE TABLE IF NOT EXISTS meta_schema_migration (
 filename VARCHAR(180) NOT NULL PRIMARY KEY,
 checksum VARCHAR(64) NOT NULL,
 appliedAt BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
