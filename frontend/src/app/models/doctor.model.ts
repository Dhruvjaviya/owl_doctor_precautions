export interface Doctor {
  id?: number;
  name: string;
  tenantId: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface CreateDoctorRequest {
  name: string;
}
