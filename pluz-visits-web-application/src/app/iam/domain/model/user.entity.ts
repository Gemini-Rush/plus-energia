export type Role = 'CONTRACTOR' | 'TECHNICIAN' | 'ASSISTANT';

/** Signed in user with its bearer token. */
export interface User {
  id: number;
  username: string;
  fullName: string;
  role: Role;
  token: string;
}
