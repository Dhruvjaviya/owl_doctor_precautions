# Healthcare AI Backend - API Examples

This document provides example requests to test the backend API using Postman or cURL.

## Prerequisites
- PostgreSQL running on `localhost:5000` with a database named `clinical_ai`
- Database credentials configured as `admin` / `admin`
- Spring Boot application running on `localhost:8080` (use `.\mvnw.cmd spring-boot:run` to start)

All requests require the `X-Tenant-ID` header.

---

## 1. Doctors API

### Create a Doctor
**Endpoint:** `POST http://localhost:8080/doctors`
**Headers:**
`Content-Type: application/json`
`X-Tenant-ID: clinic-a`

**Body:**
```json
{
  "name": "Dr. John Doe"
}
```

### Get All Doctors for Tenant
**Endpoint:** `GET http://localhost:8080/doctors`
**Headers:**
`X-Tenant-ID: clinic-a`

---

## 2. Patients API

### Create a Patient
**Endpoint:** `POST http://localhost:8080/patients`
**Headers:**
`Content-Type: application/json`
`X-Tenant-ID: clinic-a`

**Body:**
```json
{
  "name": "Jane Smith",
  "age": 35
}
```

### Get All Patients for Tenant
**Endpoint:** `GET http://localhost:8080/patients`
**Headers:**
`X-Tenant-ID: clinic-a`

---

## 3. Prescriptions API

### Create a Prescription Manually
**Endpoint:** `POST http://localhost:8080/prescriptions`
**Headers:**
`Content-Type: application/json`
`X-Tenant-ID: clinic-a`

**Body:** (Replace IDs with actual UUIDs returned from previous requests)
```json
{
  "patientId": "123e4567-e89b-12d3-a456-426614174000",
  "doctorId": "123e4567-e89b-12d3-a456-426614174001",
  "drugName": "Amoxicillin",
  "dosage": "500mg",
  "frequency": "Three times a day",
  "duration": "7 Days",
  "instructions": "Take after meals"
}
```

### Get All Prescriptions for Tenant
**Endpoint:** `GET http://localhost:8080/prescriptions`
**Headers:**
`X-Tenant-ID: clinic-a`

### Extract AI Prescription (Simulation)
**Endpoint:** `POST http://localhost:8080/prescriptions/extract`
**Headers:**
`Content-Type: application/json`
`X-Tenant-ID: clinic-a`

**Body:**
```json
{
  "transcriptionText": "patient ko Paracetamol 500mg dena hai twice a day for 5 days"
}
```
*Note: This endpoint will automatically assign the prescription to the first available doctor and patient in the specified tenant.*

---

## Example Success Response (Doctor Creation)
```json
{
    "id": "c9e782ea-2c1b-419d-a461-9f9392e2fb1b",
    "name": "Dr. John Doe",
    "tenantId": "clinic-a",
    "createdAt": "2026-03-16T12:00:00.000"
}
```
