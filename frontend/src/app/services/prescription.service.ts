import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Prescription, CreatePrescriptionRequest, ExtractPrescriptionRequest } from '../models/prescription.model';
import { PageResponse } from '../models/page.model';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class PrescriptionService {
  private apiUrl = environment.apiUrl + '/v1/prescriptions';

  constructor(private http: HttpClient) {}

  private getHeaders(tenantId: string) {
    return new HttpHeaders({
      'Content-Type': 'application/json',
      'X-Tenant-ID': tenantId
    });
  }

  getPrescriptions(tenantId: string, page: number = 0, size: number = 10): Observable<PageResponse<Prescription>> {
    const url = `${this.apiUrl}?page=${page}&size=${size}`;
    return this.http.get<PageResponse<Prescription>>(url, { headers: this.getHeaders(tenantId) });
  }

  createPrescription(prescription: CreatePrescriptionRequest, tenantId: string): Observable<Prescription> {
    return this.http.post<Prescription>(this.apiUrl, prescription, { headers: this.getHeaders(tenantId) });
  }

  extractPrescription(request: ExtractPrescriptionRequest, tenantId: string): Observable<Prescription> {
    return this.http.post<Prescription>(`${this.apiUrl}/extract`, request, { headers: this.getHeaders(tenantId) });
  }
}
