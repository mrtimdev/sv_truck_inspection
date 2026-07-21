-- Backfill historical entry status snapshots for oils and fats reports.
-- Database: MySQL 8.0+ (uses LAG window functions).
--
-- Prerequisites:
--   1. Take a full database backup.
--   2. Start the application once so Hibernate creates entry_status and
--      entry_km_balance, or add those columns before running this script.
--   3. Run this entire script in one database session because it uses
--      temporary tables.
--
-- Safety defaults:
--   @apply_changes = 0       -> preview only; no report rows are updated.
--   @include_first_reports = 0 -> skip the first report for every truck because
--                                 no earlier report exists to prove its status.
--
-- After reviewing the preview, set @apply_changes to 1 and rerun the script.
-- Set @include_first_reports to 1 only if you accept the stored service interval
-- minus current_km as the best available estimate for each truck's first row.

SET @apply_changes := 0;
SET @include_first_reports := 0;

-- A permanent audit table keeps the original values and the calculation inputs.
-- INSERT IGNORE ensures rerunning the script never replaces the first backup.
CREATE TABLE IF NOT EXISTS maintenance_entry_status_backfill_audit (
    report_type VARCHAR(10) NOT NULL,
    report_id BIGINT NOT NULL,
    truck_id BIGINT NOT NULL,
    report_date DATE NOT NULL,
    previous_report_id BIGINT NULL,
    previous_next_range DOUBLE NULL,
    current_km DOUBLE NULL,
    service_interval DOUBLE NULL,
    scheduled_threshold DOUBLE NOT NULL,
    calculation_source VARCHAR(30) NOT NULL,
    original_entry_km_balance DOUBLE NULL,
    original_entry_status VARCHAR(30) NULL,
    calculated_entry_km_balance DOUBLE NOT NULL,
    calculated_entry_status VARCHAR(30) NOT NULL,
    backed_up_at DATETIME(6) NOT NULL,
    applied_at DATETIME(6) NULL,
    PRIMARY KEY (report_type, report_id),
    KEY idx_status_backfill_truck (report_type, truck_id),
    KEY idx_status_backfill_applied (applied_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

DROP TEMPORARY TABLE IF EXISTS tmp_oils_entry_status_backfill;

CREATE TEMPORARY TABLE tmp_oils_entry_status_backfill AS
SELECT
    balance.report_id,
    balance.truck_id,
    balance.report_date,
    balance.previous_report_id,
    balance.previous_next_range,
    balance.current_km,
    balance.service_interval,
    500.0 AS scheduled_threshold,
    CASE
        WHEN balance.previous_report_id IS NULL THEN 'FIRST_REPORT_ESTIMATE'
        ELSE 'PREVIOUS_REPORT'
    END AS calculation_source,
    balance.original_entry_km_balance,
    balance.original_entry_status,
    balance.calculated_entry_km_balance,
    CASE
        WHEN balance.calculated_entry_km_balance < 0 THEN 'OVERDUE'
        WHEN balance.calculated_entry_km_balance = 500.0 THEN 'SCHEDULED'
        WHEN balance.calculated_entry_km_balance < 500.0 THEN 'PENDING'
        ELSE 'NOT_CHANGED'
    END AS calculated_entry_status
FROM (
    SELECT
        ordered.report_id,
        ordered.truck_id,
        ordered.report_date,
        ordered.previous_report_id,
        ordered.previous_next_range,
        ordered.current_km,
        ordered.service_interval,
        ordered.original_entry_km_balance,
        ordered.original_entry_status,
        ROUND(
            COALESCE(ordered.previous_next_range, ordered.service_interval)
            - ordered.current_km,
            2
        ) AS calculated_entry_km_balance
    FROM (
        SELECT
            r.id AS report_id,
            r.truck_id,
            r.`date` AS report_date,
            r.current_km,
            r.km_for_oils_shoot AS service_interval,
            r.entry_km_balance AS original_entry_km_balance,
            r.entry_status AS original_entry_status,
            LAG(r.id) OVER (
                PARTITION BY r.truck_id
                ORDER BY r.`date`, COALESCE(r.created_at, '1000-01-01 00:00:00'), r.id
            ) AS previous_report_id,
            LAG(r.next_range) OVER (
                PARTITION BY r.truck_id
                ORDER BY r.`date`, COALESCE(r.created_at, '1000-01-01 00:00:00'), r.id
            ) AS previous_next_range
        FROM truck_oils_reports r
    ) ordered
    WHERE ordered.original_entry_status IS NULL
       OR ordered.original_entry_km_balance IS NULL
) balance
WHERE balance.calculated_entry_km_balance IS NOT NULL;

DROP TEMPORARY TABLE IF EXISTS tmp_fats_entry_status_backfill;

CREATE TEMPORARY TABLE tmp_fats_entry_status_backfill AS
SELECT
    thresholded.report_id,
    thresholded.truck_id,
    thresholded.report_date,
    thresholded.previous_report_id,
    thresholded.previous_next_range,
    thresholded.current_km,
    thresholded.service_interval,
    thresholded.scheduled_threshold,
    CASE
        WHEN thresholded.previous_report_id IS NULL THEN 'FIRST_REPORT_ESTIMATE'
        ELSE 'PREVIOUS_REPORT'
    END AS calculation_source,
    thresholded.original_entry_km_balance,
    thresholded.original_entry_status,
    thresholded.calculated_entry_km_balance,
    CASE
        WHEN thresholded.calculated_entry_km_balance < 0 THEN 'OVERDUE'
        WHEN thresholded.calculated_entry_km_balance = thresholded.scheduled_threshold THEN 'SCHEDULED'
        WHEN thresholded.calculated_entry_km_balance < thresholded.scheduled_threshold THEN 'PENDING'
        ELSE 'NOT_CHANGED'
    END AS calculated_entry_status
FROM (
    SELECT
        balance.*,
        CASE
            WHEN balance.service_interval IN (2500.0, 3500.0) THEN 200.0
            ELSE 500.0
        END AS scheduled_threshold
    FROM (
        SELECT
            ordered.report_id,
            ordered.truck_id,
            ordered.report_date,
            ordered.previous_report_id,
            ordered.previous_next_range,
            ordered.current_km,
            ordered.service_interval,
            ordered.original_entry_km_balance,
            ordered.original_entry_status,
            ROUND(
                COALESCE(ordered.previous_next_range, ordered.service_interval)
                - ordered.current_km,
                2
            ) AS calculated_entry_km_balance
        FROM (
            SELECT
                r.id AS report_id,
                r.truck_id,
                r.`date` AS report_date,
                r.current_km,
                r.km_for_fats_shoot AS service_interval,
                r.entry_km_balance AS original_entry_km_balance,
                r.entry_status AS original_entry_status,
                LAG(r.id) OVER (
                    PARTITION BY r.truck_id
                    ORDER BY r.`date`, COALESCE(r.created_at, '1000-01-01 00:00:00'), r.id
                ) AS previous_report_id,
                LAG(r.next_range) OVER (
                    PARTITION BY r.truck_id
                    ORDER BY r.`date`, COALESCE(r.created_at, '1000-01-01 00:00:00'), r.id
                ) AS previous_next_range
            FROM truck_fats_reports r
        ) ordered
        WHERE ordered.original_entry_status IS NULL
           OR ordered.original_entry_km_balance IS NULL
    ) balance
    WHERE balance.calculated_entry_km_balance IS NOT NULL
) thresholded;

-- Save the original values and the complete calculation trail before updating.
INSERT IGNORE INTO maintenance_entry_status_backfill_audit (
    report_type, report_id, truck_id, report_date,
    previous_report_id, previous_next_range, current_km, service_interval,
    scheduled_threshold, calculation_source,
    original_entry_km_balance, original_entry_status,
    calculated_entry_km_balance, calculated_entry_status, backed_up_at
)
SELECT
    'OILS', report_id, truck_id, report_date,
    previous_report_id, previous_next_range, current_km, service_interval,
    scheduled_threshold, calculation_source,
    original_entry_km_balance, original_entry_status,
    calculated_entry_km_balance, calculated_entry_status, NOW(6)
FROM tmp_oils_entry_status_backfill;

INSERT IGNORE INTO maintenance_entry_status_backfill_audit (
    report_type, report_id, truck_id, report_date,
    previous_report_id, previous_next_range, current_km, service_interval,
    scheduled_threshold, calculation_source,
    original_entry_km_balance, original_entry_status,
    calculated_entry_km_balance, calculated_entry_status, backed_up_at
)
SELECT
    'FATS', report_id, truck_id, report_date,
    previous_report_id, previous_next_range, current_km, service_interval,
    scheduled_threshold, calculation_source,
    original_entry_km_balance, original_entry_status,
    calculated_entry_km_balance, calculated_entry_status, NOW(6)
FROM tmp_fats_entry_status_backfill;

-- PREVIEW 1: totals by type, confidence/source and calculated status.
SELECT
    report_type,
    calculation_source,
    calculated_entry_status,
    COUNT(*) AS row_count
FROM maintenance_entry_status_backfill_audit
WHERE applied_at IS NULL
GROUP BY report_type, calculation_source, calculated_entry_status
ORDER BY report_type, calculation_source, calculated_entry_status;

-- PREVIEW 2: deep row-by-row calculation. Review FIRST_REPORT_ESTIMATE carefully.
SELECT
    report_type,
    report_id,
    truck_id,
    report_date,
    previous_report_id,
    previous_next_range,
    current_km,
    service_interval,
    scheduled_threshold,
    calculation_source,
    original_entry_km_balance,
    original_entry_status,
    calculated_entry_km_balance,
    calculated_entry_status
FROM maintenance_entry_status_backfill_audit
WHERE applied_at IS NULL
ORDER BY report_type, truck_id, report_date, report_id;

-- APPLY: with @apply_changes = 0 these UPDATE statements affect zero rows.
START TRANSACTION;

UPDATE truck_oils_reports report
JOIN tmp_oils_entry_status_backfill calculated
  ON calculated.report_id = report.id
SET
    report.entry_km_balance = calculated.calculated_entry_km_balance,
    report.entry_status = calculated.calculated_entry_status
WHERE @apply_changes = 1
  AND (@include_first_reports = 1 OR calculated.previous_report_id IS NOT NULL)
  AND (report.entry_status IS NULL OR report.entry_km_balance IS NULL);

SET @oils_rows_updated := ROW_COUNT();

UPDATE maintenance_entry_status_backfill_audit audit
SET audit.applied_at = NOW(6)
WHERE @apply_changes = 1
  AND audit.report_type = 'OILS'
  AND audit.applied_at IS NULL
  AND (@include_first_reports = 1 OR audit.previous_report_id IS NOT NULL)
  AND EXISTS (
      SELECT 1
      FROM truck_oils_reports report
      WHERE report.id = audit.report_id
        AND report.entry_status = audit.calculated_entry_status
        AND report.entry_km_balance = audit.calculated_entry_km_balance
  );

UPDATE truck_fats_reports report
JOIN tmp_fats_entry_status_backfill calculated
  ON calculated.report_id = report.id
SET
    report.entry_km_balance = calculated.calculated_entry_km_balance,
    report.entry_status = calculated.calculated_entry_status
WHERE @apply_changes = 1
  AND (@include_first_reports = 1 OR calculated.previous_report_id IS NOT NULL)
  AND (report.entry_status IS NULL OR report.entry_km_balance IS NULL);

SET @fats_rows_updated := ROW_COUNT();

UPDATE maintenance_entry_status_backfill_audit audit
SET audit.applied_at = NOW(6)
WHERE @apply_changes = 1
  AND audit.report_type = 'FATS'
  AND audit.applied_at IS NULL
  AND (@include_first_reports = 1 OR audit.previous_report_id IS NOT NULL)
  AND EXISTS (
      SELECT 1
      FROM truck_fats_reports report
      WHERE report.id = audit.report_id
        AND report.entry_status = audit.calculated_entry_status
        AND report.entry_km_balance = audit.calculated_entry_km_balance
  );

COMMIT;

-- VERIFY: expected to be 0/0 in preview mode.
SELECT
    @apply_changes AS apply_mode,
    @include_first_reports AS included_first_reports,
    @oils_rows_updated AS oils_rows_updated,
    @fats_rows_updated AS fats_rows_updated;

SELECT 'OILS' AS report_type, entry_status, COUNT(*) AS row_count
FROM truck_oils_reports
GROUP BY entry_status
UNION ALL
SELECT 'FATS' AS report_type, entry_status, COUNT(*) AS row_count
FROM truck_fats_reports
GROUP BY entry_status
ORDER BY report_type, entry_status;

-- OPTIONAL ROLLBACK (run separately only if the applied backfill must be undone):
-- START TRANSACTION;
-- UPDATE truck_oils_reports report
-- JOIN maintenance_entry_status_backfill_audit audit
--   ON audit.report_type = 'OILS' AND audit.report_id = report.id
-- SET report.entry_km_balance = audit.original_entry_km_balance,
--     report.entry_status = audit.original_entry_status
-- WHERE audit.applied_at IS NOT NULL;
-- UPDATE truck_fats_reports report
-- JOIN maintenance_entry_status_backfill_audit audit
--   ON audit.report_type = 'FATS' AND audit.report_id = report.id
-- SET report.entry_km_balance = audit.original_entry_km_balance,
--     report.entry_status = audit.original_entry_status
-- WHERE audit.applied_at IS NOT NULL;
-- UPDATE maintenance_entry_status_backfill_audit SET applied_at = NULL;
-- COMMIT;
