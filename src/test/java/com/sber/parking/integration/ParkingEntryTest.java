package com.sber.parking.integration;

import com.sber.parking.AbstractInitialization;
import com.sber.parking.dto.ParkingEntryRequestDto;
import com.sber.parking.dto.ParkingEntryResponseDto;
import com.sber.parking.entity.ParkingSession;
import com.sber.parking.entity.Vehicle;
import com.sber.parking.entity.VehicleType;
import com.sber.parking.exception.VehicleAlreadyParkedException;
import com.sber.parking.service.ParkingService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.Assert.assertThrows;

class ParkingEntryTest extends AbstractInitialization {

    @Autowired
    private ParkingService parkingService;

    @Test
    void shouldRegisterNewVehicleEntry() {
        ParkingEntryRequestDto request = ParkingEntryRequestDto.builder()
                .licensePlate("NEW123")
                .type(VehicleType.PASSENGER)
                .build();

        ParkingEntryResponseDto response = parkingService.registerEntry(request);

        Assertions.assertNotNull(response.getEntryTime());
        Assertions.assertEquals("NEW123", response.getLicensePlate());

        Vehicle vehicle = vehicleRepository.findById("NEW123").orElseThrow();
        Assertions.assertEquals(VehicleType.PASSENGER, vehicle.getType());

        ParkingSession session = parkingSessionRepository.findByVehicleAndExitTimeIsNull(vehicle).orElseThrow();
        Assertions.assertNotNull(session.getEntryTime());
    }

    @Test
    void shouldThrowWhenVehicleAlreadyParked() {
        String licensePlate = "DUP123";
        createParkedVehicle(licensePlate, VehicleType.PASSENGER, LocalDateTime.now().minusMinutes(10));

        ParkingEntryRequestDto request = ParkingEntryRequestDto.builder()
                .licensePlate(licensePlate)
                .type(VehicleType.PASSENGER)
                .build();

        assertThrows(VehicleAlreadyParkedException.class,
                () -> parkingService.registerEntry(request));
    }

    @Test
    void shouldThrowBadRequestForNullLicensePlate() {
        ParkingEntryRequestDto request = ParkingEntryRequestDto.builder()
                .licensePlate(null)
                .type(VehicleType.PASSENGER)
                .build();

        ResponseEntity<String> response = postRequest("/entry", request);
        Assertions.assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void shouldThrowBadRequestForEmptyLicensePlate() {
        ParkingEntryRequestDto request = ParkingEntryRequestDto.builder()
                .licensePlate("")
                .type(VehicleType.PASSENGER)
                .build();

        ResponseEntity<String> response = postRequest("/entry", request);
        Assertions.assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void shouldThrowWhenVehicleTypeIsNullForNewVehicle() {
        ParkingEntryRequestDto request = ParkingEntryRequestDto.builder()
                .licensePlate("TYPE123")
                .type(null)
                .build();

        assertThrows(Exception.class, () -> parkingService.registerEntry(request));
    }

    @Test
    void concurrentVehicleEntryShouldFailOneThread() throws Exception {
        String licensePlate = "CONC123";

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Callable<String> task = () -> {
            try {
                parkingService.registerEntry(ParkingEntryRequestDto.builder()
                        .licensePlate(licensePlate)
                        .type(VehicleType.PASSENGER)
                        .build());
                return "SUCCESS";
            } catch (VehicleAlreadyParkedException e) {
                return "FAIL";
            }
        };

        Future<String> f1 = executor.submit(task);
        Future<String> f2 = executor.submit(task);

        String r1 = f1.get();
        String r2 = f2.get();
        executor.shutdown();

        Assertions.assertTrue(r1.equals("SUCCESS") ^ r2.equals("SUCCESS"));
    }
}


