import { Doctor } from './doctor.model';
import { Patient } from './patient.model';

export interface Prescription {
  id?: number;
  patientId: number;
  doctorId: number;
  drugName: string;
  dosage: string;
  frequency: string;
  duration: string;
  instructions: string;
  tenantId: string;
  confidenceScore?: number;
  patient?: Patient;
  doctor?: Doctor;
  createdAt?: string;
  updatedAt?: string;
}

export interface CreatePrescriptionRequest {
  patientId: number;
  doctorId: number;
  drugName: string;
  dosage: string;
  frequency: string;
  duration: string;
  instructions: string;
}

export interface ExtractPrescriptionRequest {
  text: string;
}
