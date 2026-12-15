-- The club id is also its dedicated org- workspace key in usr_workspace_member.
CREATE TABLE club_organization (
  id VARCHAR(80) NOT NULL PRIMARY KEY,
  name VARCHAR(80) NOT NULL,
  createdAt BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE club_recommendation (
  id VARCHAR(80) NOT NULL PRIMARY KEY,
  clubId VARCHAR(80) NOT NULL,
  releaseId VARCHAR(120) NOT NULL,
  playerId VARCHAR(90) NOT NULL,
  playerName VARCHAR(240) NOT NULL,
  sourceType VARCHAR(12) NOT NULL,
  recommenderId VARCHAR(80) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status VARCHAR(16) NOT NULL,
  createdAt BIGINT NOT NULL,
  reviewerId VARCHAR(80),
  reviewedAt BIGINT,
  INDEX ix_club_recommendations (clubId,createdAt),
  CONSTRAINT fk_club_recommendation FOREIGN KEY (clubId) REFERENCES club_organization(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
