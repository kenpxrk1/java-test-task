package com.sber.parking.integration;

import com.sber.parking.AbstractInitialization;
import com.sber.parking.dto.ParkingReportResponseDto;
import com.sber.parking.entity.Vehicle;
import com.sber.parking.entity.VehicleType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

class GenerateReportTest extends AbstractInitialization {

    @Test
    void getReport_shouldReturnCorrectStatistics() {
        Vehicle v1 = createVehicle("AAA111", VehicleType.PASSENGER);
        Vehicle v2 = createVehicle("BBB222", VehicleType.PASSENGER);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime oneHourAgo = now.minusHours(1);
        LocalDateTime twoHoursAgo = now.minusHours(2);

        createSession(v1, twoHoursAgo, oneHourAgo);
        createSession(v2, oneHourAgo, now);

        createActiveSession(v1, 30);

        String url = String.format("/report?start_date=%s&end_date=%s",
                twoHoursAgo.minusMinutes(5).format(DateTimeFormatter.ISO_DATE_TIME),
                now.plusMinutes(5).format(DateTimeFormatter.ISO_DATE_TIME));

        ResponseEntity<ParkingReportResponseDto> response =
                restTemplate.getForEntity(baseUrl + url, ParkingReportResponseDto.class);

        assertOk(response, "Expected 200 OK");

        ParkingReportResponseDto report = response.getBody();
        Assertions.assertNotNull(report);

        Assertions.assertEquals(3, report.getTotalEntries(), "Total entries should be 3");
        Assertions.assertEquals(2, report.getTotalExits(), "Total exits should be 2");
        Assertions.assertEquals(60, report.getAverageParkingDurationMinutes(),
                "Average parking duration should be 60 minutes");
    }

    @Test
    void reportShouldReturnZeroAverageDurationWhenNoExits() {
        Vehicle vehicle = createVehicle("AAA123", VehicleType.PASSENGER);
        createActiveSession(vehicle, 30);

        LocalDateTime start = LocalDateTime.now().minusHours(1);
        LocalDateTime end = LocalDateTime.now().plusHours(1);

        ResponseEntity<ParkingReportResponseDto> response = restTemplate.exchange(
                baseUrl + "/report?start_date=" + start + "&end_date=" + end,
                HttpMethod.GET,
                null,
                ParkingReportResponseDto.class
        );

        assertOk(response, "Report should return 200 OK");
        ParkingReportResponseDto body = response.getBody();
        Assertions.assertNotNull(body);
        Assertions.assertEquals(0, body.getAverageParkingDurationMinutes());
        Assertions.assertEquals(1, body.getTotalEntries());
        Assertions.assertEquals(0, body.getTotalExits());
    }
}