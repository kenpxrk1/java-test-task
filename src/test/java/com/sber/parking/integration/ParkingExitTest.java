package com.sber.parking.integration;

import com.sber.parking.AbstractInitialization;
import com.sber.parking.dto.ParkingExitRequestDto;
import com.sber.parking.dto.ParkingExitResponseDto;
import com.sber.parking.entity.ParkingSession;
import com.sber.parking.entity.Vehicle;
import com.sber.parking.entity.VehicleType;
import com.sber.parking.service.ParkingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParkingExitTest extends AbstractInitialization {

    @Autowired
    private ParkingService parkingService;

    @Test
    void shouldReturnBadRequestWhenVehicleNotRegistered() {
        String licensePlate = "UNREG123";
        createVehicleWithoutSession(licensePlate, VehicleType.PASSENGER);

        ParkingExitRequestDto request = ParkingExitRequestDto.builder()
                .licensePlate(licensePlate)
                .build();

        ResponseEntity<String> response = postRequest("/exit", request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode(),
                "Expected BAD_REQUEST when vehicle exists but has no active session");
    }


    @Test
    void shouldReturnBadRequestWhenVehicleAlreadyExited() {
        Vehicle vehicle = createVehicle("B123BC", VehicleType.PASSENGER);
        createSession(vehicle, LocalDateTime.now().minusMinutes(30), LocalDateTime.now().minusMinutes(5));

        ResponseEntity<String> response = postRequest("/exit", exitRequest("B123BC"));

        assertBadRequest(response, "Expected 400 for vehicle that already exited");
    }


    @Test
    void shouldRegisterExitAndSetExitTime() {
        String licensePlate = "C123BC";
        Vehicle vehicle = createVehicle(licensePlate, VehicleType.PASSENGER);
        createActiveSession(vehicle, 30);

        ParkingExitRequestDto request = ParkingExitRequestDto.builder()
                .licensePlate(licensePlate)
                .build();

        ResponseEntity<String> response = postRequest("/exit", request);

        assertEquals(HttpStatus.OK, response.getStatusCode(), "Expected 200 OK for successful exit");

        ParkingSession savedSession = parkingSessionRepository.findByVehicleAndExitTimeIsNull(vehicle).orElse(null);
        assertNull(savedSession, "No open session should exist after exit");

        ParkingSession completedSession = parkingSessionRepository.findAll().stream()
                .filter(s -> s.getVehicle().getLicensePlate().equals(licensePlate))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Session not found"));
        assertNotNull(completedSession.getExitTime(), "Exit time should be set in DB");
    }


    @Test
    void shouldReturnBadRequestWhenVehicleDoesNotExist() {
        ParkingExitRequestDto request = ParkingExitRequestDto.builder()
                .licensePlate("NONEXISTENT")
                .build();

        ResponseEntity<String> response = postRequest("/exit", request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode(),
                "Expected BAD_REQUEST for nonexistent vehicle");
    }

    @Test
    void shouldReturnBadRequestWhenLicensePlateIsEmpty() {
        ParkingExitRequestDto request = ParkingExitRequestDto.builder()
                .licensePlate("")
                .build();

        ResponseEntity<String> response = postRequest("/exit", request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode(),
                "Expected BAD_REQUEST for empty license plate");
    }

    @Test
    void shouldHandleMultipleVehiclesSeparately() {
        Vehicle car1 = createVehicle("CAR1", VehicleType.PASSENGER);
        Vehicle car2 = createVehicle("CAR2", VehicleType.PASSENGER);
        createActiveSession(car1, 20);
        createActiveSession(car2, 10);

        ParkingExitRequestDto request1 = ParkingExitRequestDto.builder().licensePlate("CAR1").build();
        ResponseEntity<String> response1 = postRequest("/exit", request1);
        assertEquals(HttpStatus.OK, response1.getStatusCode(), "Expected OK for CAR1 exit");

        ParkingExitRequestDto request2 = ParkingExitRequestDto.builder().licensePlate("CAR2").build();
        ResponseEntity<String> response2 = postRequest("/exit", request2);
        assertEquals(HttpStatus.OK, response2.getStatusCode(), "Expected OK for CAR2 exit");
    }

    @Test
    void shouldReturnBadRequestWhenRequestIsNull() {
        ResponseEntity<String> response = postRequest("/exit", null);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode(),
                "Expected BAD_REQUEST for null request");
    }

    @Test
    void shouldSetExitTimeCloseToCurrentTime() {
        Vehicle vehicle = createVehicle("TIME123", VehicleType.PASSENGER);
        createActiveSession(vehicle, 15);

        ParkingExitRequestDto request = ParkingExitRequestDto.builder()
                .licensePlate(vehicle.getLicensePlate())
                .build();

        ResponseEntity<ParkingExitResponseDto> response = restTemplate.postForEntity(
                baseUrl + "/exit",
                request,
                ParkingExitResponseDto.class
        );

        assertEquals(HttpStatus.OK, response.getStatusCode(), "Expected OK for valid exit");

        ParkingExitResponseDto body = response.getBody();
        assertNotNull(body.getExitTime(), "Exit time should not be null");
        assertTrue(Duration.between(body.getExitTime(), LocalDateTime.now()).toSeconds() < 5,
                "Exit time should be within 5 seconds of current time");
    }

    @Test
    void testConcurrentExitShouldCauseOptimisticLockException() throws Exception {
        Vehicle vehicle = createVehicle("B123CD", VehicleType.PASSENGER);
        createActiveSession(vehicle, 30);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Callable<String> task = () -> {
            try {
                ParkingExitResponseDto response = parkingService.registerExit(
                        new ParkingExitRequestDto(vehicle.getLicensePlate())
                );
                return "SUCCESS: " + response.getExitTime();
            } catch (Exception e) {
                return "FAIL: " + e.getClass().getSimpleName();
            }
        };

        Future<String> f1 = executor.submit(task);
        Future<String> f2 = executor.submit(task);

        String r1 = f1.get();
        String r2 = f2.get();

        executor.shutdown();

        System.out.println("Result1 = " + r1);
        System.out.println("Result2 = " + r2);

        assertTrue(r1.startsWith("SUCCESS") || r2.startsWith("SUCCESS"));
        assertTrue(r1.startsWith("FAIL") || r2.startsWith("FAIL"));
    }

    @Test
    void shouldThrowExceptionWhenLicensePlateIsNull() {
        ParkingExitRequestDto request = ParkingExitRequestDto.builder()
                .licensePlate(null)
                .build();

        ResponseEntity<String> response = postRequest("/exit", request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode(),
                "Expected BAD_REQUEST when license plate is null");
    }

    @Test
    void shouldThrowExceptionWhenLicensePlateIsEmptyString() {
        ParkingExitRequestDto request = ParkingExitRequestDto.builder()
                .licensePlate("")
                .build();

        ResponseEntity<String> response = postRequest("/exit", request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode(),
                "Expected BAD_REQUEST when license plate is empty string");
    }
}
