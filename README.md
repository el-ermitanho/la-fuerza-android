<img src="docs/carta.svg" width="140" align="right" alt="Carta VIII La Fuerza">

# VIII · La Fuerza

Widget de Android que muestra **tu PC en vivo**: CPU, RAM y red (bajada y subida), cada uno con la gráfica del último minuto.

- Se actualiza cada 5 s con la pantalla encendida. Si el PC no responde, baja a cada 30 s.
- Lo que no se puede medir sale como `--`, nunca como un 0 inventado.
- Puedes emparejar hasta 10 PC y elegir cuál muestra cada widget.
- Números grandes, para leerlos desde lejos, con una barra de nivel y la gráfica detrás.
- El widget es horizontal (4×2) y se puede agrandar hasta ocupar la pantalla de inicio. Eliges si los datos van en horizontal o en vertical. Si es muy pequeño, muestra uno solo.
- **Pantalla completa**: el PC ocupa todo el celular, que no se apaga. Empieza en horizontal y se puede girar.

Es parte de los Arcanos: [El Mazo](https://github.com/el-ermitanho/mazo-android) la abre y la actualiza.

## Uso

1. **En el PC** (Windows, con [Python](https://www.python.org/downloads/) 3.11 a 3.14 de 64 bits), desde la carpeta del repositorio:

   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File .\pc\Instalar.ps1
   ```

   Detalles, emparejar de nuevo y desinstalar: [`pc/README.md`](pc/README.md).
2. **En el celular**, instala el APK (abajo), abre La Fuerza, toca **Escanear código** y apunta al que muestra el PC.
3. Toca **Agregar widget**.

El celular y el PC tienen que estar en la misma red: el mismo wifi, o unidos por el cable USB con la conexión compartida. Si el PC cambia de dirección, toca el widget: la app lo busca de nuevo.

## Seguridad

- El PC solo entrega CPU, memoria y tarjetas de red, con clave y por HTTPS. Los demás módulos de Glances, su página web y su documentación están apagados.
- El celular solo acepta **el certificado de ese PC**, que llega en el código de emparejamiento. Con otro, no envía la clave.
- Un código solo puede llevar direcciones de redes privadas: no puede mandar la app a internet.
- Las claves se guardan cifradas con el Android Keystore. En el PC solo queda el hash, y cada código nuevo anula el anterior.
- Permisos: red (para hablar con el PC) y cámara (solo para escanear; también se puede pegar el código).
- Sin copias de seguridad en la nube. El registro de la app tapa los códigos y lo que parezca un secreto.

## Si vienes de la 0.2 (velocímetro de Claude)

La 0.3 la reemplaza. Al actualizar, la app borra del celular el token de GitHub y sus ajustes. Te queda:

1. **Revocar los dos tokens**, el del celular y el del PC: GitHub → *Settings → Developer settings → Fine-grained tokens*.
2. **Quitar la línea de estado del PC**, si la instalaste:

   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File "$env:LOCALAPPDATA\LaFuerza\Instalar.ps1" -Desinstalar
   ```

   Quita solo `statusLine` de `~/.claude/settings.json`. Es mejor que restaurar una copia de seguridad (`settings.json.respaldo-lafuerza-…`), que desharía también tus cambios posteriores.
3. Borrar el repositorio `la-fuerza-datos`, si ya no lo quieres.

## Código

- `logica/`: Kotlin puro, sin Android. Lectura de Glances, historia, gráfica, emparejamiento, red y cadencia.
- `app/`: `red/` (conexión y búsqueda del PC), `widget/`, `ui/`, `almacen/` (claves cifradas, historia y migración) y `registro/`.
- `pc/`: lo que se instala en el PC.

Compila con Android Studio (AGP 9.5, compileSdk 37.1, minSdk 26). Pruebas: `./gradlew :logica:test testDebugUnitTest`. Mutación de `logica/` con [PIT](https://pitest.org) (el CI exige 90 %): `./gradlew :logica:pitest`.

Licencias de lo que usa: [`docs/licencias.md`](docs/licencias.md).

## Descargar

APK firmado de la última versión de `main`: [la-fuerza.apk](https://github.com/el-ermitanho/el-ermitanho.github.io/releases/download/la-fuerza-ultima/la-fuerza.apk). Después de la primera instalación, El Mazo avisa y actualiza.
