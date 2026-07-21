-- Apply calculated entry snapshots from maintenance_entry_status_backfill_audit.
-- Database: MySQL 8.0+
--
-- This script fills only NULL fields in truck_oils_reports and
-- truck_fats_reports. Existing non-NULL values are never overwritten.
--
-- Run backfill_oils_fats_entry_status.sql first to populate the audit table.
-- Preview is the default. Change @apply_changes to 1 only after reviewing it.

SET @apply_changes := 0;
SET @include_first_reports := 0;

DROP TEMPORARY TABLE IF EXISTS tmp_oils_audit_apply;

CREATE TEMPORARY TABLE tmp_oils_audit_apply AS
SELECT
    audit.report_id,
    audit.calculated_entry_status,
    audit.calculated_entry_km_balance,
    audit.calculation_source
FROM maintenance_entry_status_backfill_audit audit
JOIN truck_oils_reports report ON report.id = audit.report_id
WHERE audit.report_type = 'OILS'
  AND audit.applied_at IS NULL
  AND (@include_first_reports = 1 OR audit.previous_report_id IS NOT NULL)
  AND (report.entry_status IS NULL OR report.entry_km_balance IS NULL);

ALTER TABLE tmp_oils_audit_apply ADD PRIMARY KEY (report_id);

DROP TEMPORARY TABLE IF EXISTS tmp_fats_audit_apply;

CREATE TEMPORARY TABLE tmp_fats_audit_apply AS
SELECT
    audit.report_id,
    audit.calculated_entry_status,
    audit.calculated_entry_km_balance,
    audit.calculation_source
FROM maintenance_entry_status_backfill_audit audit
JOIN truck_fats_reports report ON report.id = audit.report_id
WHERE audit.report_type = 'FATS'
  AND audit.applied_at IS NULL
  AND (@include_first_reports = 1 OR audit.previous_report_id IS NOT NULL)
  AND (report.entry_status IS NULL OR report.entry_km_balance IS NULL);

ALTER TABLE tmp_fats_audit_apply ADD PRIMARY KEY (report_id);

-- Preview counts.
SELECT
    'OILS' AS report_type,
    calculation_source,
    COUNT(*) AS rows_to_update
FROM tmp_oils_audit_apply
GROUP BY calculation_source
UNION ALL
SELECT
    'FATS' AS report_type,
    calculation_source,
    COUNT(*) AS rows_to_update
FROM tmp_fats_audit_apply
GROUP BY calculation_source
ORDER BY report_type, calculation_source;

-- Detailed preview. The current values show exactly which fields will be filled.
SELECT
    'OILS' AS report_type,
    report.id AS report_id,
    report.truck_id,
    report.`date` AS report_date,
    report.entry_status AS current_entry_status,
    candidate.calculated_entry_status,
    report.entry_km_balance AS current_entry_km_balance,
    candidate.calculated_entry_km_balance,
    candidate.calculation_source
FROM tmp_oils_audit_apply candidate
JOIN truck_oils_reports report ON report.id = candidate.report_id
UNION ALL
SELECT
    'FATS' AS report_type,
    report.id AS report_id,
    report.truck_id,
    report.`date` AS report_date,
    report.entry_status AS current_entry_status,
    candidate.calculated_entry_status,
    report.entry_km_balance AS current_entry_km_balance,
    candidate.calculated_entry_km_balance,
    candidate.calculation_source
FROM tmp_fats_audit_apply candidate
JOIN truck_fats_reports report ON report.id = candidate.report_id
ORDER BY report_type, truck_id, report_date, report_id;

START TRANSACTION;

UPDATE truck_oils_reports report
JOIN tmp_oils_audit_apply candidate ON candidate.report_id = report.id
SET
    report.entry_status = COALESCE(report.entry_status, candidate.calculated_entry_status),
    report.entry_km_balance = COALESCE(report.entry_km_balance, candidate.calculated_entry_km_balance)
WHERE @apply_changes = 1
  AND (report.entry_status IS NULL OR report.entry_km_balance IS NULL);

SET @oils_rows_updated := ROW_COUNT();

UPDATE truck_fats_reports report
JOIN tmp_fats_audit_apply candidate ON candidate.report_id = report.id
SET
    report.entry_status = COALESCE(report.entry_status, candidate.calculated_entry_status),
    report.entry_km_balance = COALESCE(report.entry_km_balance, candidate.calculated_entry_km_balance)
WHERE @apply_changes = 1
  AND (report.entry_status IS NULL OR report.entry_km_balance IS NULL);

SET @fats_rows_updated := ROW_COUNT();

-- Mark only the selected audit rows as applied.
UPDATE maintenance_entry_status_backfill_audit audit
JOIN tmp_oils_audit_apply candidate ON candidate.report_id = audit.report_id
SET audit.applied_at = NOW(6)
WHERE @apply_changes = 1
  AND audit.report_type = 'OILS'
  AND audit.applied_at IS NULL;

UPDATE maintenance_entry_status_backfill_audit audit
JOIN tmp_fats_audit_apply candidate ON candidate.report_id = audit.report_id
SET audit.applied_at = NOW(6)
WHERE @apply_changes = 1
  AND audit.report_type = 'FATS'
  AND audit.applied_at IS NULL;

COMMIT;

SELECT
    @apply_changes AS apply_mode,
    @include_first_reports AS included_first_reports,
    @oils_rows_updated AS oils_rows_updated,
    @fats_rows_updated AS fats_rows_updated;

-- Verification: these counts should decrease after apply mode is enabled.
SELECT
    'OILS' AS report_type,
    SUM(entry_status IS NULL) AS missing_status,
    SUM(entry_km_balance IS NULL) AS missing_km_balance,
    SUM(entry_status IS NULL OR entry_km_balance IS NULL) AS incomplete_rows
FROM truck_oils_reports
UNION ALL
SELECT
    'FATS' AS report_type,
    SUM(entry_status IS NULL) AS missing_status,
    SUM(entry_km_balance IS NULL) AS missing_km_balance,
    SUM(entry_status IS NULL OR entry_km_balance IS NULL) AS incomplete_rows
FROM truck_fats_reports;
