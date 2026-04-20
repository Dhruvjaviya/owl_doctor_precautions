export interface Patient {
  id?: number;
  name: string;
  age: number;
  tenantId: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface CreatePatientRequest {
  name: string;
  age: number;
}
