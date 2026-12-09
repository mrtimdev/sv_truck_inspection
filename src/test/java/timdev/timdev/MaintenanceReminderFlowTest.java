package timdev.timdev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import timdev.timdev.dto.CustomUserDetails;
import timdev.timdev.entity.*;
import timdev.timdev.enums.*;
import timdev.timdev.repository.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:reminders;MODE=MySQL;NON_KEYWORDS=YEAR;DB_CLOSE_DELAY=-1",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.open-in-view=false",
    "spring.jpa.properties.hibernate.integration.envers.enabled=false",
    "maintenance.reminder.token=test-secret"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class MaintenanceReminderFlowTest {
    @Autowired MockMvc mvc;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired TruckRepository trucks;
    @Autowired ModelRepository models;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    timdev.timdev.service.HrDriverDirectory directory;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    timdev.timdev.service.ReminderWorkerProfiles telegram;

    @Test
    void headerLanguageLinksRetainTheCurrentQuery() throws Exception {
        var admin = user(new CustomUserDetails(new User("tester", "tester@example.com", "test", RoleType.ADMIN)));
        mvc.perform(get(java.net.URI.create("/admin/drivers?search=Tim%20Dev&page=3&tag=a&tag=b&lang=en")).with(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"?search=Tim%20Dev&amp;page=3&amp;tag=a&amp;tag=b&amp;lang=km\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"?search=Tim%20Dev&amp;page=3&amp;tag=a&amp;tag=b&amp;lang=en\"")));
    }

    @Test
    void sharedNavigationFollowsSelectedLanguage() throws Exception {
        var admin = user(new CustomUserDetails(new User("tester", "tester@example.com", "test", RoleType.ADMIN)));
        for (String lang : java.util.List.of("km", "en")) {
            boolean khmer = lang.equals("km");
            mvc.perform(get("/admin/drivers").param("lang", lang).with(admin))
                    .andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("lang=\"" + lang + "\"")))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString(khmer ? "ប្រព័ន្ធគ្រប់គ្រងយានយន្ត SV" : "SV Vehicles Management")))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString(khmer ? "ចាកចេញ" : "Logout")))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString(khmer ? "ប្ដូររបៀបបង្ហាញ" : "Toggle theme")));
        }
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void numberedHistoryPagesRetainTruckAndStatus() throws Exception {
        jdbc.update("""
                insert into reminder_attempt (id, occurred_at, reminder_key, plate, maintenance, status, outcome, detail)
                select random_uuid(), current_timestamp, concat('test/', x), 'PAGING', 'Shoot fats', 'RED', 'Sent', 'OK'
                from system_range(1, 151)
                """);
        var admin = user(new CustomUserDetails(new User("tester", "tester@example.com", "test", RoleType.ADMIN)));
        for (boolean modal : new boolean[]{false, true}) {
            mvc.perform(get("/settings/maintenance-reminders/history").with(admin)
                            .header("X-Requested-With", "XMLHttpRequest").param("plate", "PAGING")
                            .param("status", "RED").param("page", "2").param("truckView", Boolean.toString(modal)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-current=\"page\" tabindex=\"-1\">3</span>")))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("…")))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("Page " + 16)));
        }
        for (boolean modal : new boolean[]{false, true}) {
            for (String size : java.util.List.of("10", "25", "50", "100", "all")) {
                var result = mvc.perform(get("/settings/maintenance-reminders/history").with(admin)
                                .header("X-Requested-With", "XMLHttpRequest").param("plate", "PAGING")
                                .param("status", "RED").param("maintenance", "Shoot fats").param("truckView", Boolean.toString(modal))
                                .param("reminderPageSize", size))
                        .andExpect(status().isOk()).andReturn();
                var page = (org.springframework.data.domain.Page<?>) result.getModelAndView().getModel().get("results");
                assertThat(page.getNumberOfElements()).isEqualTo(size.equals("all") ? 151 : Integer.parseInt(size));
                assertThat(page.hasNext()).isEqualTo(!size.equals("all"));
                if (modal) assertThat(result.getResponse().getContentAsString())
                        .contains("data-export-count=\"151\"", "data-export-source=\"/settings/maintenance-reminders/history?plate=PAGING&amp;maintenance=Shoot%20fats&amp;status=RED");
                if (page.hasNext()) assertThat(result.getResponse().getContentAsString())
                        .contains("reminderPageSize=" + size, "plate=PAGING", "status=RED");
            }
        }
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void truckPagesKeepFilteredMaintenanceGroupsTogether() throws Exception {
        jdbc.update("""
                insert into reminder_attempt (id, occurred_at, reminder_key, plate, maintenance, status, outcome, detail)
                select random_uuid(), timestamp '2020-01-15 12:00:00', concat('group/', x, '/', maintenance), concat('GROUP-', 100 + x),
                       maintenance, 'YELLOW', 'Warning', 'test'
                from system_range(1, 11) cross join (values ('Shoot fats'), ('Change oils')) m(maintenance)
                """);
        var admin = user(new CustomUserDetails(new User("tester", "tester@example.com", "test", RoleType.ADMIN)));
        var html = mvc.perform(get("/settings/maintenance-reminders/history").with(admin)
                        .header("X-Requested-With", "XMLHttpRequest").param("status", "YELLOW")
                        .param("from", "2020-01-15").param("to", "2020-01-15")
                        .param("outcome", "Warning").param("truckPage", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Totals by truck (11)");
        String totals = html.substring(html.indexOf("id=\"totals-panel\""));
        assertThat(totals).containsOnlyOnce("data-check-row").contains("Select truck GROUP-111",
                "GROUP-111/Shoot fats/YELLOW", "GROUP-111/Change oils/YELLOW", "Greasing", "Engine Oil", "rowspan=\"3\"", "Truck total",
                "aria-label=\"Truck pages\"", "status=YELLOW", "outcome=Warning", "truckPage=0")
                .doesNotContain("GROUP-110");
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void truckPageSizeAppliesToFilteredGroups() throws Exception {
        jdbc.update("""
                insert into reminder_attempt (id, occurred_at, reminder_key, plate, maintenance, status, outcome, detail)
                select random_uuid(), timestamp '2019-05-10 12:00:00', concat('size/', x), concat('SIZE-', x),
                       'Shoot fats', 'RED', 'Sent', 'test' from system_range(1, 102)
                """);
        var admin = user(new CustomUserDetails(new User("tester", "tester@example.com", "test", RoleType.ADMIN)));
        for (String size : java.util.List.of("10", "25", "50", "100", "all", "invalid")) {
            var result = mvc.perform(get("/settings/maintenance-reminders/history").with(admin)
                            .header("X-Requested-With", "XMLHttpRequest").param("status", "RED")
                            .param("from", "2019-05-10").param("to", "2019-05-10").param("truckPageSize", size))
                    .andExpect(status().isOk()).andReturn();
            var groups = (org.springframework.data.domain.Page<?>) result.getModelAndView().getModel().get("groups");
            int count = switch (size) { case "all" -> 102; case "invalid" -> 10; default -> Integer.parseInt(size); };
            assertThat(groups.getTotalElements()).isEqualTo(102);
            assertThat(groups.getNumberOfElements()).isEqualTo(count);
            assertThat(groups.hasNext()).isEqualTo(count < 102);
            assertThat(result.getResponse().getContentAsString()).contains("truckPageSize=" + (size.equals("invalid") ? "10" : size));
        }
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void excelExportsAllFilteredRowsAndOnlySelectedWorksheets() throws Exception {
        jdbc.update("""
                insert into reminder_attempt (id, occurred_at, reminder_key, plate, maintenance, status, outcome, detail)
                select random_uuid(), ?, concat('export/', x), 'EXPORT',
                       'Change oils', 'RED', case when x <= 12 then 'Failed' else 'Sent' end, '=original detail'
                from system_range(1, 13)
                """, java.time.Instant.parse("2020-01-14T18:00:00Z"));
        jdbc.update("update reminder_attempt set occurred_at=? where reminder_key='export/2'",
                java.time.Instant.parse("2020-01-15T06:00:00Z"));
        jdbc.update("update reminder_attempt set detail='Imported delivery receipt.' where reminder_key='export/3'");
        var assigned = new timdev.timdev.service.HrDriverDirectory.Entry(42L, "00042", "Native name", "nGET TIM", "ACTIVE",
                java.util.List.of("+855 93 486 001"), "EXPORT", new timdev.timdev.service.HrDriverDirectory.CurrentTruck(1L, "EXPORT"));
        org.mockito.Mockito.when(directory.all()).thenReturn(java.util.List.of(assigned));
        org.mockito.Mockito.when(telegram.byPhone(java.util.List.of("+85593486001"))).thenReturn(java.util.Map.of(
                "+85593486001", new timdev.timdev.service.ReminderWorkerProfiles.Profile("Telegram Display Name", "test_driver")));
        var admin = user(new CustomUserDetails(new User("tester", "tester@example.com", "test", RoleType.ADMIN)));
        for (String sheets : java.util.List.of("both", "attempts", "totals")) {
            var response = mvc.perform(get("/settings/maintenance-reminders/history/export.xlsx").with(admin)
                            .header("X-Requested-With", "XMLHttpRequest").param("plate", "EXPORT")
                            .param("maintenance", "Change oils").param("status", "RED").param("outcome", "Failed")
                            .param("from", "2020-01-15").param("to", "2020-01-15").param("page", "1")
                            .param("sheets", sheets).param("details", String.valueOf(sheets.equals("both"))))
                    .andExpect(status().isOk()).andReturn().getResponse();
            try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(
                    new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
                assertThat(book.getNumberOfSheets()).isEqualTo(sheets.equals("both") ? 2 : 1);
                if (!sheets.equals("attempts")) {
                    var table = book.getSheet("Totals by truck");
                    assertThat(table.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Current HR driver");
                    assertThat(table.getRow(1).getCell(1).getStringCellValue()).isEqualTo("Nget Tim");
                    assertThat(table.getRow(0).getCell(2).getStringCellValue()).isEqualTo("Driver phone");
                    assertThat(table.getRow(0).getCell(3).getStringCellValue()).isEqualTo("Employee code");
                    assertThat(table.getRow(1).getCell(2).getStringCellValue()).isEqualTo("+85593486001");
                    assertThat(table.getRow(1).getCell(3).getStringCellValue()).isEqualTo("00042");
                    assertThat(table.getRow(0).getCell(4).getStringCellValue()).isEqualTo("Telegram name");
                    assertThat(table.getRow(0).getCell(5).getStringCellValue()).isEqualTo("Telegram @username");
                    assertThat(table.getRow(1).getCell(4).getStringCellValue()).isEqualTo("Telegram Display Name");
                    assertThat(table.getRow(1).getCell(5).getStringCellValue()).isEqualTo("@test_driver");
                    assertThat(table.getLastRowNum()).isEqualTo(1);
                    assertThat(table.getRow(1).getCell(8).getNumericCellValue()).isEqualTo(12);
                    assertThat(table.getRow(1).getCell(10).getNumericCellValue()).isEqualTo(12);
                }
                if (!sheets.equals("totals")) {
                    var table = book.getSheet("Delivery attempts");
                    assertThat(table.getRow(0).getCell(2).getStringCellValue()).isEqualTo("Current HR driver");
                    assertThat(table.getRow(12).getCell(2).getStringCellValue()).isEqualTo("Nget Tim");
                    assertThat(table.getRow(0).getCell(3).getStringCellValue()).isEqualTo("Driver phone");
                    assertThat(table.getRow(0).getCell(4).getStringCellValue()).isEqualTo("Employee code");
                    assertThat(table.getRow(12).getCell(3).getStringCellValue()).isEqualTo("+85593486001");
                    assertThat(table.getRow(12).getCell(4).getStringCellValue()).isEqualTo("00042");
                    assertThat(table.getRow(0).getCell(5).getStringCellValue()).isEqualTo("Telegram name");
                    assertThat(table.getRow(0).getCell(6).getStringCellValue()).isEqualTo("Telegram @username");
                    assertThat(table.getRow(12).getCell(5).getStringCellValue()).isEqualTo("Telegram Display Name");
                    assertThat(table.getRow(12).getCell(6).getStringCellValue()).isEqualTo("@test_driver");
                    assertThat(table.getLastRowNum()).isEqualTo(12);
                    var row = table.getRow(12);
                    var formatter = new org.apache.poi.ss.usermodel.DataFormatter(java.util.Locale.ENGLISH);
                    var times = new java.util.HashSet<String>();
                    for (int i = 1; i <= table.getLastRowNum(); i++) {
                        times.add(formatter.formatCellValue(table.getRow(i).getCell(1)));
                    }
                    assertThat(times).containsExactlyInAnyOrder("15 Jan 2020 01:00:00 AM", "15 Jan 2020 01:00:00 PM", "15 Jan 2020");
                    assertThat(row.getCell(1).getLocalDateTimeCellValue().toLocalDate().toString()).isEqualTo("2020-01-15");
                    assertThat(row.getCell(7).getStringCellValue()).isEqualTo("Engine Oil");
                    if (sheets.equals("both")) assertThat(table.getRow(1).getCell(11).getStringCellValue()).isEqualTo("=original detail");
                    else assertThat(row.getCell(11)).isNull();
                }
            }
        }
        var id = jdbc.queryForObject("select id from reminder_attempt where reminder_key='export/1'", java.util.UUID.class);
        for (String selection : java.util.List.of(
                "{\"trucks\":{\"start\":0,\"end\":1},\"reminders\":{\"start\":10,\"end\":12}}",
                "{\"totalRows\":[\"EXPORT/Change oils/RED\"],\"attemptIds\":[\"" + id + "\"]}")) {
            var response = mvc.perform(post("/settings/maintenance-reminders/history/export.xlsx").with(admin).with(csrf())
                            .param("plate", "EXPORT").param("outcome", "Failed").contentType("application/json").content(selection))
                    .andExpect(status().isOk()).andReturn().getResponse();
            try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(
                    new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
                assertThat(book.getSheet("Delivery attempts").getLastRowNum()).isEqualTo(selection.contains("attemptIds") ? 1 : 2);
                assertThat(book.getSheet("Totals by truck").getLastRowNum()).isEqualTo(1);
            }
        }
    }

    @Test
    void verifyHrContactAndCurrentTruck() {
        var linked = new timdev.timdev.service.HrDriverDirectory.CurrentTruck(7L, "SV-1");
        var active = new timdev.timdev.service.HrDriverDirectory.Entry(9L, "", "", "", "ACTIVE",
                java.util.List.of("bad", "+855 93 486 001", "093486001", "012 345 678"), "sv-1", linked);
        assertThat(active.phones()).containsExactly("+85593486001", "+85512345678");
        assertThat(active.phone()).isEqualTo("+85593486001");
        assertThat(active.warning()).isEmpty();
        assertThat(timdev.timdev.service.HrDriverDirectory.match(java.util.List.of(active,active),"SV-1").warning())
                .contains("Multiple active");
        var inactive = new timdev.timdev.service.HrDriverDirectory.Entry(9L, "", "", "", "INACTIVE",
                active.phoneNumbers(), "SV-1", linked);
        assertThat(inactive.warning()).contains("INACTIVE");
        var legacy = new timdev.timdev.service.HrDriverDirectory.Entry(9L, "", "", "", "ACTIVE",
                active.phoneNumbers(), "SV-1", null);
        assertThat(legacy.warning()).contains("Current truck");
        var bad = new timdev.timdev.service.HrDriverDirectory.Entry(9L, "", "", "", "ACTIVE",
                java.util.List.of("+855123"), "SV-1", linked);
        assertThat(bad.warning()).contains("phone");
    }

    @Test
    void assignDriverAndDeliverOnlyMatchingSchedules() throws Exception {
        var admin = user(new CustomUserDetails(new User("tester", "tester@example.com", "test", RoleType.ADMIN)));
        Model model = new Model();
        model.setCode("T");
        model.setName("Test");
        Truck truck = new Truck();
        truck.setModel(models.save(model));
        truck.setCode("T1");
        truck.setLicensePlate("TEST-1");
        truck.setYear(2026);
        truck.setSize(TruckSize.BIG);
        TruckDistance distance = new TruckDistance();
        distance.setDate(java.time.LocalDate.now());
        distance.setDistance(1000.0);
        truck.addDistance(distance);
        truck.setKmForFatsShoot(999.0);
        truck.setKmForOilsChange(1500.0);
        String id = trucks.save(truck).getId().toString();

        var linked = new timdev.timdev.service.HrDriverDirectory.CurrentTruck(7L, "TEST-1");
        var hr = new timdev.timdev.service.HrDriverDirectory.Entry(42L, "D42", "A", "A Driver", "ACTIVE",
                java.util.List.of("+855 93 486 001", "012 345 678"), "TEST-1", linked);
        org.mockito.Mockito.when(directory.all()).thenReturn(java.util.List.of(hr));
        mvc.perform(get("/admin/drivers").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("driver-skeleton")));
        var filters = new timdev.timdev.service.HrDriverDirectory.Filters("Driver", "ACTIVE", "TEST-1", 2L, 3L, 4L);
        org.mockito.Mockito.when(directory.filtered(filters)).thenReturn(java.util.List.of(hr));
        org.mockito.Mockito.when(directory.filtered(new timdev.timdev.service.HrDriverDirectory.Filters("", "ACTIVE", "", null, null, null)))
                .thenReturn(java.util.List.of(hr));
        mvc.perform(get("/admin/drivers/data").param("search","Driver").param("status","ACTIVE")
                .param("licensePlate","TEST-1").param("departmentId","2").param("positionId","3").param("costCenterId","4").with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].phone").value("+85593486001"))
                .andExpect(jsonPath("$[0].phoneNumbers[1]").value("+85512345678"))
                .andExpect(jsonPath("$[0].driverId").value(42))
                .andExpect(jsonPath("$[0].warning").value(""));
        String settings = "/settings/maintenance-reminders";
        mvc.perform(post(settings + "/driver-profile").with(admin).with(csrf())
                        .param("plate", "TEST-1").param("driverId", "43"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("Truck assignment changed. Refresh the page."));
        String feed = "/api/v1/maintenance-reminders/due";
        mvc.perform(get(feed)).andExpect(status().isUnauthorized());
        mvc.perform(post(settings).with(admin).with(csrf()).param("dailyTime","00:00")).andExpect(status().is3xxRedirection());
        mvc.perform(get(settings).param("truckId",id).with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A Driver")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-phone=\"+85512345678\"")));
        mvc.perform(get(settings + "/monitor").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2 scheduled · 0 blocked")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("history?plate=TEST-1")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Engine Oil")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Greasing")));
        org.mockito.Mockito.when(directory.all()).thenReturn(java.util.List.of());
        mvc.perform(get(settings + "/monitor").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("0 scheduled · 2 blocked")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("No current driver assignment")));
        org.mockito.Mockito.when(directory.all()).thenReturn(java.util.List.of(hr));
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].phone").value("+85593486001"))
                .andExpect(jsonPath("$[0].allRegistered").value(true))
                .andExpect(jsonPath("$[0].phoneNumbers[1]").value("+85512345678"))
                .andExpect(jsonPath("$[0].driverName").value("A Driver"))
                .andExpect(jsonPath("$[0].currentKm").value(1000.0)).andExpect(jsonPath("$[0].dueKm").value(999.0))
                .andExpect(jsonPath("$[1].dueKm").value(1500.0))
                .andExpect(jsonPath("$[0].status").value("RED")).andExpect(jsonPath("$[1].status").value("YELLOW"));
        mvc.perform(post(settings + "/preferred-phone").with(admin).with(csrf())
                        .param("driverId","42").param("plate","TEST-1").param("phone","+85511111111"))
                .andExpect(status().isConflict());
        mvc.perform(post(settings + "/preferred-phone").with(admin).with(csrf())
                        .param("driverId","42").param("plate","TEST-1").param("phone","+85512345678"))
                .andExpect(status().isNoContent());
        mvc.perform(get(settings).with(admin)).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.model()
                        .attribute("preferredPhones", org.hamcrest.Matchers.hasEntry(42L, "+85512345678")));
        String before = mvc.perform(get(feed).header("X-Reminder-Token","test-secret"))
                .andExpect(jsonPath("$[0].phone").value("+85512345678"))
                .andExpect(jsonPath("$[0].allRegistered").value(false))
                .andExpect(jsonPath("$[0].phoneNumbers[1]").value("+85593486001"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post(settings).with(admin).with(csrf()).param("dailyTime","00:00")).andExpect(status().is3xxRedirection());
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret")).andExpect(content().json(before));
        // Move the time and then return to the original minute on the same day.
        mvc.perform(post(settings).with(admin).with(csrf()).param("dailyTime","23:59")).andExpect(status().is3xxRedirection());
        mvc.perform(post(settings).with(admin).with(csrf()).param("dailyTime","00:00")).andExpect(status().is3xxRedirection());
        String oldKey = com.jayway.jsonpath.JsonPath.read(before, "$[0].key");
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].key", org.hamcrest.Matchers.not(oldKey)));
        mvc.perform(post(settings).with(admin).with(csrf()).param("dailyTime","")).andExpect(status().is3xxRedirection());
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(settings + "/monitor").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("0 scheduled · 0 blocked")));
        String clickId = java.util.UUID.randomUUID().toString();
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Integer> click = () -> {
                start.await();
                var response = mvc.perform(post(settings).with(admin).with(csrf()).param("sendNow","true").param("requestId",clickId)
                        .header("X-Requested-With","XMLHttpRequest").accept("application/json"))
                        .andExpect(status().isOk()).andReturn().getResponse();
                return com.jayway.jsonpath.JsonPath.read(response.getContentAsString(), "$.queued");
            };
            var first = pool.submit(click);
            var second = pool.submit(click);
            start.countDown();
            assertThat(java.util.List.of(first.get(), second.get()))
                    .containsExactlyInAnyOrder(2, 0);
        } finally {
            pool.shutdownNow();
        }
        mvc.perform(post(settings).with(admin).with(csrf()).param("sendNow","true"))
                .andExpect(redirectedUrl(settings));
        String firstRun = mvc.perform(get(feed).header("X-Reminder-Token","test-secret"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].key", org.hamcrest.Matchers.startsWith("manual/")))
                .andExpect(jsonPath("$[0].phoneNumbers[0]").value("+85512345678"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret")).andExpect(content().json(firstRun));
        mvc.perform(post(settings + "/preferred-phone").with(admin).with(csrf())
                        .param("driverId","42").param("plate","TEST-1").param("phone","all"))
                .andExpect(status().isNoContent());
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret"))
                .andExpect(jsonPath("$[0].allRegistered").value(true));
        mvc.perform(post(settings).with(admin).with(csrf()).param("sendNow","true")
                .header("X-Requested-With","XMLHttpRequest").accept("application/json"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.queued").value(0));
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret")).andExpect(jsonPath("$.length()").value(2));
        String nextClick = java.util.UUID.randomUUID().toString();
        mvc.perform(post(settings).with(admin).with(csrf()).param("sendNow","true").param("requestId", nextClick)
                .header("X-Requested-With","XMLHttpRequest").accept("application/json"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.queued").value(2))
                .andExpect(jsonPath("$.nextRequestId").isNotEmpty());
        mvc.perform(post(settings).with(admin).with(csrf()).param("sendNow","true").param("requestId", nextClick)
                .header("X-Requested-With","XMLHttpRequest").accept("application/json"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.queued").value(0));
        jdbc.update("delete from manual_reminder where request_id=?", nextClick);
        String delivered = com.jayway.jsonpath.JsonPath.read(firstRun, "$[0].key");
        jdbc.update("insert into reminder_attempt(id,reminder_key,outcome,occurred_at,plate,maintenance,status,detail) values(?,?,?,?,?,?,?,?)",
                java.util.UUID.randomUUID(), delivered, "Sent", java.sql.Timestamp.from(java.time.Instant.now()), "TEST-1", "Shoot fats", "RED", "Delivered");
        mvc.perform(post(settings).with(admin).with(csrf()).param("sendNow","true")
                .header("X-Requested-With","XMLHttpRequest").accept("application/json"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.queued").value(1));
        jdbc.update("delete from reminder_attempt where reminder_key=?", delivered);
        mvc.perform(post(settings).with(admin).with(csrf()).param("count","2").param("dailyTime","00:00","00:01"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(get(settings).with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("00:01")));
        mvc.perform(post(settings).with(admin).with(csrf()).param("count","2").param("dailyTime","00:01","00:01"))
                .andExpect(flash().attributeExists("error"));

        String attempt = """
                {"id":"13866242-99f7-4bd0-92a0-e05ec4901541","occurredAt":"2026-12-04T01:00:00Z",
                 "plate":"TEST-1","maintenance":"Shoot fats","status":"RED","outcome":"Failed",
                 "detail":"Telegram rejected contact","reminderKey":"manual/123"}
                """;
        String endpoint = "/api/v1/maintenance-reminders/attempt";
        mvc.perform(post(endpoint).contentType("application/json").content(attempt)).andExpect(status().isUnauthorized());
        for (int retry = 0; retry < 2; retry++) {
            mvc.perform(post(endpoint).header("X-Reminder-Token","test-secret").contentType("application/json")
                    .content(attempt)).andExpect(status().isNoContent());
        }
        mvc.perform(get(settings + "/history").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("history-placeholder")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Telegram rejected contact"))));
        mvc.perform(get(settings + "/history").with(admin).header("X-Requested-With","XMLHttpRequest").param("outcome","Failed")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Totals by truck (1)\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Delivery attempts (1)\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">0 Sent</li>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">1 Failed</li>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">0 Warning</li>")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("history-ribbon"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A Driver")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("D42")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("tel:+85593486001")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-truck-history")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("rowspan=\"2\"")));
        mvc.perform(get(settings + "/history").with(admin).header("X-Requested-With","XMLHttpRequest")
                        .param("truckView","true").param("plate","TEST-1").param("outcome","Failed"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-deliveries")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Greasing")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Totals by truck"))));
        jdbc.update("""
                insert into reminder_attempt (id, occurred_at, reminder_key, plate, maintenance, status, outcome, detail)
                values (random_uuid(),timestamp '2099-01-01 00:00:00','pipeline/test','TEST-1','Shoot fats','RED','Sent','Accepted by Telegram')
                """);
        for (int reload = 0; reload < 2; reload++) {
            mvc.perform(get(settings + "/history/pipeline").with(admin).param("plate", "TEST-1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.events[0].stage").value("Sent"))
                    .andExpect(jsonPath("$.events[*].stage", org.hamcrest.Matchers.hasItems("Upcoming", "Blocked", "Failed")))
                    .andExpect(jsonPath("$.events[?(@.stage == 'Failed')].detail",
                            org.hamcrest.Matchers.contains("Telegram rejected contact")));
        }
        jdbc.update("delete from reminder_attempt where reminder_key='pipeline/test'");
        mvc.perform(get(settings + "/history/attempts/13866242-99f7-4bd0-92a0-e05ec4901541").with(admin))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Telegram rejected contact")));
        mvc.perform(get(settings + "/history").with(admin).header("X-Requested-With","XMLHttpRequest").param("outcome","Sent")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("No reminders match")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Totals by truck (0)\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-label=\"Delivery attempts (0)\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">0 Sent</li>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">0 Failed</li>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">0 Warning</li>")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("history-ribbon"))));

        // Existing manual entries must also stop matching when one maintenance type becomes normal.
        jdbc.update("update trucks set km_for_fats_shoot=2000, km_for_oils_change=999 where id=?", truck.getId());
        mvc.perform(post(settings).with(admin).with(csrf()).param("sendNow","true")
                .header("X-Requested-With","XMLHttpRequest").accept("application/json"))
                .andExpect(jsonPath("$.queued").value(1));
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret"))
                .andExpect(jsonPath("$[0].maintenance").value("Change oils"))
                .andExpect(jsonPath("$[*].maintenance", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("Change oils"))))
                .andExpect(jsonPath("$[*].status", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("RED"))));
        jdbc.update("update trucks set km_for_fats_shoot=1500, km_for_oils_change=2000 where id=?", truck.getId());
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret"))
                .andExpect(jsonPath("$[0].maintenance").value("Shoot fats"))
                .andExpect(jsonPath("$[*].maintenance", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("Shoot fats"))))
                .andExpect(jsonPath("$[*].status", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("YELLOW"))));
        org.mockito.Mockito.when(directory.all()).thenReturn(java.util.List.of());
        mvc.perform(get(feed).header("X-Reminder-Token","test-secret")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(settings + "/history").with(admin).header("X-Requested-With","XMLHttpRequest").param("outcome","Warning"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("View details")));
    }
}
