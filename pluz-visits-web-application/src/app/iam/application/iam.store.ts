import { computed, inject, Injectable, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { apiErrorMessage } from '../../shared/infrastructure/api-error';
import { SignInCommand } from '../domain/model/sign-in.command';
import { User } from '../domain/model/user.entity';
import { IamApi } from '../infrastructure/iam-api';
import { IamSessionStorage } from '../infrastructure/iam-session.storage';

/** Authentication state of the contractor panel. */
@Injectable({ providedIn: 'root' })
export class IamStore {
  private readonly api = inject(IamApi);
  private readonly storage = inject(IamSessionStorage);
  private readonly router = inject(Router);

  private readonly userSignal = signal<User | null>(this.storage.load());
  private readonly loadingSignal = signal(false);
  private readonly errorSignal = signal<string | null>(null);

  readonly currentUser = this.userSignal.asReadonly();
  readonly loading = this.loadingSignal.asReadonly();
  readonly error = this.errorSignal.asReadonly();
  readonly isAuthenticated = computed(() => this.userSignal() !== null);

  async signIn(command: SignInCommand): Promise<boolean> {
    this.loadingSignal.set(true);
    this.errorSignal.set(null);
    try {
      const user = await firstValueFrom(this.api.signIn(command));
      if (user.role !== 'CONTRACTOR') {
        this.errorSignal.set('Este panel es para coordinadores del contratista. Los técnicos usan la app móvil.');
        return false;
      }
      this.userSignal.set(user);
      this.storage.save(user);
      await this.router.navigateByUrl('/resumen');
      return true;
    } catch (error) {
      this.errorSignal.set(apiErrorMessage(error, 'No se pudo iniciar sesión.'));
      return false;
    } finally {
      this.loadingSignal.set(false);
    }
  }

  signOut(): void {
    this.userSignal.set(null);
    this.storage.clear();
    void this.router.navigateByUrl('/ingresar');
  }
}
