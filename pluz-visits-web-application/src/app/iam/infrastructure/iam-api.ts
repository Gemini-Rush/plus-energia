import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { apiUrl } from '../../shared/infrastructure/api-url';
import { SignInCommand } from '../domain/model/sign-in.command';
import { User } from '../domain/model/user.entity';

@Injectable({ providedIn: 'root' })
export class IamApi {
  private readonly http = inject(HttpClient);

  signIn(command: SignInCommand): Observable<User> {
    return this.http.post<User>(apiUrl('/authentication/sign-in'), command);
  }
}
