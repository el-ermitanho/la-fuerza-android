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

- Windows con **Windows PowerShell 5.1** (viene con Windows 10/11). Si abres el instalador con
  PowerShell 7, se relanza solo con `powershell.exe` 5.1: PowerShell 7.0–7.4 convierte las fechas ISO de
  `settings.json` y las reescribiría en otro formato.
- **Claude Code** con sesión de **suscripción Pro o Max** (con clave de API no hay `rate_limits`).
- Una cuenta de GitHub.

## 1. Crear el repo PRIVADO de datos

1. En GitHub: **New repository** → nombre `la-fuerza-datos` (o el que quieras) → **Private** → marca
   *Add a README* (así ya existe la rama `main`) → *Create repository*.
2. Debe ser **privado**: el instalador se niega a seguir si es público, y el publicador lo vuelve a
   comprobar una vez al día (si alguien lo hace público, deja de publicar y lo anota en el registro).

## 2. Crear el token del PC (fine-grained)

GitHub → *Settings* → *Developer settings* → *Personal access tokens* → **Fine-grained tokens** →
*Generate new token*:

- **Repository access**: *Only select repositories* → solo `la-fuerza-datos`.
- **Permissions** → *Repository permissions* → **Contents: Read and write** (nada más; *Metadata: Read* se añade solo).
- Pon una caducidad razonable y apúntala para renovarlo.

Debe ser **fine-grained** (`github_pat_…`): el instalador **rechaza los tokens clásicos** (`ghp_…`, o
cualquiera cuya respuesta traiga la cabecera `X-OAuth-Scopes`), porque dan acceso a todos tus repos.
También exige que GitHub indique permiso de escritura (`push`) sobre el repo.

El celular usa **otro** token, de **solo lectura** (*Contents: Read-only*) sobre el mismo repo.

## 3. Instalar

