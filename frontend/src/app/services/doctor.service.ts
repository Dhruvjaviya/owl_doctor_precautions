import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Doctor, CreateDoctorRequest } from '../models/doctor.model';
import { PageResponse } from '../models/page.model';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class DoctorService {
  private apiUrl = environment.apiUrl + '/v1/doctors';

  constructor(private http: HttpClient) {}

  private getHeaders(tenantId: string) {
    return new HttpHeaders({
      'Content-Type': 'application/json',
      'X-Tenant-ID': tenantId
    });
  }

  getDoctors(tenantId: string, page: number = 0, size: number = 10): Observable<PageResponse<Doctor>> {
    const url = `${this.apiUrl}?page=${page}&size=${size}`;
    return this.http.get<PageResponse<Doctor>>(url, { headers: this.getHeaders(tenantId) });
  }

  createDoctor(doctor: CreateDoctorRequest, tenantId: string): Observable<Doctor> {
    return this.http.post<Doctor>(this.apiUrl, doctor, { headers: this.getHeaders(tenantId) });
  }
}
