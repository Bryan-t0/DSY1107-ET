import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { App } from './app';

describe('App', () => {
  beforeEach(async () => {
    sessionStorage.clear();
    await TestBed.configureTestingModule({imports: [App], providers: [provideHttpClient(), provideHttpClientTesting()]}).compileComponents();
  });

  function token(app: App, claims: Record<string, unknown> = {}): string {
    return 'header.' + btoa(JSON.stringify({
      token_use: 'access', client_id: app.clientId,
      exp: Math.floor(Date.now() / 1000) + 300, 'cognito:groups': ['SOLICITANTE'], ...claims
    })) + '.signature';
  }

  it('mantiene el inicio con Cognito como valor por defecto', () => {
    const app = TestBed.createComponent(App).componentInstance;
    expect(app.modoLocal).toBe(false);
    expect(app.autenticado).toBe(false);
    expect(app.titulo).toBe('Pedidos360');
  });

  it('la interfaz reconoce el rol de un access token vigente para el cliente', () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.configLista = true;
    app.accessToken = token(app);
    expect(app.autenticado).toBe(true);
    expect(app.esSolicitante).toBe(true);
    expect(app.esAprobador).toBe(false);
  });

  it('no habilita la interfaz con tokens expirados, ajenos o ID tokens', () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.configLista = true;
    for (const claims of [{exp: 1}, {client_id: 'otro-cliente'}, {token_use: 'id'}]) {
      app.accessToken = token(app, claims);
      expect(app.autenticado).toBe(false);
    }
  });

  it('solo habilita la demostración local tras cargar la configuración', () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.modoLocal = true;
    expect(app.autenticado).toBe(false);
    app.configLista = true;
    expect(app.autenticado).toBe(true);
    app.cambiarRol();
    expect(app.esAprobador).toBe(true);
  });
});