Desde la carpeta del repo, en PowerShell:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\pc\Instalar.ps1
```

El asistente:

1. Pide dueño (solo letras, números y guiones, como en GitHub), repo (`la-fuerza-datos`), rama (`main`)
   y ruta (`uso.json`).
2. Pide el token sin mostrarlo, comprueba que sea fine-grained y lo guarda **cifrado con DPAPI** (solo tu
   usuario de Windows en este PC puede descifrarlo) en `%APPDATA%\LaFuerza\token.dat`.
3. Guarda los ajustes no secretos en `%APPDATA%\LaFuerza\ajustes.json`.
4. Prueba la conexión (`GET` al repo): el repo debe ser **privado**, el token no puede ser clásico y debe
   poder escribir. Si algo falla, se detiene.
5. Copia los scripts a `%LOCALAPPDATA%\LaFuerza\` (así un `git pull` no los cambia por debajo).
6. Edita `%USERPROFILE%\.claude\settings.json` con cuidado:
   - Calcula el texto nuevo y comprueba **antes de escribir** que, aparte de `statusLine`, todo queda
     idéntico (igualdad profunda). Si no (p. ej. un entero mayor que Int64 o una fecha que cambiaría de
     formato), **no escribe nada** y te pide agregar la `statusLine` a mano.
   - Hace copia de seguridad (`settings.json.respaldo-lafuerza-…`; solo se guardan las **5** más recientes,
     porque pueden contener claves de `env`), escribe de forma atómica, relee y, si algo no cuadra, restaura.
   - Si ya tenías otra `statusLine`, pregunta antes de reemplazarla.

Queda así en `settings.json` (ejemplo): ruta completa de `powershell.exe` (no el primero del `PATH`) y
barras normales `/`, como recomienda la documentación de Claude Code:

```json
"statusLine": {
  "type": "command",
  "command": "\"C:/Windows/System32/WindowsPowerShell/v1.0/powershell.exe\" -NoProfile -ExecutionPolicy Bypass -File \"C:/Users/ana/AppData/Local/LaFuerza/LineaDeEstado.ps1\"",
  "padding": 0
}
```

Si la ruta de tu perfil contiene `$`, `` ` ``, `"` o `%` (que bash o cmd podrían interpretar), el
instalador no escribe el comando y te pide configurarlo a mano. Las instalaciones anteriores (con `\` y
`powershell` a secas) se siguen reconociendo como de La Fuerza; vuelve a ejecutar el instalador para
pasarlas a la forma nueva.

Para actualizar tras un `git pull`, vuelve a ejecutar el instalador (puedes conservar el token guardado).

### Ajustes opcionales (`%APPDATA%\LaFuerza\ajustes.json`)

- `"colores": false` desactiva los colores ANSI (verde < 70 %, amarillo < 90 %, rojo ≥ 90 %).
- `"latidoMinutos": 30` cada cuánto se republica aunque nada cambie (mínimo 1; 0 o valores no válidos
  vuelven a 30). Súbelo (p. ej. `120`) si quieres menos commits; el celular marca el dato como viejo a las 6 h.

## Desinstalar

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File "$env:LOCALAPPDATA\LaFuerza\Instalar.ps1" -Desinstalar
```

Quita la `statusLine` **solo si es la de La Fuerza** (con la misma verificación y copia de seguridad que al
instalar), ofrece borrar las copias de seguridad de `settings.json` y, tras confirmar, borra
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
- En el **reinicio semanal** Claude Code puede dejar de mandar la semana: entonces se vuelve a publicar la
  **última semana conocida** (con su hora de reinicio, ya pasada) y el celular la muestra como
  «reiniciada, 0 %». Una sesión cuyo reinicio ya pasó se publica como `null`.
- El publicador se lanza **antes** de guardar `estado.json`: Claude Code cancela la línea de estado si llega
  otra actualización, y así una cancelación no deja una publicación perdida.
- Si una publicación falla, se reintenta en la siguiente actualización pasados ~5 min.
- **Cuántos commits:** cada publicación es un commit en el repo de datos. Con uso continuo son unos
  **48 commits al día** solo por el latido de 30 min, más uno por cada cambio de porcentaje entero o de hora de
  reinicio. No es un riesgo, pero el historial crece; sube `latidoMinutos` si te molesta.

## Límites

- El dato **solo se actualiza cuando usas Claude Code** en este PC. El uso desde claude.ai o el celular
  cuenta para el límite, pero no se verá hasta la siguiente respuesta de Claude Code.
- La ventana aparece **tras la primera respuesta** de cada sesión de Claude Code.
- Si Claude Code se usa con clave de API (no suscripción), no hay porcentajes.

## Seguridad

- El token del PC solo vive cifrado (DPAPI) en `token.dat` y, en memoria, en la cabecera `Authorization`.
  Los errores nunca repiten el contenido de `token.dat` y el registro tapa `github_pat_`, `ghp_` y `sk-ant-`.
- Todo texto que se imprime (nombre del modelo, comandos leídos de `settings.json`, errores) pasa por un filtro
  que quita controles C0/C1, secuencias bidi y separadores de línea.
- Entrada acotada: stdin de más de 1 MiB se descarta (se imprime `Claude`); los pendientes de más de 8 KiB no
  se leen y solo se miran los 20 más recientes; los JSON propios (estado, ajustes) de más de 64 KiB se ignoran.
- **Riesgo de `-ExecutionPolicy Bypass`:** solo afecta al proceso que lanza Claude Code, pero los scripts
  viven en `%LOCALAPPDATA%\LaFuerza` y no están firmados: cualquier programa que corra con tu usuario podría
  modificarlos y se ejecutarían en cada actualización de la línea de estado. No da más privilegios de los que
  ese programa ya tiene (también podría editar `settings.json`), pero es un punto de persistencia cómodo.
  Si te preocupa, quita el permiso de escritura a tu usuario sobre esa carpeta después de instalar (tendrás
  que devolverlo para actualizar) o firma los scripts con Authenticode y usa `AllSigned`.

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
  `AVISO: NO se publica…` = el repo es público, el token es clásico o no puede escribir; corrígelo y se
  volverá a comprobar en la siguiente publicación (la última comprobación está en `%APPDATA%\LaFuerza\repo.json`).
- **Forzar una publicación**: borra `%APPDATA%\LaFuerza\estado.json` (y `repo.json` para repetir la
  comprobación de privacidad).
- **Caracteres raros (Ã©)**: los `.ps1` deben estar en UTF-8 **con BOM**; no los guardes con otro editor
  sin conservarlo.

## Pruebas (desarrollo)

Con PowerShell 7 y Pester 5:

```powershell
Invoke-Pester ./pc/pruebas -Output Detailed
```

Las pruebas no usan red ni tokens reales (los de ejemplo se arman en tiempo de ejecución para no
disparar escáneres de secretos). Los scripts deben seguir siendo compatibles con Windows PowerShell 5.1
(sin `??`, ternarios ni `-AsHashtable`) y guardarse en UTF-8 con BOM.
