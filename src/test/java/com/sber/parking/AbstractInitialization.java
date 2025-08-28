package com.sber.parking;

import com.sber.parking.dto.ParkingEntryRequestDto;
import com.sber.parking.dto.ParkingExitRequestDto;
import com.sber.parking.entity.ParkingSession;
import com.sber.parking.entity.Vehicle;
import com.sber.parking.entity.VehicleType;
import com.sber.parking.repository.ParkingSessionRepository;
import com.sber.parking.repository.VehicleRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.junit.Assert.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class AbstractInitialization {

    @Autowired
    protected TestRestTemplate restTemplate;

    @LocalServerPort
    protected int port;

    @Autowired
    protected VehicleRepository vehicleRepository;

    @Autowired
    protected ParkingSessionRepository parkingSessionRepository;

    protected String baseUrl;

    @BeforeEach
    public void setUp() {
        baseUrl = "http://localhost:" + port + "/api/v1/parking";
        parkingSessionRepository.deleteAll();
        vehicleRepository.deleteAll();
    }

    // ====== FABRICS ======
    protected ParkingExitRequestDto exitRequest(String licensePlate) {
        return ParkingExitRequestDto.builder()
                .licensePlate(licensePlate)
                .build();
    }

    protected ParkingEntryRequestDto entryRequest(String licensePlate, VehicleType type) {
        return ParkingEntryRequestDto.builder()
                .licensePlate(licensePlate)
                .type(type)
                .build();
    }

    protected ParkingSession createActiveSession(Vehicle vehicle, int minutesAgo) {
        ParkingSession session = ParkingSession.builder()
                .vehicle(vehicle)
                .entryTime(LocalDateTime.now().minusMinutes(minutesAgo))
                .build();
        return parkingSessionRepository.save(session);
    }

    // ====== ENTITY BUILDERS ======
    protected Vehicle createVehicle(String licensePlate, VehicleType type) {
        Vehicle vehicle = Vehicle.builder()
                .licensePlate(licensePlate)
                .type(type)
                .build();
        return vehicleRepository.save(vehicle);
    }

    protected ParkingSession createSession(Vehicle vehicle, LocalDateTime entryTime, LocalDateTime exitTime) {
        ParkingSession session = ParkingSession.builder()
                .vehicle(vehicle)
                .entryTime(entryTime)
                .exitTime(exitTime)
                .build();
        return parkingSessionRepository.save(session);
    }

    protected Vehicle createVehicleWithoutSession(String licensePlate, VehicleType type) {
        Vehicle vehicle = Vehicle.builder()
                .licensePlate(licensePlate)
                .type(type)
                .build();
        return vehicleRepository.save(vehicle);
    }

    protected void createParkedVehicle(String licensePlate, VehicleType type, LocalDateTime entryTime) {
        Vehicle v = createVehicle(licensePlate, type);
        createSession(v, entryTime, null);
    }

    // ====== REQUEST HELPERS ======
    protected <T, R> ResponseEntity<R> post(String endpoint, T requestDto, Class<R> responseType) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<T> entity = new HttpEntity<>(requestDto, headers);

        ResponseEntity<R> response = restTemplate.exchange(
                baseUrl + endpoint,
                HttpMethod.POST,
                entity,
                responseType
        );

        System.out.println("Response status: " + response.getStatusCode());
        System.out.println("Response body: " + response.getBody());
        return response;
    }

    protected <T> ResponseEntity<String> postRequest(String endpoint, T requestDto) {
        return post(endpoint, requestDto, String.class);
    }

    // ====== ASSERT HELPERS ======
    protected void assertBadRequest(ResponseEntity<?> response, String message) {
        Assertions.assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode(), message);
    }

    protected void assertOk(ResponseEntity<?> response, String message) {
        Assertions.assertEquals(HttpStatus.OK, response.getStatusCode(), message);
    }
}

