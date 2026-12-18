import { EdgeBackDirective } from '../core/navigation/edge-back.directive';
import { Component, OnDestroy, computed, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { SanctuaryAuthService } from '../core/auth/sanctuary-auth.service';

type AppLanguage = 'en' | 'es' | 'pl';
type AuthStep = 'landing' | 'login' | 'register' | 'confirm' | 'forgot' | 'reset';

@Component({
  selector: 'app-auth-page',
  standalone: true,
  imports: [FormsModule, EdgeBackDirective],
  styleUrl: './auth-page.component.scss',
  template: `
    <section appEdgeBack [edgeBackEnabled]="step() !== 'landing' && !pending()" (edgeBack)="goBack()" class="screen-card auth-screen glass-card">
      <div class="auth-layout">
        <div class="auth-copy">
          <p class="eyebrow">{{ t('Sanctuary account', 'Cuenta de Sanctuary', 'Konto Sanctuary') }}</p>
          <h2>{{ heading() }}</h2>
          <p>{{ supportingCopy() }}</p>

          <ul class="benefit-list">
            <li>{{ t('Track novenas in progress', 'Rastrea novenas en curso', 'Sledz rozpoczete nowenny') }}</li>
            <li>{{ t('Save favorite saints, novenas, and prayers', 'Guarda santos, novenas y oraciones favoritas', 'Zapisuj ulubionych swietych, nowenny i modlitwy') }}</li>
            <li>{{ t('Resume later on web, iOS, and Android', 'Continúa luego en web, iOS y Android', 'Wracaj pozniej na web, iOS i Android') }}</li>
          </ul>
        </div>

        <article class="auth-panel glass-subtle">
          @if (step() !== 'landing') {
            <button class="text-button" type="button" [disabled]="pending()" (click)="goBack()">
              ← {{ t('Back', 'Atrás', 'Powrót') }}
            </button>
          }

          @if (message()) {
            <p class="configuration-copy">{{ message() }}</p>
          }

          @if (error()) {
            <p class="configuration-copy configuration-copy--warning">{{ error() }}</p>
          }

          @if (step() === 'landing') {
            <div class="choice-stack">
              <button class="choice-card" type="button" [disabled]="pending()" (click)="step.set('login')">
                <span class="choice-card__eyebrow">{{ t('Returning to Sanctuary', 'Volver a Sanctuary', 'Powrót do Sanctuary') }}</span>
                <strong>{{ t('Login', 'Iniciar sesión', 'Logowanie') }}</strong>
                <small>{{ t('Sign in to your saved saints, novenas, prayers, and progress.', 'Inicia sesión para volver a tus santos, novenas, oraciones y progreso.', 'Zaloguj sie do zapisanych swietych, nowenn, modlitw i postepow.') }}</small>
              </button>

              <button class="choice-card choice-card--register" type="button" [disabled]="pending()" (click)="step.set('register')">
                <span class="choice-card__eyebrow">{{ t('New to Sanctuary', 'Nuevo en Sanctuary', 'Nowe konto Sanctuary') }}</span>
                <strong>{{ t('Register', 'Registrarse', 'Rejestracja') }}</strong>
                <small>{{ t('Create a free account to sync your prayer life beautifully across devices.', 'Crea una cuenta gratuita para sincronizar tu vida de oración entre dispositivos.', 'Utworz darmowe konto, aby pieknie synchronizowac zycie modlitwy miedzy urzadzeniami.') }}</small>
              </button>
            </div>
          }

          @if (step() === 'login') {
            <form class="auth-form" (ngSubmit)="submitLogin()">
              <div class="panel-heading">
                <h3>{{ t('Login', 'Iniciar sesión', 'Logowanie') }}</h3>
                <p>{{ t('Welcome back. Enter your email and password to continue.', 'Bienvenido de nuevo. Ingresa tu correo y contraseña para continuar.', 'Witaj ponownie. Wpisz email i haslo, aby kontynuowac.') }}</p>
              </div>

              <label class="field">
                <span>{{ t('Email', 'Correo', 'Email') }}</span>
                <div class="password-control text-control">
                  <input type="email" #loginEmailInput [(ngModel)]="loginEmail" name="loginEmail" autocomplete="email" />
                  @if (loginEmail) {
                    <div class="password-actions"><button class="password-icon-button" type="button" [attr.aria-label]="t('Clear email', 'Borrar correo', 'Wyczyść email')" (click)="loginEmail = ''; loginEmailInput.focus()"><span aria-hidden="true">×</span></button></div>
                  }
                </div>
              </label>

              <label class="field">
                <span>{{ t('Password', 'Contraseña', 'Hasło') }}</span>
                <div class="password-control">
                  <input [type]="showLoginPassword ? 'text' : 'password'" #loginPasswordInput [(ngModel)]="loginPassword" name="loginPassword" autocomplete="current-password" spellcheck="false" autocorrect="off" autocapitalize="none" />
                  <div class="password-actions">
                    @if (loginPassword) {
                      <button class="password-icon-button" type="button" [attr.aria-label]="t('Clear password', 'Borrar contraseña', 'Wyczyść hasło')" (click)="loginPassword = ''; showLoginPassword = false; loginPasswordInput.focus()">
                        <span aria-hidden="true">×</span>
                      </button>
                    }
                    <button class="password-icon-button" type="button" [attr.aria-label]="showLoginPassword ? t('Hide password', 'Ocultar contraseña', 'Ukryj hasło') : t('Show password', 'Mostrar contraseña', 'Pokaż hasło')" (click)="showLoginPassword = !showLoginPassword">
                      <span class="password-eye" [class.password-eye--hidden]="showLoginPassword" aria-hidden="true"></span>
                    </button>
                  </div>
                </div>
              </label>

              <button class="text-button" type="button" [disabled]="pending()" (click)="openForgotPassword()">
                {{ t('Forgot password?', '¿Olvidaste tu contraseña?', 'Nie pamiętasz hasła?') }}
              </button>

              <button class="primary-action" type="submit" [disabled]="pending()">
                @if (pending()) {
                  <span class="button-spinner" aria-hidden="true"></span>
                }
                <span>{{ pending() ? t('Signing in…', 'Entrando…', 'Logowanie…') : t('Login', 'Iniciar sesión', 'Zaloguj się') }}</span>
              </button>
            </form>
          }

          @if (step() === 'register') {
            <form class="auth-form" (ngSubmit)="submitRegister()">
              <div class="panel-heading">
                <h3>{{ t('Register', 'Registrarse', 'Rejestracja') }}</h3>
                <p>{{ t('Create your Sanctuary account with the name people should actually see.', 'Crea tu cuenta de Sanctuary con el nombre que las personas realmente deben ver.', 'Utworz konto Sanctuary z imieniem i nazwiskiem, ktore ludzie naprawde zobacza.') }}</p>
              </div>

              <div class="field-grid">
                <label class="field">
                  <span>{{ t('First name', 'Nombre', 'Imię') }}</span>
                  <div class="password-control text-control">
                    <input type="text" #registerFirstNameInput [(ngModel)]="registerFirstName" name="registerFirstName" autocomplete="given-name" />
                    @if (registerFirstName) {
                      <div class="password-actions"><button class="password-icon-button" type="button" [attr.aria-label]="t('Clear first name', 'Borrar nombre', 'Wyczyść imię')" (click)="registerFirstName = ''; registerFirstNameInput.focus()"><span aria-hidden="true">×</span></button></div>
                    }
                  </div>
                </label>

                <label class="field">
                  <span>{{ t('Last name', 'Apellido', 'Nazwisko') }}</span>
                  <div class="password-control text-control">
                    <input type="text" #registerLastNameInput [(ngModel)]="registerLastName" name="registerLastName" autocomplete="family-name" />
                    @if (registerLastName) {
                      <div class="password-actions"><button class="password-icon-button" type="button" [attr.aria-label]="t('Clear last name', 'Borrar apellido', 'Wyczyść nazwisko')" (click)="registerLastName = ''; registerLastNameInput.focus()"><span aria-hidden="true">×</span></button></div>
                    }
                  </div>
                </label>
              </div>

              <label class="field">
                <span>{{ t('Email', 'Correo', 'Email') }}</span>
                <div class="password-control text-control">
                  <input type="email" #registerEmailInput [(ngModel)]="registerEmail" name="registerEmail" autocomplete="email" />
                  @if (registerEmail) {
                    <div class="password-actions"><button class="password-icon-button" type="button" [attr.aria-label]="t('Clear email', 'Borrar correo', 'Wyczyść email')" (click)="registerEmail = ''; registerEmailInput.focus()"><span aria-hidden="true">×</span></button></div>
                  }
                </div>
              </label>

              <div class="field-grid">
                <label class="field">
                  <span>{{ t('Password', 'Contraseña', 'Hasło') }}</span>
                  <div class="password-control">
                    <input [type]="showRegisterPassword ? 'text' : 'password'" #registerPasswordInput [(ngModel)]="registerPassword" name="registerPassword" autocomplete="new-password" spellcheck="false" autocorrect="off" autocapitalize="none" />
                    <div class="password-actions">
                      @if (registerPassword) {
                        <button class="password-icon-button" type="button" [attr.aria-label]="t('Clear password', 'Borrar contraseña', 'Wyczyść hasło')" (click)="registerPassword = ''; showRegisterPassword = false; registerPasswordInput.focus()">
                          <span aria-hidden="true">×</span>
                        </button>
                      }
                      <button class="password-icon-button" type="button" [attr.aria-label]="showRegisterPassword ? t('Hide password', 'Ocultar contraseña', 'Ukryj hasło') : t('Show password', 'Mostrar contraseña', 'Pokaż hasło')" (click)="showRegisterPassword = !showRegisterPassword">
                        <span class="password-eye" [class.password-eye--hidden]="showRegisterPassword" aria-hidden="true"></span>
                      </button>
                    </div>
                  </div>
                </label>

                <label class="field">
                  <span>{{ t('Confirm password', 'Confirmar contraseña', 'Potwierdź hasło') }}</span>
                  <div class="password-control">
                    <input [type]="showRegisterPasswordConfirmation ? 'text' : 'password'" #registerPasswordConfirmationInput [(ngModel)]="registerPasswordConfirmation" name="registerPasswordConfirmation" autocomplete="new-password" spellcheck="false" autocorrect="off" autocapitalize="none" />
                    <div class="password-actions">
                      @if (registerPasswordConfirmation) {
                        <button class="password-icon-button" type="button" [attr.aria-label]="t('Clear password', 'Borrar contraseña', 'Wyczyść hasło')" (click)="registerPasswordConfirmation = ''; showRegisterPasswordConfirmation = false; registerPasswordConfirmationInput.focus()">
                          <span aria-hidden="true">×</span>
                        </button>
                      }
                      <button class="password-icon-button" type="button" [attr.aria-label]="showRegisterPasswordConfirmation ? t('Hide password', 'Ocultar contraseña', 'Ukryj hasło') : t('Show password', 'Mostrar contraseña', 'Pokaż hasło')" (click)="showRegisterPasswordConfirmation = !showRegisterPasswordConfirmation">
                        <span class="password-eye" [class.password-eye--hidden]="showRegisterPasswordConfirmation" aria-hidden="true"></span>
                      </button>
                    </div>
                  </div>
                </label>
              </div>

              <section class="password-panel glass-subtle" [class.password-panel--ready]="isPasswordReady()">
                <div class="password-panel__header">
                  <strong>{{ t('Password strength', 'Seguridad de contraseña', 'Siła hasła') }}</strong>
                  <span [class.password-score--ready]="isPasswordReady()">{{ passwordStrengthLabel() }}</span>
                </div>

                <div class="password-checklist">
                  @for (rule of passwordRules(); track rule.label) {
                    <div class="password-check" [class.password-check--met]="rule.met">
                      <span class="password-check__icon">{{ rule.met ? '✓' : '•' }}</span>
                      <span>{{ rule.label }}</span>
                    </div>
                  }
                </div>

                <div class="password-match" [class.password-match--ready]="passwordsMatch() && !!registerPasswordConfirmation">
                  {{
                    passwordsMatch() && registerPasswordConfirmation
                      ? t('Passwords match.', 'Las contraseñas coinciden.', 'Hasła są zgodne.')
                      : t('Passwords must match before you can create the account.', 'Las contraseñas deben coincidir antes de crear la cuenta.', 'Hasła muszą się zgadzać przed utworzeniem konta.')
                  }}
                </div>
              </section>

              <button class="primary-action" type="submit" [disabled]="pending() || !isPasswordReady() || !passwordsMatch()">
                @if (pending()) {
                  <span class="button-spinner" aria-hidden="true"></span>
                }
                <span>{{ pending() ? t('Creating account…', 'Creando cuenta…', 'Tworzenie konta…') : t('Create account', 'Crear cuenta', 'Utwórz konto') }}</span>
              </button>
            </form>
          }

          @if (step() === 'confirm') {
            <form class="auth-form" (ngSubmit)="submitConfirmation()">
              <div class="panel-heading">
                <h3>{{ t('Confirm your account', 'Confirma tu cuenta', 'Potwierdź konto') }}</h3>
                <p>
                  {{
                    t(
                      'We sent a confirmation code to',
                      'Enviamos un código de confirmación a',
                      'Wysłaliśmy kod potwierdzający na'
                    )
                  }}
                  <strong>{{ confirmationEmail }}</strong>.
                </p>
              </div>

              <label class="field">
                <span>{{ t('Verification code', 'Código de verificación', 'Kod weryfikacyjny') }}</span>
                <div class="password-control text-control">
                  <input type="text" #confirmationCodeInput [(ngModel)]="confirmationCode" name="confirmationCode" autocomplete="one-time-code" inputmode="numeric" />
                  @if (confirmationCode) {
                    <div class="password-actions"><button class="password-icon-button" type="button" [attr.aria-label]="t('Clear confirmation code', 'Borrar código de confirmación', 'Wyczyść kod potwierdzający')" (click)="confirmationCode = ''; confirmationCodeInput.focus()"><span aria-hidden="true">×</span></button></div>
                  }
                </div>
              </label>

              <button class="primary-action" type="submit" [disabled]="pending()">
                @if (pending()) {
                  <span class="button-spinner" aria-hidden="true"></span>
                }
                <span>{{ pending() ? t('Confirming…', 'Confirmando…', 'Potwierdzanie…') : t('Confirm account', 'Confirmar cuenta', 'Potwierdź konto') }}</span>
              </button>

              <button class="secondary-action" type="button" [disabled]="pending()" (click)="resendCode()">
                @if (pending()) {
                  <span class="button-spinner button-spinner--subtle" aria-hidden="true"></span>
                }
                <span>{{ pending() ? t('Sending…', 'Enviando…', 'Wysyłanie…') : t('Send a new code', 'Enviar un código nuevo', 'Wyślij nowy kod') }}</span>
              </button>
            </form>
          }

          @if (step() === 'forgot') {
            <form class="auth-form" (ngSubmit)="submitForgotPassword()">
              <div class="panel-heading">
                <h3>{{ t('Reset your password', 'Restablece tu contraseña', 'Zresetuj hasło') }}</h3>
                <p>{{ t('Enter your email and we will send a reset code you can use right away.', 'Ingresa tu correo y enviaremos un código de restablecimiento que podrás usar enseguida.', 'Wpisz email, a wyślemy kod resetujący, którego możesz od razu użyć.') }}</p>
              </div>

              <label class="field">
                <span>{{ t('Email', 'Correo', 'Email') }}</span>
                <div class="password-control text-control">
                  <input type="email" #forgotEmailInput [(ngModel)]="forgotEmail" name="forgotEmail" autocomplete="email" />
                  @if (forgotEmail) {
                    <div class="password-actions"><button class="password-icon-button" type="button" [attr.aria-label]="t('Clear email', 'Borrar correo', 'Wyczyść email')" (click)="forgotEmail = ''; forgotEmailInput.focus()"><span aria-hidden="true">×</span></button></div>
                  }
                </div>
              </label>

              <button class="primary-action" type="submit" [disabled]="pending()">
                @if (pending()) {
                  <span class="button-spinner" aria-hidden="true"></span>
                }
                <span>{{ pending() ? t('Sending code…', 'Enviando código…', 'Wysyłanie kodu…') : t('Send reset code', 'Enviar código', 'Wyślij kod') }}</span>
              </button>
            </form>
          }

          @if (step() === 'reset') {
            <form class="auth-form" (ngSubmit)="submitResetPassword()">
              <div class="panel-heading">
                <h3>{{ t('Choose a new password', 'Elige una nueva contraseña', 'Wybierz nowe hasło') }}</h3>
                <p>
                  {{
                    t(
                      'Enter the reset code we sent to',
                      'Ingresa el código que enviamos a',
                      'Wpisz kod resetujący wysłany na'
                    )
                  }}
                  <strong>{{ resetEmail }}</strong>.
                </p>
              </div>

              <label class="field">
                <span>{{ t('Reset code', 'Código de restablecimiento', 'Kod resetujący') }}</span>
                <div class="password-control text-control">
                  <input type="text" #resetCodeInput [(ngModel)]="resetCode" name="resetCode" autocomplete="one-time-code" inputmode="numeric" />
                  @if (resetCode) {
                    <div class="password-actions"><button class="password-icon-button" type="button" [attr.aria-label]="t('Clear reset code', 'Borrar código de restablecimiento', 'Wyczyść kod resetujący')" (click)="resetCode = ''; resetCodeInput.focus()"><span aria-hidden="true">×</span></button></div>
                  }
                </div>
              </label>

              <div class="field-grid">
                <label class="field">
                  <span>{{ t('New password', 'Nueva contraseña', 'Nowe hasło') }}</span>
                  <div class="password-control">
                    <input [type]="showResetPassword ? 'text' : 'password'" #resetPasswordInput [(ngModel)]="resetPassword" name="resetPassword" autocomplete="new-password" spellcheck="false" autocorrect="off" autocapitalize="none" />
                    <div class="password-actions">
                      @if (resetPassword) {
                        <button class="password-icon-button" type="button" [attr.aria-label]="t('Clear password', 'Borrar contraseña', 'Wyczyść hasło')" (click)="resetPassword = ''; showResetPassword = false; resetPasswordInput.focus()">
                          <span aria-hidden="true">×</span>
                        </button>
                      }
                      <button class="password-icon-button" type="button" [attr.aria-label]="showResetPassword ? t('Hide password', 'Ocultar contraseña', 'Ukryj hasło') : t('Show password', 'Mostrar contraseña', 'Pokaż hasło')" (click)="showResetPassword = !showResetPassword">
                        <span class="password-eye" [class.password-eye--hidden]="showResetPassword" aria-hidden="true"></span>
                      </button>
                    </div>
                  </div>
                </label>

                <label class="field">
                  <span>{{ t('Confirm new password', 'Confirmar nueva contraseña', 'Potwierdź nowe hasło') }}</span>
                  <div class="password-control">
                    <input [type]="showResetPasswordConfirmation ? 'text' : 'password'" #resetPasswordConfirmationInput [(ngModel)]="resetPasswordConfirmation" name="resetPasswordConfirmation" autocomplete="new-password" spellcheck="false" autocorrect="off" autocapitalize="none" />
                    <div class="password-actions">
                      @if (resetPasswordConfirmation) {
                        <button class="password-icon-button" type="button" [attr.aria-label]="t('Clear password', 'Borrar contraseña', 'Wyczyść hasło')" (click)="resetPasswordConfirmation = ''; showResetPasswordConfirmation = false; resetPasswordConfirmationInput.focus()">
                          <span aria-hidden="true">×</span>
                        </button>
                      }
                      <button class="password-icon-button" type="button" [attr.aria-label]="showResetPasswordConfirmation ? t('Hide password', 'Ocultar contraseña', 'Ukryj hasło') : t('Show password', 'Mostrar contraseña', 'Pokaż hasło')" (click)="showResetPasswordConfirmation = !showResetPasswordConfirmation">
                        <span class="password-eye" [class.password-eye--hidden]="showResetPasswordConfirmation" aria-hidden="true"></span>
                      </button>
                    </div>
                  </div>
                </label>
              </div>

              <section class="password-panel glass-subtle" [class.password-panel--ready]="isResetPasswordReady()">
                <div class="password-panel__header">
                  <strong>{{ t('Password strength', 'Seguridad de contraseña', 'Siła hasła') }}</strong>
                  <span [class.password-score--ready]="isResetPasswordReady()">{{ resetPasswordStrengthLabel() }}</span>
                </div>

                <div class="password-checklist">
                  @for (rule of resetPasswordRules(); track rule.label) {
                    <div class="password-check" [class.password-check--met]="rule.met">
                      <span class="password-check__icon">{{ rule.met ? '✓' : '•' }}</span>
                      <span>{{ rule.label }}</span>
                    </div>
                  }
                </div>

                <div class="password-match" [class.password-match--ready]="resetPasswordsMatch() && !!resetPasswordConfirmation">
                  {{
                    resetPasswordsMatch() && resetPasswordConfirmation
                      ? t('Passwords match.', 'Las contraseñas coinciden.', 'Hasła są zgodne.')
                      : t('Passwords must match before you can save the new password.', 'Las contraseñas deben coincidir antes de guardar la nueva contraseña.', 'Hasła muszą się zgadzać przed zapisaniem nowego hasła.')
                  }}
                </div>
              </section>

              <button class="primary-action" type="submit" [disabled]="pending() || !isResetPasswordReady() || !resetPasswordsMatch() || !resetCode.trim()">
                @if (pending()) {
                  <span class="button-spinner" aria-hidden="true"></span>
                }
                <span>{{ pending() ? t('Updating password…', 'Actualizando contraseña…', 'Aktualizowanie hasła…') : t('Save new password', 'Guardar nueva contraseña', 'Zapisz nowe hasło') }}</span>
              </button>

              <button class="secondary-action" type="button" [disabled]="pending()" (click)="resendResetCode()">
                @if (pending()) {
                  <span class="button-spinner button-spinner--subtle" aria-hidden="true"></span>
                }
                <span>{{ pending() ? t('Sending…', 'Enviando…', 'Wysyłanie…') : t('Send a new reset code', 'Enviar un nuevo código', 'Wyślij nowy kod resetujący') }}</span>
              </button>
            </form>
          }
        </article>
      </div>
    </section>
  `,
})
export class AuthPageComponent implements OnDestroy {
  readonly currentLanguage = input<AppLanguage>('en');
  readonly isConfigured = input<boolean>(false);
  readonly initialStep = input<AuthStep>('landing');
  readonly authenticated = output<void>();

  private readonly auth = inject(SanctuaryAuthService);

  protected readonly step = signal<AuthStep>('landing');
  protected readonly pending = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);

  constructor() {
    effect(() => { this.clearForm(); this.step.set(this.initialStep()); });
  }

  protected loginEmail = '';
  protected loginPassword = '';
  protected registerFirstName = '';
  protected registerLastName = '';
  protected registerEmail = '';
  protected registerPassword = '';
  protected registerPasswordConfirmation = '';
  protected confirmationCode = '';
  protected confirmationEmail = '';
  protected forgotEmail = '';
  protected resetEmail = '';
  protected resetCode = '';
  protected resetPassword = '';
  protected resetPasswordConfirmation = '';
  protected showLoginPassword = false;
  protected showRegisterPassword = false;
  protected showRegisterPasswordConfirmation = false;
  protected showResetPassword = false;
  protected showResetPasswordConfirmation = false;

  protected passwordRules(): Array<{ label: string; met: boolean }> {
    return this.passwordRulesFor(this.registerPassword);
  }

  protected resetPasswordRules(): Array<{ label: string; met: boolean }> {
    return this.passwordRulesFor(this.resetPassword);
  }

  private passwordRulesFor(password: string): Array<{ label: string; met: boolean }> {
    return [
      {
        label: this.t('At least 10 characters', 'Al menos 10 caracteres', 'Co najmniej 10 znaków'),
        met: password.length >= 10,
      },
      {
        label: this.t('One uppercase letter', 'Una letra mayúscula', 'Jedna wielka litera'),
        met: /[A-Z]/.test(password),
      },
      {
        label: this.t('One lowercase letter', 'Una letra minúscula', 'Jedna mała litera'),
        met: /[a-z]/.test(password),
      },
      {
        label: this.t('One number', 'Un número', 'Jedna cyfra'),
        met: /\d/.test(password),
      },
    ];
  }

  protected passwordsMatch(): boolean {
    return this.registerPassword === this.registerPasswordConfirmation;
  }

  protected resetPasswordsMatch(): boolean {
    return this.resetPassword === this.resetPasswordConfirmation;
  }

  protected isPasswordReady(): boolean {
    return this.passwordRules().every((rule) => rule.met);
  }

  protected isResetPasswordReady(): boolean {
    return this.resetPasswordRules().every((rule) => rule.met);
  }

  protected passwordStrengthLabel(): string {
    return this.passwordStrengthLabelFor(this.passwordRules());
  }

  protected resetPasswordStrengthLabel(): string {
    return this.passwordStrengthLabelFor(this.resetPasswordRules());
  }

  private passwordStrengthLabelFor(rules: Array<{ label: string; met: boolean }>): string {
    const metCount = rules.filter((rule) => rule.met).length;
    if (metCount === rules.length) {
      return this.t('Ready', 'Lista', 'Gotowe');
    }
    if (metCount >= 4) {
      return this.t('Almost there', 'Casi lista', 'Prawie gotowe');
    }
    if (metCount >= 2) {
      return this.t('Needs work', 'Necesita trabajo', 'Wymaga poprawy');
    }
    return this.t('Too weak', 'Demasiado débil', 'Za słabe');
  }

  protected readonly heading = computed(() => {
    switch (this.step()) {
      case 'login':
        return this.t('Welcome back', 'Bienvenido de nuevo', 'Witaj ponownie');
      case 'register':
        return this.t('Create your Sanctuary account', 'Crea tu cuenta de Sanctuary', 'Utwórz konto Sanctuary');
      case 'confirm':
        return this.t('Confirm your account', 'Confirma tu cuenta', 'Potwierdź konto');
      default:
        return this.t('Choose your way in', 'Elige cómo entrar', 'Wybierz drogę wejścia');
    }
  });

  protected readonly supportingCopy = computed(() => {
    switch (this.step()) {
      case 'login':
        return this.t(
          'Everything you have saved in Sanctuary should feel close, calm, and ready to continue.',
          'Todo lo que guardaste en Sanctuary debe sentirse cerca, en calma y listo para continuar.',
          'Wszystko, co zapisano w Sanctuary, powinno być blisko, spokojne i gotowe do kontynuacji.'
        );
      case 'register':
        return this.t(
          'A real account gives you a real home for your favorites, novena progress, and future reminders.',
          'Una cuenta real te da un hogar verdadero para tus favoritos, el progreso de novenas y futuros recordatorios.',
          'Prawdziwe konto daje prawdziwy dom dla ulubionych, postępów nowenn i przyszłych przypomnień.'
        );
      case 'confirm':
        return this.t(
          'One more step and your Sanctuary account is ready.',
          'Un paso más y tu cuenta de Sanctuary estará lista.',
          'Jeszcze jeden krok i konto Sanctuary będzie gotowe.'
        );
      case 'forgot':
        return this.t(
          'Reset your password calmly',
          'Restablece tu contraseña con calma',
          'Spokojnie zresetuj hasło'
        );
      case 'reset':
        return this.t(
          'Choose a secure new password',
          'Elige una nueva contraseña segura',
          'Wybierz bezpieczne nowe hasło'
        );
      default:
        return this.t(
          'Choose login if you already belong here, or register if this is the beginning of your Sanctuary.',
          'Elige iniciar sesión si ya perteneces aquí, o regístrate si este es el comienzo de tu Sanctuary.',
          'Wybierz logowanie, jeśli już tu należysz, albo rejestrację, jeśli to początek twojego Sanctuary.'
        );
    }
  });

  protected async submitLogin(): Promise<void> {
    if (this.pending()) {
      return;
    }

    if (!this.validateConfigured()) {
      return;
    }

    if (!this.loginEmail.trim() || !this.loginPassword.trim()) {
      this.error.set(this.t('Enter your email and password.', 'Ingresa tu correo y contraseña.', 'Wpisz email i hasło.'));
      return;
    }

    const generation = this.formGeneration;
    this.pending.set(true);
    this.error.set(null);
    this.message.set(null);

    try {
      await this.auth.login({
        email: this.loginEmail.trim(),
        password: this.loginPassword,
      });
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      if (this.auth.state().status === 'authenticated') {
        this.clearForm();
        this.authenticated.emit();
      } else {
        this.error.set(
          this.auth.state().message ??
            this.t('Sanctuary could not sign you in.', 'Sanctuary no pudo iniciar tu sesión.', 'Sanctuary nie mogło Cię zalogować.')
        );
      }
    } catch {
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.error.set(this.auth.state().message);
    }
  }

  protected async submitRegister(): Promise<void> {
    if (this.pending()) {
      return;
    }

    if (!this.validateConfigured()) {
      return;
    }

    if (!this.registerFirstName.trim() || !this.registerLastName.trim() || !this.registerEmail.trim() || !this.registerPassword) {
      this.error.set(this.t('Complete every field before creating your account.', 'Completa todos los campos antes de crear tu cuenta.', 'Uzupełnij wszystkie pola przed utworzeniem konta.'));
      return;
    }

    if (this.registerPassword !== this.registerPasswordConfirmation) {
      this.error.set(this.t('Your password confirmation does not match.', 'La confirmación de tu contraseña no coincide.', 'Potwierdzenie hasła nie pasuje.'));
      return;
    }

    if (!this.isPasswordReady()) {
      this.error.set(
        this.t(
          'Choose a password that matches every requirement below before creating your account.',
          'Elige una contraseña que cumpla todos los requisitos antes de crear tu cuenta.',
          'Wybierz hasło spełniające wszystkie wymagania poniżej przed utworzeniem konta.'
        )
      );
      return;
    }

    const generation = this.formGeneration;
    this.pending.set(true);
    this.error.set(null);
    this.message.set(null);

    try {
      const result = await this.auth.register({
        firstName: this.registerFirstName.trim(),
        lastName: this.registerLastName.trim(),
        email: this.registerEmail.trim(),
        password: this.registerPassword,
      });
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.confirmationEmail = result.email;
      this.confirmationCode = '';
      this.message.set(this.t('Your account is almost ready. Enter the confirmation code we emailed you.', 'Tu cuenta casi está lista. Ingresa el código de confirmación que te enviamos por correo.', 'Twoje konto jest prawie gotowe. Wpisz kod potwierdzający wysłany e-mailem.'));
      this.clearSecrets(true);
      this.step.set('confirm');
    } catch {
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.error.set(this.auth.state().message);
    }
  }

  protected async submitConfirmation(): Promise<void> {
    if (this.pending()) {
      return;
    }

    if (!this.confirmationEmail || !this.confirmationCode.trim()) {
      this.error.set(this.t('Enter the confirmation code from your email.', 'Ingresa el código de confirmación de tu correo.', 'Wpisz kod potwierdzający z wiadomości e-mail.'));
      return;
    }

    const generation = this.formGeneration;
    this.pending.set(true);
    this.error.set(null);

    try {
      await this.auth.confirmRegistration({
        email: this.confirmationEmail,
        code: this.confirmationCode.trim(),
      });
      if (this.destroyed || generation !== this.formGeneration) return;
      const email = this.confirmationEmail;
      const password = this.registerPassword;

      if (password) {
        try {
          await this.auth.login({
            email,
            password,
          });
      if (this.destroyed || generation !== this.formGeneration) return;
          if (this.auth.state().status === 'authenticated') {
            this.pending.set(false);
            this.message.set(null);
            this.clearForm();
        this.authenticated.emit();
            return;
          }
        } catch {
      if (this.destroyed || generation !== this.formGeneration) return;
          // Fall back to the login screen with the confirmed email prefilled.
        }
      }

      this.pending.set(false);
      this.message.set(
        this.t(
          'Your account is confirmed. Please sign in to continue.',
          'Tu cuenta está confirmada. Inicia sesión para continuar.',
          'Twoje konto zostało potwierdzone. Zaloguj się, aby kontynuować.'
        )
      );
      this.step.set('login');
      this.loginEmail = email;
      this.loginPassword = '';
      this.confirmationCode = '';
    } catch {
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.error.set(this.auth.state().message);
    }
  }

  protected async resendCode(): Promise<void> {
    if (this.pending()) {
      return;
    }

    if (!this.confirmationEmail) {
      return;
    }

    const generation = this.formGeneration;
    this.pending.set(true);
    this.error.set(null);

    try {
      const message = await this.auth.resendConfirmation(this.confirmationEmail);
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.message.set(message);
    } catch {
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.error.set(this.auth.state().message);
    }
  }

  protected openForgotPassword(): void {
    if (this.pending()) {
      return;
    }

    this.error.set(null);
    this.message.set(null);
    const email = this.loginEmail.trim();
    this.clearForm();
    this.forgotEmail = email;
    this.step.set('forgot');
  }

  protected async submitForgotPassword(): Promise<void> {
    if (this.pending()) {
      return;
    }

    if (!this.validateConfigured()) {
      return;
    }

    if (!this.forgotEmail.trim()) {
      this.error.set(this.t('Enter your email so we know where to send the reset code.', 'Ingresa tu correo para saber dónde enviar el código.', 'Wpisz email, abyśmy wiedzieli, gdzie wysłać kod resetujący.'));
      return;
    }

    const generation = this.formGeneration;
    this.pending.set(true);
    this.error.set(null);
    this.message.set(null);

    try {
      const email = this.forgotEmail.trim();
      const message = await this.auth.forgotPassword({ email });
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.message.set(message);
      this.resetEmail = email;
      this.resetCode = '';
      this.resetPassword = '';
      this.resetPasswordConfirmation = '';
      this.step.set('reset');
    } catch {
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.error.set(this.auth.state().message);
    }
  }

  protected async resendResetCode(): Promise<void> {
    if (this.pending()) {
      return;
    }

    if (!this.resetEmail.trim()) {
      return;
    }

    const generation = this.formGeneration;
    this.pending.set(true);
    this.error.set(null);

    try {
      const message = await this.auth.forgotPassword({ email: this.resetEmail.trim() });
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.message.set(message);
    } catch {
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.error.set(this.auth.state().message);
    }
  }

  protected async submitResetPassword(): Promise<void> {
    if (this.pending()) {
      return;
    }

    if (!this.resetEmail.trim() || !this.resetCode.trim()) {
      this.error.set(this.t('Enter the reset code from your email.', 'Ingresa el código de restablecimiento de tu correo.', 'Wpisz kod resetujący z wiadomości e-mail.'));
      return;
    }

    if (!this.isResetPasswordReady()) {
      this.error.set(
        this.t(
          'Choose a password that matches every requirement below before saving it.',
          'Elige una contraseña que cumpla todos los requisitos antes de guardarla.',
          'Wybierz hasło spełniające wszystkie wymagania poniżej przed zapisaniem.'
        )
      );
      return;
    }

    if (!this.resetPasswordsMatch()) {
      this.error.set(this.t('Your password confirmation does not match.', 'La confirmación de tu contraseña no coincide.', 'Potwierdzenie hasła nie pasuje.'));
      return;
    }

    const generation = this.formGeneration;
    this.pending.set(true);
    this.error.set(null);

    try {
      const email = this.resetEmail.trim();
      await this.auth.resetPassword({
        email,
        code: this.resetCode.trim(),
        newPassword: this.resetPassword,
      });
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.resetCode = '';
      this.resetPassword = '';
      this.resetPasswordConfirmation = '';
      this.forgotEmail = email;
      this.clearForm();
      this.authenticated.emit();
    } catch {
      if (this.destroyed || generation !== this.formGeneration) return;
      this.pending.set(false);
      this.error.set(this.auth.state().message);
    }
  }

  private destroyed = false;
  private formGeneration = 0;

  ngOnDestroy(): void {
    this.destroyed = true;
    this.clearForm();
  }

  private clearSecrets(preserveRegistration = false): void {
    this.loginPassword = this.registerPasswordConfirmation = '';
    if (!preserveRegistration) this.registerPassword = '';
    this.confirmationCode = this.resetCode = this.resetPassword = this.resetPasswordConfirmation = '';
    this.showLoginPassword = this.showRegisterPassword = this.showRegisterPasswordConfirmation = false;
    this.showResetPassword = this.showResetPasswordConfirmation = false;
  }

  private clearForm(): void {
    this.formGeneration++;
    this.pending.set(false);
    this.clearSecrets();
    this.loginEmail = this.registerFirstName = this.registerLastName = this.registerEmail = '';
    this.confirmationEmail = this.forgotEmail = this.resetEmail = '';
    this.error.set(null);
    this.message.set(null);
  }

  protected goBack(): void {
    if (this.pending()) {
      return;
    }

    this.clearForm();

    if (this.step() === 'confirm') {
      this.step.set('register');
      return;
    }

    if (this.step() === 'reset') {
      this.step.set('forgot');
      return;
    }

    if (this.step() === 'forgot') {
      this.step.set('login');
      return;
    }

    this.step.set('landing');
  }

  private validateConfigured(): boolean {
    if (this.isConfigured()) {
      return true;
    }

    this.error.set(this.t('Authentication is not configured for this environment yet.', 'La autenticación todavía no está configurada para este entorno.', 'Uwierzytelnianie nie jest jeszcze skonfigurowane dla tego środowiska.'));
    return false;
  }

  protected t(english: string, spanish: string, polish: string): string {
    switch (this.currentLanguage()) {
      case 'es':
        return spanish;
      case 'pl':
        return polish;
      default:
        return english;
    }
  }
}
