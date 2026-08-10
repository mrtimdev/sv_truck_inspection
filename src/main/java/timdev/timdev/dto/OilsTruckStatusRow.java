package timdev.timdev.dto;

import java.util.List;

import timdev.timdev.entity.Truck;

/** One truck row whose cells follow the selected report dates. */
public record OilsTruckStatusRow(Truck truck, List<OilsDailyTruckCell> cells) {
}
