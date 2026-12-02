import { Injectable } from '@angular/core';
import { User } from '../domain/model/user.entity';

const KEY = 'pluz.session';

/** Keeps the session in localStorage so a reload does not sign the coordinator out. */
@Injectable({ providedIn: 'root' })
export class IamSessionStorage {
  load(): User | null {
    try {
      const raw = localStorage.getItem(KEY);
      return raw ? (JSON.parse(raw) as User) : null;
    } catch {
      return null;
    }
  }

  save(user: User): void {
    try {
      localStorage.setItem(KEY, JSON.stringify(user));
    } catch {
      /* storage not available: session lives only in memory */
    }
  }

  clear(): void {
    try {
      localStorage.removeItem(KEY);
    } catch {
      /* ignore */
    }
  }
}
