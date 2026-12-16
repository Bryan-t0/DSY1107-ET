import { AnalyticsComponent } from './analytics.component';
import { Component, OnInit, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpHeaders } from '@angular/common/http';

interface Pedido {
  id: number;
  descripcion: string;
  estado: string;
  comentario?: string | null;
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    AnalyticsComponent
  ],
  templateUrl: './app.html',
  styleUrl: './app.css'
})
export class App implements OnInit {

  titulo = 'Pedidos360';

  apiUrl = 'http://localhost:8080';
  reportingUrl = 'http://localhost:8083';
  auditUrl = 'http://localhost:8084';

  // Modo real de autenticación con Cognito
  modoLocal = false;
  configLista = false;
  iniciandoSesion = false;

  rolLocal: 'SOLICITANTE' | 'APROBADOR' =
    'SOLICITANTE';

  cognitoDomain =
    'https://dsy1107-bryant-001.auth.us-east-1.amazoncognito.com';

  clientId =
    '6t8gda2gsqh5h61jk5rgclc55s';

  redirectUri =
    'http://localhost:5173/';

  accessToken = '';

  descripcion = '';
  comentario = '';

  pedidos: Pedido[] = [];

  mensaje = '';
  error = '';

  constructor(
    private http: HttpClient,
    private cdr: ChangeDetectorRef
  ) {}

  async ngOnInit(): Promise<void> {
    try {
      const response = await fetch('/config.json');
      if (!response.ok) throw new Error('Configuración no disponible');
      const config = await response.json();
      this.apiUrl = config.apiUrl || this.apiUrl;
      this.reportingUrl = config.reportingUrl || this.reportingUrl;
      this.auditUrl = config.auditUrl || this.auditUrl;
      this.cognitoDomain = config.cognitoDomain || this.cognitoDomain;
      this.clientId = config.clientId || this.clientId;
      this.redirectUri = config.redirectUri || this.redirectUri;
      // La demostración sin JWT se habilita explícitamente; no es el modo de despliegue.
      this.modoLocal = config.modoLocal === true;
      if (!this.modoLocal && (!this.cognitoDomain.startsWith('https://') ||
          !this.clientId || this.redirectUri !== window.location.origin + '/')) {
        throw new Error('Configuración de Cognito inválida');
      }
      this.configLista = true;
      this.cdr.markForCheck();
    } catch {
      this.error = 'No se pudo cargar config.json. Revisa la configuración antes de iniciar sesión.';
      this.cdr.markForCheck();
      return;
    }


    if (this.modoLocal) {

      this.cargarPedidos();

      return;
    }

    const params = new URLSearchParams(window.location.search);
    const code = params.get('code');

    if (params.has('error')) {
      this.limpiarTransaccion();
      this.error = 'Cognito no autorizó el inicio de sesión. Vuelve a intentarlo.';
      window.history.replaceState({}, document.title, window.location.pathname);
      this.cdr.markForCheck();
      return;
    }
    if (code) {
      const esperado = sessionStorage.getItem('oauth_state');
      const recibido = params.get('state');
      window.history.replaceState({}, document.title, window.location.pathname);
      if (!esperado || recibido !== esperado) {
        this.limpiarTransaccion();
        this.error = 'La respuesta OAuth no coincide con la solicitud de inicio de sesión.';
        this.cdr.markForCheck();
        return;
      }
      await this.intercambiarCodigo(code);
      return;
    }

    const guardado = sessionStorage.getItem('access_token') || '';
    if (this.tokenVigente(guardado)) {
      this.accessToken = guardado;
      this.cargarPedidos();
    } else {
      sessionStorage.removeItem('access_token');
    }
    this.cdr.markForCheck();
  }

  get autenticado(): boolean {

    if (!this.configLista) return false;
    if (this.modoLocal) return true;
    return this.tokenVigente(this.accessToken);
  }

  get grupos(): string[] {

    if (this.modoLocal) {

      return [
        this.rolLocal
      ];
    }

    const payload =
      this.decodificarToken(
        this.accessToken
      );

    return payload?.['cognito:groups']
      || [];
  }

  get esAprobador(): boolean {

    return this.grupos.includes(
      'APROBADOR'
    );
  }

  get esSolicitante(): boolean {

    return this.grupos.includes(
      'SOLICITANTE'
    );
  }

  cambiarRol(): void {

    if (
      this.rolLocal ===
      'SOLICITANTE'
    ) {

      this.rolLocal =
        'APROBADOR';

    } else {

      this.rolLocal =
        'SOLICITANTE';
    }

    this.mensaje =
      `Modo local: ${this.rolLocal}`;

    this.error = '';
  }

