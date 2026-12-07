# La Fuerza para PC (Windows)

Muestra en la **línea de estado de Claude Code** tu porcentaje **semanal** y de **sesión** (5 h) de la
suscripción de Claude (Pro/Max), y lo publica en un **repo privado** de GitHub para que el widget de
La Fuerza lo muestre en el celular.

```
Opus · ctx 42% · Semana 41% (reinicia mié 21:00) · Sesión 23% (2 h 10 min)
```

El dato sale de la vía oficial: Claude Code ejecuta el comando de `statusLine` y le pasa por stdin un
JSON con `rate_limits.seven_day` y `rate_limits.five_hour`. **No** se lee `~/.claude/.credentials.json`,
**no** se usa el token de Claude y **no** se llama a la API de Anthropic. El formato publicado está en
[`docs/contrato-uso.md`](../docs/contrato-uso.md).

## Archivos

| Archivo | Qué hace |
|---|---|
| `LineaDeEstado.ps1` | Lo ejecuta Claude Code. Imprime una línea, y si toca publicar lanza `Publicar.ps1` oculto. Nunca falla (sale siempre con 0). |
| `Publicar.ps1` | Sube `uso.json` con la API de contenidos de GitHub. Un mutex evita dos a la vez. |
| `Instalar.ps1` | Asistente de instalación y desinstalación (`-Desinstalar`). |
| `LaFuerza.psm1` | Lógica compartida (parseo, reglas, formato, enmascarado). |
| `pruebas/` | Pruebas Pester 5. |

## Requisitos

- Windows con **Windows PowerShell 5.1** (viene con Windows 10/11) o PowerShell 7.
- **Claude Code** con sesión de **suscripción Pro o Max** (con clave de API no hay `rate_limits`).
- Una cuenta de GitHub.

## 1. Crear el repo PRIVADO de datos

1. En GitHub: **New repository** → nombre `la-fuerza-datos` (o el que quieras) → **Private** → marca
   *Add a README* (así ya existe la rama `main`) → *Create repository*.
2. Debe ser **privado**: el instalador comprueba esto y te avisa si es público.

## 2. Crear el token del PC (fine-grained)

GitHub → *Settings* → *Developer settings* → *Personal access tokens* → **Fine-grained tokens** →
*Generate new token*:

- **Repository access**: *Only select repositories* → solo `la-fuerza-datos`.
- **Permissions** → *Repository permissions* → **Contents: Read and write** (nada más; *Metadata: Read* se añade solo).
- Pon una caducidad razonable y apúntala para renovarlo.

El celular usa **otro** token, de **solo lectura** (*Contents: Read-only*) sobre el mismo repo.

## 3. Instalar

Desde la carpeta del repo, en PowerShell:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\pc\Instalar.ps1
```

El asistente:

1. Pide dueño, repo (`la-fuerza-datos`), rama (`main`) y ruta (`uso.json`).
2. Pide el token sin mostrarlo y lo guarda **cifrado con DPAPI** (solo tu usuario de Windows en este PC
   puede descifrarlo) en `%APPDATA%\LaFuerza\token.dat`.
3. Guarda los ajustes no secretos en `%APPDATA%\LaFuerza\ajustes.json`.
4. Prueba la conexión (`GET` al repo) y avisa si el repo es **público**.
5. Copia los scripts a `%LOCALAPPDATA%\LaFuerza\` (así un `git pull` no los cambia por debajo).
6. Hace copia de seguridad de `%USERPROFILE%\.claude\settings.json` (`settings.json.respaldo-lafuerza-…`)
   y agrega solo la clave `statusLine`; si ya tenías otra, pregunta antes de reemplazarla.

Queda así en `settings.json` (ejemplo):

```json
"statusLine": {
  "type": "command",
  "command": "powershell -NoProfile -ExecutionPolicy Bypass -File \"C:\\Users\\ana\\AppData\\Local\\LaFuerza\\LineaDeEstado.ps1\"",
  "padding": 0
}
```

Para actualizar tras un `git pull`, vuelve a ejecutar el instalador (puedes conservar el token guardado).

### Ajustes opcionales (`%APPDATA%\LaFuerza\ajustes.json`)

- `"colores": false` desactiva los colores ANSI (verde < 70 %, amarillo < 90 %, rojo ≥ 90 %).
- `"latidoMinutos": 30` cada cuánto se republica aunque nada cambie.

## Desinstalar

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File "$env:LOCALAPPDATA\LaFuerza\Instalar.ps1" -Desinstalar
```

Quita la `statusLine` **solo si es la de La Fuerza** (con copia de seguridad) y, tras confirmar, borra
`%APPDATA%\LaFuerza` y `%LOCALAPPDATA%\LaFuerza`. Después **revoca el token** en GitHub.

## Qué datos salen del PC

Solo `uso.json` hacia tu repo privado, con esto y nada más:

```json
{"version":1,"semana":{"porcentaje":41.2,"reinicia":1738857600},"sesion":{"porcentaje":23.5,"reinicia":1738425600},"actualizado":1738420000}
```

Porcentajes y horas (segundos Unix). Ni el modelo, ni el directorio de trabajo, ni el contexto, ni
nada de tus conversaciones. Solo se habla con `https://api.github.com`.

## Cuándo se publica

- Cuando cambia el porcentaje **entero** de semana o sesión, cuando cambia una hora de reinicio,
  o cada 30 min como **latido** (para que el celular sepa que el dato sigue vivo).
- Si Claude Code no trae ninguna ventana (p. ej. antes de la primera respuesta), **no** se publica,
  para no borrar el último dato bueno del celular.
- Una ventana cuyo reinicio ya pasó se publica como `null`.
- Si una publicación falla, se reintenta en la siguiente actualización pasados ~5 min.

## Límites

- El dato **solo se actualiza cuando usas Claude Code** en este PC. El uso desde claude.ai o el celular
  cuenta para el límite, pero no se verá hasta la siguiente respuesta de Claude Code.
- La ventana aparece **tras la primera respuesta** de cada sesión de Claude Code.
- Si Claude Code se usa con clave de API (no suscripción), no hay porcentajes.

## Solución de problemas

- **«no se puede cargar el archivo… la ejecución de scripts está deshabilitada»**: usa el comando
  con `-ExecutionPolicy Bypass` como arriba (solo afecta a ese proceso), o
  `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`. Si descargaste el ZIP, ejecuta
  `Get-ChildItem .\pc | Unblock-File`.
- **La línea no aparece**: prueba a mano:
  ```powershell
  '{"model":{"display_name":"Opus"},"rate_limits":{"seven_day":{"used_percentage":41,"resets_at":4102444800}}}' |
    powershell -NoProfile -ExecutionPolicy Bypass -File "$env:LOCALAPPDATA\LaFuerza\LineaDeEstado.ps1"
  ```
- **El celular no se actualiza**: mira `%APPDATA%\LaFuerza\registro.txt` (los tokens salen tapados).
  `HTTP 401` = token vencido o inválido (vuelve a instalar); `403` = falta *Contents: Read and write*;
  `404` = repo/rama/ruta mal escritos o el token no tiene acceso a ese repo.
- **Forzar una publicación**: borra `%APPDATA%\LaFuerza\estado.json`.
- **Caracteres raros (Ã©)**: los `.ps1` deben estar en UTF-8 **con BOM**; no los guardes con otro editor
  sin conservarlo.

## Pruebas (desarrollo)

Con PowerShell 7 y Pester 5:

```powershell
Invoke-Pester ./pc/pruebas -Output Detailed
```
