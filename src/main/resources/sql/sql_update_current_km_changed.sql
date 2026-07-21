START TRANSACTION;

UPDATE truck_fats_reports tfr
SET tfr.current_km_for_next_change = (
    SELECT COALESCE(SUM(td.distance), 0)
    FROM truck_distances td
    WHERE td.truck_id = tfr.truck_id
      AND td.date <= tfr.date
)
WHERE tfr.current_km_for_next_change = 0;

UPDATE truck_oils_reports tor
SET tor.current_km_for_next_change = (
    SELECT COALESCE(SUM(td.distance), 0)
    FROM truck_distances td
    WHERE td.truck_id = tor.truck_id
      AND td.date <= tor.date
)
WHERE tor.current_km_for_next_change = 0;

COMMIT;