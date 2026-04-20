import { Injectable } from '@angular/core';
import {
  HttpRequest,
  HttpHandler,
  HttpEvent,
  HttpInterceptor,
  HttpErrorResponse
} from '@angular/common/http';
import { Observable, BehaviorSubject, catchError, filter, switchMap, take, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { Router } from '@angular/router';

@Injectable()
export class AuthInterceptor implements HttpInterceptor {

  private isRefreshing = false;
  private refreshTokenSubject: BehaviorSubject<any> = new BehaviorSubject<any>(null);

  constructor(private authService: AuthService, private router: Router) {}

  intercept(request: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    let authReq = request;
    const token = this.authService.getToken();
    const tenantId = this.authService.getTenantId();

    let headers = request.headers;

    if (token) {
      headers = headers.set('Authorization', `Bearer ${token}`);
    }
    
    // Some mock UI doesn't send tenant ID, append it if available
    if (tenantId && !request.url.includes('/auth/')) {
        headers = headers.set('X-Tenant-ID', tenantId);
    }

    // Clone request with credentials to allow HttpOnly cookies (for refresh flow)
    authReq = request.clone({
      headers,
      withCredentials: true
    });

    return next.handle(authReq).pipe(
      catchError((error: HttpErrorResponse) => {
        if (error.status === 401 && 
            !authReq.url.includes('auth/login') && 
            !authReq.url.includes('auth/refresh') &&
            !authReq.url.includes('auth/logout')) {
          return this.handle401Error(authReq, next);
        }
        return throwError(() => error);
      })
    );
  }

  private handle401Error(request: HttpRequest<any>, next: HttpHandler) {
    if (!this.isRefreshing) {
      this.isRefreshing = true;
      this.refreshTokenSubject.next(null);

      return this.authService.refreshToken().pipe(
        switchMap((token: any) => {
          this.isRefreshing = false;
          this.refreshTokenSubject.next(token.accessToken);
          
          return next.handle(request.clone({
            headers: request.headers.set('Authorization', `Bearer ${token.accessToken}`)
          }));
        }),
        catchError((err) => {
          this.isRefreshing = false;
          // Refresh token might have expired or is invalid
          this.authService.logout();
          this.router.navigate(['/login']);
          return throwError(() => err);
        })
      );
    } else {
      // Wait while token is being refreshed, then retry request
      return this.refreshTokenSubject.pipe(
        filter(token => token != null),
        take(1),
        switchMap((token) => {
          return next.handle(request.clone({
            headers: request.headers.set('Authorization', `Bearer ${token}`)
          }));
        })
      );
    }
  }
}
