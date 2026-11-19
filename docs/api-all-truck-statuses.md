# All Truck Statuses API Documentation

## Endpoint

```http
GET /api/v1/all/truck-statuses
```

Returns a paginated list of trucks along with their **fats** (greasing) and **oils** maintenance statuses, last and next service details, and any active approved service request awaiting deduction.

---

## Authentication

This endpoint is protected by a static API key passed in the request header (validated using constant-time comparison).

| Header | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| `x-api-key` | `string` | Yes | API key configured via `truck-status.api-key` (`TRUCK_STATUS_API_KEY`). |

---

## Query Parameters

| Parameter | Type | Required | Default | Constraints / Description |
| :--- | :--- | :--- | :--- | :--- |
| `licensePlate` | `string` | No | `null` | Case-insensitive partial match (`CONTAINS`) on truck license plate. Trimmed before search; blank values are ignored. |
| `page` | `integer` | No | `0` | 0-based page index. Must be `>= 0`. |
| `size` | `integer` | No | `20` | Number of records per page. Must be between `1` and `200`. |
| `sortBy` | `string` | No | `licensePlate` | Allowed values: `id`, `licensePlate`, `modelName`, `groupName`, `yearOfManufacture`, `currentKm`. |
| `direction` | `string` | No | `asc` | Sort order: `asc` or `desc` (case-insensitive). |

---

## Example Request

```bash
curl -X GET "http://localhost:8082/api/v1/all/truck-statuses?page=0&size=20&sortBy=licensePlate&direction=asc&licensePlate=3F" \
  -H "x-api-key: YOUR_API_KEY"
```

---

## Status Calculation Rules

For both `maintenance.fats` and `maintenance.oils`, the status is calculated from `remainingKm` (`nextServiceKm - currentKm`, rounded to 2 decimal places) against a warning threshold (`warningKm`):

- **Fats `warningKm`:** `200.0` when `serviceIntervalKm` is `2500.0` or `3500.0`; otherwise `500.0`.
- **Oils `warningKm`:** always `500.0`.

| Condition | `status.code` | `status.label` | `status.color` |
| :--- | :--- | :--- | :--- |
| `remainingKm < 0` | `OVERDUE` | `លើសគីឡូ` | `red` |
| `0 <= remainingKm <= warningKm` | `DUE` | `ដល់គីឡូ` | `yellow` |
| `remainingKm > warningKm` | `NOT_DUE` | `មិនទាន់ដល់គីឡូ` | `white` |

> **Active Request Rule:** `maintenance.{fats|oils}.request` is populated only when there is an `APPROVED` service request with `deductionStatus = PENDING` (ordered by `createdAt DESC`). Otherwise, it is `null`.

---

## Success Response (`200 OK`)

```json
{
  "success": true,
  "data": [
    {
      "id": 12,
      "licensePlate": "3F-2414",
      "modelName": "HINO 500",
      "groupName": "Group A",
      "yearOfManufacture": 2021,
      "currentKm": 12450.5,
      "maintenance": {
        "fats": {
          "status": {
            "code": "DUE",
            "label": "ដល់គីឡូ",
            "color": "yellow"
          },
          "serviceIntervalKm": 2500.0,
          "lastService": {
            "date": "2026-10-15",
            "km": 10000.0
          },
          "nextService": {
            "km": 12500.0,
            "remainingKm": 49.5
          },
          "request": {
            "id": 99,
            "status": "APPROVED",
            "latestReportId": 45,
            "reason": "Due for greasing",
            "createdAt": "2026-11-18T08:30:00+07:00",
            "requester": {
              "id": 5,
              "name": "Sok Dara"
            },
            "approvedBy": {
              "id": 2,
              "name": "Chan Pisey"
            },
            "deduction": {
              "status": "PENDING",
              "date": null
            }
          }
        },
        "oils": {
          "status": {
            "code": "NOT_DUE",
            "label": "មិនទាន់ដល់គីឡូ",
            "color": "white"
          },
          "serviceIntervalKm": 5000.0,
          "lastService": {
            "date": "2026-09-20",
            "km": 10000.0
          },
          "nextService": {
            "km": 15000.0,
            "remainingKm": 2549.5
          },
          "request": null
        }
      }
    }
  ],
  "meta": {
    "total": 45,
    "page": 0,
    "size": 20,
    "totalPages": 3,
    "count": 20,
    "first": true,
    "last": false,
    "sortBy": "licensePlate",
    "direction": "asc",
    "next": "http://localhost:8082/api/v1/all/truck-statuses?page=1&size=20&sortBy=licensePlate&direction=asc",
    "previous": null
  }
}
```

---

## Response Schema Reference

