

UPDATE truck_oils_reports

INNER JOIN maintenance_entry_status_backfill_audit m ON m.report_id = truck_oils_reports.id and truck_oils_reports.truck_id = m.truck_id

SET current_km_for_next_change = IFNULL(m.previous_next_range, 0),

entry_km_balance = m.calculated_entry_km_balance,
entry_status = m.calculated_entry_status;



UPDATE truck_fats_reports

INNER JOIN maintenance_entry_status_backfill_audit m ON m.report_id = truck_fats_reports.id and truck_fats_reports.truck_id = m.truck_id

SET current_km_for_next_change = IFNULL(m.previous_next_range, 0),

entry_km_balance = m.calculated_entry_km_balance,
entry_status = m.calculated_entry_status;