  async login(): Promise<void> {

    if (this.modoLocal || !this.configLista || this.iniciandoSesion) return;
    this.iniciandoSesion = true;

    const verifier =
      this.generarVerifier();

    sessionStorage.setItem(
      'code_verifier',
      verifier
    );

    const state = this.generarVerifier();
    sessionStorage.setItem('oauth_state', state);
    let challenge: string;
    try {
      challenge = await this.generarChallenge(verifier);
    } catch {
      this.limpiarTransaccion();
      this.iniciandoSesion = false;
      this.error = 'No se pudo preparar PKCE. Usa HTTPS o localhost.';
      this.cdr.markForCheck();
      return;
    }

    const url =
      `${this.cognitoDomain}/oauth2/authorize`
      + `?client_id=${encodeURIComponent(this.clientId)}`
      + `&response_type=code`
      + `&scope=openid+email+profile`
      + `&redirect_uri=${encodeURIComponent(this.redirectUri)}`
      + `&code_challenge_method=S256`
      + `&code_challenge=${challenge}`
      + `&state=${encodeURIComponent(state)}`;

    window.location.href = url;
  }

  logout(): void {

    if (this.modoLocal) {
      return;
    }

    sessionStorage.removeItem('access_token');
    this.limpiarTransaccion();

    this.accessToken = '';

    window.location.href =
      `${this.cognitoDomain}/logout`
      + `?client_id=${encodeURIComponent(this.clientId)}`
      + `&logout_uri=${encodeURIComponent(this.redirectUri)}`;
  }

  cargarPedidos(): void {

    this.http.get<Pedido[]>(
      `${this.apiUrl}/pedidos`,
      {
        headers:
          this.authHeaders()
      }
    ).subscribe({

      next: data => {
        this.cdr.markForCheck();

        this.pedidos =
          data;

        this.error =
          '';
      },

      error: err => {
        this.cdr.markForCheck();

        this.error =
          `Error cargando pedidos: ${err.status}`;
      }
    });
  }

  crearPedido(): void {

    if (
      !this.descripcion.trim()
    ) {

      this.error =
        'La descripción es obligatoria';

      return;
    }

    this.http.post<Pedido>(
      `${this.apiUrl}/pedidos`,
      {
        descripcion:
          this.descripcion.trim()
      },
      {
        headers:
          this.authHeaders()
      }
    ).subscribe({

      next: () => {
        this.cdr.markForCheck();

        this.descripcion =
          '';

        this.mensaje =
          'Pedido creado correctamente';

        this.error =
          '';

        this.cargarPedidos();
      },

      error: err => {
        this.cdr.markForCheck();

        this.error =
          `Error creando pedido: ${err.status}`;
      }
    });
  }

  aprobar(
    pedido: Pedido
  ): void {

    this.http.put(
      `${this.apiUrl}/pedidos/${pedido.id}/aprobar`,
      {
        comentario:
          this.comentario
      },
      {
        headers:
          this.authHeaders()
      }
    ).subscribe({

      next: () => {
        this.cdr.markForCheck();

        this.mensaje =
          'Pedido aprobado';

        this.comentario =
          '';

        this.error =
          '';

        this.cargarPedidos();
      },

      error: err => {
        this.cdr.markForCheck();

        this.error =
          `Error aprobando pedido: ${err.status}`;
      }
    });
  }

  rechazar(
    pedido: Pedido
  ): void {

    if (
      !this.comentario.trim()
    ) {

      this.error =
        'Debes ingresar un comentario para rechazar';

      return;
    }

    this.http.put(
      `${this.apiUrl}/pedidos/${pedido.id}/rechazar`,
      {
        comentario:
          this.comentario.trim()
      },
      {
        headers:
          this.authHeaders()
      }
    ).subscribe({

      next: () => {
        this.cdr.markForCheck();

        this.mensaje =
          'Pedido rechazado';

        this.comentario =
          '';

        this.error =
          '';

        this.cargarPedidos();
      },

      error: err => {
        this.cdr.markForCheck();

        this.error =
          `Error rechazando pedido: ${err.status}`;
      }
    });
  }

  editar(
    pedido: Pedido
  ): void {

    const nuevaDescripcion =
      window.prompt(
        'Nueva descripción',
        pedido.descripcion
      );

    if (
      !nuevaDescripcion?.trim()
    ) {

      return;
    }

    this.http.put(
      `${this.apiUrl}/pedidos/${pedido.id}`,
      {
        descripcion:
          nuevaDescripcion.trim()
      },
      {
        headers:
          this.authHeaders()
      }
    ).subscribe({

      next: () => {
        this.cdr.markForCheck();

        this.mensaje =
          'Pedido actualizado correctamente';

        this.error =
          '';

        this.cargarPedidos();
      },

      error: err => {
        this.cdr.markForCheck();

        this.error =
          `Error editando pedido: ${err.status}`;
      }
    });
  }