| Field | Type | Nullable | Description |
| :--- | :--- | :--- | :--- |
| `success` | `boolean` | No | Always `true` on `200 OK`. |
| `data` | `array<object>` | No | List of truck status records for the current page. |
| `data[].id` | `number (int64)` | No | Truck ID. |
| `data[].licensePlate` | `string` | No | Truck license plate. |
| `data[].modelName` | `string` | Yes | Truck model name. |
| `data[].groupName` | `string` | Yes | Truck group name. |
| `data[].yearOfManufacture` | `number (int32)` | Yes | Parsed integer year; `null` if blank or non-numeric. |
| `data[].currentKm` | `number (double)` | No | Current odometer / accumulated distance in km. |
| `data[].maintenance.fats` | `object` | No | Greasing (fats) maintenance details. |
| `data[].maintenance.oils` | `object` | No | Oil change maintenance details. |
| `data[].maintenance.*.status.code` | `string` | No | `OVERDUE`, `DUE`, or `NOT_DUE`. |
| `data[].maintenance.*.status.label` | `string` | No | Khmer display label (`លើសគីឡូ`, `ដល់គីឡូ`, `មិនទាន់ដល់គីឡូ`). |
| `data[].maintenance.*.status.color` | `string` | No | Indicator color: `red`, `yellow`, or `white`. |
| `data[].maintenance.*.serviceIntervalKm` | `number (double)` | No | Configured service interval in km. |
| `data[].maintenance.*.lastService.date` | `string (date)` | Yes | `YYYY-MM-DD` date of the latest service report, or `null`. |
| `data[].maintenance.*.lastService.km` | `number (double)` | Yes | Mileage (`distanceKm`) at last service, or `null`. |
| `data[].maintenance.*.nextService.km` | `number (double)` | Yes | Target km for next service (falls back to `serviceIntervalKm` if no prior report). |
| `data[].maintenance.*.nextService.remainingKm` | `number (double)` | No | Remaining km until due (negative when overdue). |
| `data[].maintenance.*.request` | `object` | Yes | Latest `APPROVED` request with `PENDING` deduction, or `null`. |
| `data[].maintenance.*.request.id` | `number (int64)` | No | Service request ID (used with `POST /api/v1/truck-statuses/requests/{id}/deduction`). |
| `data[].maintenance.*.request.status` | `string` | No | Request status (`APPROVED`). |
| `data[].maintenance.*.request.latestReportId` | `number (int64)` | Yes | Associated report ID at request creation. |
| `data[].maintenance.*.request.reason` | `string` | Yes | Request reason / notes. |
| `data[].maintenance.*.request.createdAt` | `string (date-time)` | Yes | ISO-8601 timestamp with server timezone offset. |
| `data[].maintenance.*.request.requester` | `{ id, name }` | Yes | User who submitted the request. |
| `data[].maintenance.*.request.approvedBy` | `{ id, name }` | Yes | User who approved the request. |
| `data[].maintenance.*.request.deduction.status` | `string` | No | Deduction status (`PENDING` or `DEDUCTED`). |
| `data[].maintenance.*.request.deduction.date` | `string (date-time)` | Yes | ISO-8601 deduction timestamp with server timezone offset, or `null`. |
| `meta.total` | `number (int64)` | No | Total matching trucks across all pages. |
| `meta.page` | `number (int32)` | No | Current 0-based page index. |
| `meta.size` | `number (int32)` | No | Page size. |
| `meta.totalPages` | `number (int32)` | No | Total number of pages. |
| `meta.count` | `number (int32)` | No | Number of items returned in `data`. |
| `meta.first` | `boolean` | No | `true` if this is the first page. |
| `meta.last` | `boolean` | No | `true` if this is the last page. |
| `meta.sortBy` | `string` | No | Applied sort field. |
| `meta.direction` | `string` | No | Applied sort direction (`asc` or `desc`). |
| `meta.next` | `string (uri)` | Yes | Full URL for the next page (preserving query params), or `null`. |
| `meta.previous` | `string (uri)` | Yes | Full URL for the previous page (preserving query params), or `null`. |

---

## Error Responses

| HTTP Status | Condition | Example Body |
| :--- | :--- | :--- |
| `401 Unauthorized` | Missing or invalid `x-api-key` | `{"error": "Invalid or missing x-api-key"}` |
| `400 Bad Request` | `page < 0` | `{"success": false, "error": "page must be 0 or greater"}` |
| `400 Bad Request` | `size < 1` or `size > 200` | `{"success": false, "error": "size must be between 1 and 200"}` |
| `400 Bad Request` | Invalid `sortBy` | `{"success": false, "error": "sortBy must be one of: id, licensePlate, modelName, groupName, yearOfManufacture, currentKm"}` |
| `400 Bad Request` | Invalid `direction` | `{"success": false, "error": "direction must be asc or desc"}` |
