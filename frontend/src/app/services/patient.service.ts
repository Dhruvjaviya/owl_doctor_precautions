import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Patient, CreatePatientRequest } from '../models/patient.model';
import { PageResponse } from '../models/page.model';

import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class PatientService {
  private apiUrl = environment.apiUrl + '/v1/patients';

  constructor(private http: HttpClient) {}

  private getHeaders(tenantId: string) {
    return new HttpHeaders({
      'Content-Type': 'application/json',
      'X-Tenant-ID': tenantId
    });
  }

  getPatients(tenantId: string, page: number = 0, size: number = 10): Observable<PageResponse<Patient>> {
    const url = `${this.apiUrl}?page=${page}&size=${size}`;
    return this.http.get<PageResponse<Patient>>(url, { headers: this.getHeaders(tenantId) });
  }

  createPatient(patient: CreatePatientRequest, tenantId: string): Observable<Patient> {
    return this.http.post<Patient>(this.apiUrl, patient, { headers: this.getHeaders(tenantId) });
  }
}
