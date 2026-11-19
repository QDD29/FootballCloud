CREATE TABLE meta_sync_settings (
 id VARCHAR(20) NOT NULL PRIMARY KEY, enabled BIT NOT NULL, autoPublish BIT NOT NULL,
 times VARCHAR(100) NOT NULL, timeZone VARCHAR(60) NOT NULL, reviewMinutes INT NOT NULL,
 nextRunAt BIGINT NOT NULL, lastCheckedAt BIGINT NOT NULL, lastSuccessAt BIGINT NOT NULL,
 runningId VARCHAR(80), overridesJson LONGTEXT, version BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO meta_sync_settings VALUES ('football',1,1,'04:00','Asia/Shanghai',10,0,0,0,NULL,'{}',0);
CREATE TABLE meta_sync_run (
 id VARCHAR(80) NOT NULL PRIMARY KEY, status VARCHAR(24) NOT NULL,
 createdBy VARCHAR(80), releaseId VARCHAR(80), baseReleaseId VARCHAR(80), parentId VARCHAR(80),
 sourceHash VARCHAR(64), message VARCHAR(500), payloadJson LONGTEXT, sourceJson LONGTEXT, changesJson LONGTEXT,
 startedAt BIGINT NOT NULL, finishedAt BIGINT NOT NULL, publishAt BIGINT NOT NULL,
 completedPlayers INT NOT NULL, totalPlayers INT NOT NULL, held BIT NOT NULL, version BIGINT NOT NULL,
 INDEX ix_sync_due(status,publishAt), INDEX ix_sync_started(startedAt)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
