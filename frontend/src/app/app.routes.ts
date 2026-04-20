import { Routes } from '@angular/router';
import { LayoutComponent } from './components/layout/layout.component';
import { VoicePrescriptionComponent } from './pages/voice-prescription/voice-prescription.component';
import { LoginComponent } from './components/login/login.component';
import { RegisterComponent } from './components/register/register.component';
import { authGuard } from './guards/auth.guard';
import { roleGuard } from './guards/role.guard';

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  { path: 'register', component: RegisterComponent },
  {
    path: '',
    component: LayoutComponent,
    canActivate: [authGuard, roleGuard(['ROLE_DOCTOR', 'ROLE_ADMIN'])],
    children: [
      { path: '', redirectTo: 'voice', pathMatch: 'full' },
      { path: 'voice', component: VoicePrescriptionComponent }
    ]
  },
  { path: '**', redirectTo: 'login' }
];
