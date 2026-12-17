# Contrato PC → celular (`uso.json`)

La Fuerza 0.2 muestra el **porcentaje semanal de la suscripción de Claude** (Pro/Max).
El dato sale de la **línea de estado de Claude Code** en el PC, que es la vía oficial:
Claude Code le pasa por stdin un JSON con `rate_limits.seven_day` y `rate_limits.five_hour`
(`used_percentage` 0–100, `resets_at` en segundos Unix). Cada ventana puede faltar.
No se usa el token OAuth de Claude Code ni se llama a la API de Anthropic.

## Camino
1. **PC** (`pc/`): script de línea de estado (PowerShell, Windows). Imprime la línea
   y, si cambió algo, publica `uso.json` en un **repo privado** de GitHub
   (por defecto `<dueño>/la-fuerza-datos`, rama `main`, ruta `uso.json`).
2. **Celular**: La Fuerza lee ese archivo con la API de contenidos de GitHub
   (`GET /repos/{dueño}/{repo}/contents/{ruta}?ref={rama}`,
   `Accept: application/vnd.github.raw+json`) y lo muestra en el widget.

## Formato (versión 1)
```json
{
  "version": 1,
  "semana": { "porcentaje": 41.2, "reinicia": 1738857600 },
  "sesion": { "porcentaje": 23.5, "reinicia": 1738425600 },
  "actualizado": 1738420000
}
```
- `semana` y `sesion` pueden ser `null` (la ventana no vino o ya pasó su reinicio).
  Aclaración: si Claude Code deja de mandar `seven_day` (pasa en el reinicio semanal) y el PC conoce la última
  semana publicada, el PC **vuelve a publicar esa última semana** (mismo `porcentaje` y mismo `reinicia`, ya pasado)
  en vez de `null`; el celular, al ver `reinicia` en el pasado, la muestra como «reiniciada, 0 %».
  En la práctica `semana: null` solo aparece si el PC nunca vio una semana.
- `porcentaje`: número 0–100 (se acota a ese rango al leer). El PC lo **trunca** (no redondea) a 2 decimales
  (99.999 → 99.99), igual que la app. `reinicia` y `actualizado`: enteros, segundos Unix UTC,
  entre 0 y 253402300799 (9999-12-31T23:59:59Z) inclusive; el PC trata como ausente una ventana fuera de ese rango.
- Campos desconocidos se ignoran. `version` distinta de 1 → «formato no soportado».
- Tamaño máximo aceptado por el celular: 4 KiB.

## Reglas de publicación (PC)
- Publica solo si cambió el porcentaje entero de `semana` o de `sesion`, si cambió algún `reinicia`,
  o si pasaron ≥ 30 min desde la última publicación (latido para que el celular sepa que el dato sigue vivo;
  configurable con `latidoMinutos`). Una semana ausente con la última conocida no cuenta como cambio.
- Antes de publicar (como máximo una vez al día) el PC comprueba que el repo siga **privado** y que el token
  sea fine-grained y pueda escribir; si no, **no publica** y lo anota en el registro.
- La publicación va **en segundo plano** y nunca bloquea ni rompe la línea de estado.
  Un candado evita dos publicaciones a la vez. Los errores van a un registro local enmascarado.
- `PUT /repos/{dueño}/{repo}/contents/{ruta}` con el `sha` actual (si 409/422 por `sha` viejo, se relee una vez).

## Credenciales (mínimo privilegio, dos tokens distintos)
- **PC**: token *fine-grained* con acceso **solo** al repo de datos, permiso *Contents: Read and write*.
  Guardado cifrado con DPAPI del usuario de Windows en `%APPDATA%\LaFuerza\` (nunca en el repo ni en `settings.json`).
  El instalador rechaza tokens clásicos (`ghp_…` o respuestas con cabecera `X-OAuth-Scopes`) y exige `permissions.push`.
- **Celular**: token *fine-grained* **solo lectura** (*Contents: Read-only*) del mismo repo,
  guardado en `BovedaKeystore`. La app solo hace GET a `api.github.com` por HTTPS.
- Ningún token se escribe en registros (se tapan `github_pat_`, `ghp_` y `sk-ant-`).

## Límites conocidos
- El dato solo se refresca cuando usas Claude Code en ese PC (la ventana aparece tras la primera respuesta de la sesión).
  El uso desde claude.ai o el celular cuenta para el límite pero no se verá hasta la siguiente respuesta de Claude Code.
  Por eso el widget muestra **«hace X»** y marca el dato como viejo pasadas 6 h.
