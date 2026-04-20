import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap, BehaviorSubject } from 'rxjs';
import { environment } from '../../environments/environment';

export interface AuthResponse {
  token: string;        // backend sends 'token'
  accessToken?: string; // fallback alias
  tenantId: string;
  role: string;
  name?: string;
  email?: string;
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private apiUrl = environment.apiUrl + '/v1/auth';
  
  // To keep track of authentication state across app
  private isLoggedInSubject = new BehaviorSubject<boolean>(this.hasToken());

  constructor(private http: HttpClient) {}

  register(data: any): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.apiUrl}/register`, data, { withCredentials: true }).pipe(
      tap(res => this.setSession(res))
    );
  }

  login(data: any): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.apiUrl}/login`, data, { withCredentials: true }).pipe(
      tap(res => this.setSession(res))
    );
  }

  refreshToken(): Observable<AuthResponse> {
    // Calling refresh endpoint with credentials will automatically send HttpOnly cookie
    return this.http.post<AuthResponse>(`${this.apiUrl}/refresh`, {}, { withCredentials: true }).pipe(
      tap(res => this.setSession(res))
    );
  }

  private setSession(authResult: AuthResponse) {
    // Backend returns 'token', support both field names for safety
    const jwt = authResult.token || authResult.accessToken;
    if (authResult && jwt) {
      localStorage.setItem('token', jwt);
      localStorage.setItem('tenantId', authResult.tenantId);
      localStorage.setItem('role', authResult.role);
      if (authResult.name) localStorage.setItem('name', authResult.name);
      if (authResult.email) localStorage.setItem('email', authResult.email);
      this.isLoggedInSubject.next(true);
    }
  }

  logout() {
    this.http.post(`${this.apiUrl}/logout`, {}, { withCredentials: true }).subscribe({
      next: () => this.clearSession(),
      error: () => this.clearSession()
    });
  }

  private clearSession() {
    localStorage.removeItem('token');
    localStorage.removeItem('tenantId');
    localStorage.removeItem('role');
    localStorage.removeItem('name');
    localStorage.removeItem('email');
    this.isLoggedInSubject.next(false);
  }

  isLoggedIn(): Observable<boolean> {
    return this.isLoggedInSubject.asObservable();
  }
  
  hasToken(): boolean {
    const token = localStorage.getItem('token');
    if (!token) return false;
    // Check if the token is expired; if so, clear it
    if (this.isTokenExpired(token)) {
      this.clearSession();
      return false;
    }
    return true;
  }

  /**
   * Decodes a JWT and checks if it has expired.
   * Does NOT verify signature (server still validates that).
   */
  isTokenExpired(token: string): boolean {
    try {
      const payload = JSON.parse(atob(token.split('.')[1]));
      // exp is in seconds, Date.now() in milliseconds
      return payload.exp * 1000 < Date.now();
    } catch (e) {
      // If we can't parse the token, treat it as expired
      return true;
    }
  }

  getToken(): string | null {
    return localStorage.getItem('token');
  }
  
  getTenantId(): string | null {
    return localStorage.getItem('tenantId');
  }

  getUserName(): string | null {
    return localStorage.getItem('name');
  }
}