  eliminar(
    pedido: Pedido
  ): void {

    const confirmar =
      window.confirm(
        `¿Eliminar pedido #${pedido.id}?`
      );

    if (!confirmar) {
      return;
    }

    this.http.delete(
      `${this.apiUrl}/pedidos/${pedido.id}`,
      {
        headers:
          this.authHeaders(),
        responseType:
          'text'
      }
    ).subscribe({

      next: () => {
        this.cdr.markForCheck();

        this.mensaje =
          'Pedido eliminado correctamente';

        this.error =
          '';

        this.cargarPedidos();
      },

      error: err => {
        this.cdr.markForCheck();

        this.error =
          `Error eliminando pedido: ${err.status}`;
      }
    });
  }

  private authHeaders():
    HttpHeaders {

    let headers =
      new HttpHeaders({
        'Content-Type':
          'application/json'
      });

    if (
      !this.modoLocal &&
      this.tokenVigente(this.accessToken)
    ) {

      headers =
        headers.set(
          'Authorization',
          `Bearer ${this.accessToken}`
        );
    }

    return headers;
  }

  private async intercambiarCodigo(
    code: string
  ): Promise<void> {

    const verifier =
      sessionStorage.getItem(
        'code_verifier'
      );

    this.limpiarTransaccion();
    if (!verifier) {
      this.error = 'No se encontró code_verifier';
      this.cdr.markForCheck();
      return;
    }
    this.iniciandoSesion = true;

    const body =
      new URLSearchParams();

    body.set(
      'grant_type',
      'authorization_code'
    );

    body.set(
      'client_id',
      this.clientId
    );

    body.set(
      'code',
      code
    );

    body.set(
      'redirect_uri',
      this.redirectUri
    );

    body.set(
      'code_verifier',
      verifier
    );

    try {

      const response =
        await fetch(
          `${this.cognitoDomain}/oauth2/token`,
          {
            method:
              'POST',

            headers: {
              'Content-Type':
                'application/x-www-form-urlencoded'
            },

            body
          }
        );

      const data =
        await response.json();

      if (
        !response.ok
      ) {

        throw new Error(
          data.error_description
          || data.error
        );
      }

      if (typeof data.access_token !== 'string' || !this.tokenVigente(data.access_token)) {
        throw new Error('El access token recibido no es válido para esta aplicación');
      }
      sessionStorage.setItem('access_token', data.access_token);

      this.accessToken =
        data.access_token;

      this.cargarPedidos();

    } catch (error) {

      this.error = 'No se pudo iniciar sesión con Cognito. Vuelve a intentarlo.';
    } finally {
      this.iniciandoSesion = false;
      this.cdr.markForCheck();
    }
  }

  private limpiarTransaccion(): void {
    ['code_verifier', 'oauth_state', 'id_token', 'refresh_token'].forEach(
      key => sessionStorage.removeItem(key)
    );
  }

  // Solo orienta la interfaz y descubre sesiones expiradas; la firma se verifica en API Gateway y Spring.
  private tokenVigente(token: string): boolean {
    const payload = this.decodificarToken(token);
    return payload?.token_use === 'access' && payload.client_id === this.clientId
      && typeof payload.exp === 'number' && payload.exp > Math.floor(Date.now() / 1000);
  }

  private decodificarToken(
    token: string
  ): any {

    try {

      const payload =
        token
          .split('.')[1]
          .replace(
            /-/g,
            '+'
          )
          .replace(
            /_/g,
            '/'
          );

      return JSON.parse(
        decodeURIComponent(
          atob(payload)
            .split('')
            .map(
              c =>
                '%' +
                c.charCodeAt(0)
                  .toString(16)
                  .padStart(
                    2,
                    '0'
                  )
            )
            .join('')
        )
      );

    } catch {

      return null;
    }
  }

  private generarVerifier():
    string {

    const bytes =
      crypto.getRandomValues(
        new Uint8Array(32)
      );

    return Array
      .from(bytes)
      .map(
        value =>
          value
            .toString(16)
            .padStart(
              2,
              '0'
            )
      )
      .join('');
  }

  private async generarChallenge(
    verifier: string
  ): Promise<string> {

    const data =
      new TextEncoder()
        .encode(
          verifier
        );

    const digest =
      await crypto.subtle.digest(
        'SHA-256',
        data
      );

    return btoa(
      String.fromCharCode(
        ...new Uint8Array(
          digest
        )
      )
    )
      .replace(
        /\+/g,
        '-'
      )
      .replace(
        /\//g,
        '_'
      )
      .replace(
        /=+$/,
        ''
      );
  }
}