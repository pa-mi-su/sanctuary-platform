import { Component, input, output } from '@angular/core';

@Component({
  selector: 'app-account-prompt-panel',
  standalone: true,
  template: `
    <section class="account-prompt-panel" [class.sleep-unlock]="sleep()">
      <h2>
        {{
          t(
            'Unlock with a free account',
            'Desbloquea con una cuenta gratuita',
            'Odblokuj z bezpłatnym kontem'
          )
        }}
      </h2>
      <p>
        {{
          sleep()
            ? t(
                'Register or sign in to listen and read the full transcript.',
                'Regístrate o inicia sesión para escuchar y leer el texto completo.',
                'Zarejestruj się lub zaloguj, aby słuchać i czytać pełny tekst.'
              )
            : t(
                'Sign in or register to save favorites, track novena progress, and set prayer reminders.',
                'Inicia sesión o regístrate para guardar favoritos, seguir tus novenas y programar recordatorios.',
                'Zaloguj się lub zarejestruj, aby zapisywać ulubione, śledzić postępy nowenn i ustawiać przypomnienia.'
              )
        }}
      </p>
      <div class="account-required-actions">
        <button class="primary" type="button" (click)="signIn.emit()">
          {{ t('Sign in', 'Iniciar sesión', 'Zaloguj się') }}
        </button>
        <button type="button" (click)="register.emit()">
          {{ t('Register', 'Registrarse', 'Zarejestruj się') }}
        </button>
        <button type="button" (click)="dismiss.emit()">
          {{ t('Dismiss', 'Ahora no', 'Nie teraz') }}
        </button>
      </div>
    </section>
  `,
  styles: [
    `
      :host {
        display: block;
        width: 100%;
      }
      .account-prompt-panel {
        padding: 24px;
        border-radius: 20px;
        background: #0d3345;
        border: 1px solid #e5c66aa6;
        color: white;
        box-shadow: 0 16px 40px #0005;
        text-align: left;
      }
      h2 {
        margin: 0;
        color: #e5c66a;
        font-size: 1.25rem;
        line-height: 1.4;
      }
      p {
        margin: 20px 0;
        color: #a5c4d0;
        line-height: 1.5;
      }
      .account-required-actions {
        display: grid;
        gap: 12px;
      }
      button {
        width: 100%;
        min-height: 48px;
        padding: 12px;
        border-radius: 999px;
        background: #245b70;
        border: 1px solid #a5c4d0;
        color: white;
        font: inherit;
        font-weight: 600;
        cursor: pointer;
      }
      button.primary {
        background: #e5c66a;
        border-color: #e5c66a;
        color: #081724;
      }
      button:focus-visible {
        outline: 3px solid white;
        outline-offset: 3px;
      }
      button:hover {
        filter: brightness(1.07);
      }
    `,
  ],
})
export class AccountPromptPanelComponent {
  readonly language = input('en');
  readonly sleep = input(false);
  readonly signIn = output<void>();
  readonly register = output<void>();
  readonly dismiss = output<void>();
  t(en: string, es: string, pl: string): string {
    return this.language() === 'es' ? es : this.language() === 'pl' ? pl : en;
  }
}
