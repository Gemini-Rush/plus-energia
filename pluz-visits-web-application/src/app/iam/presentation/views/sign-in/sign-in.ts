import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IamStore } from '../../../application/iam.store';

@Component({
  selector: 'app-sign-in',
  imports: [FormsModule],
  templateUrl: './sign-in.html',
  styleUrl: './sign-in.css',
})
export class SignIn {
  protected readonly store = inject(IamStore);
  protected username = '';
  protected password = '';
  protected readonly showPassword = signal(false);

  protected submit(): void {
    if (!this.username.trim() || !this.password) return;
    void this.store.signIn({ username: this.username.trim(), password: this.password });
  }

  protected useDemo(): void {
    this.username = 'marco.lara';
    this.password = 'Pluz2026!';
  }
}
