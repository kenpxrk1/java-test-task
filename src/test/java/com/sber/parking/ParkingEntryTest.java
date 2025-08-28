package com.sber.parking;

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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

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
}

