<img src="docs/carta.svg" width="140" align="right" alt="Carta VIII La Fuerza">

# VIII · La Fuerza

Widget de Android con un **velocímetro** del consumo de tu suscripción de Claude (Pro/Max):

- **Aguja y número grande**: cuánto llevas usado del **límite semanal** de la suscripción (escala 0–100 %, marcas cada 10 %).
- **Zonas de fondo**: verde hasta 70 %, ámbar hasta 90 %, rojo hasta 100 %. Encima, el tramo recorrido con el color del ritmo (te sobra, parejo, vas adelantado, límite agotado).
- **Marca de referencia** en el borde: cuánto pasó de la semana, «donde deberías ir». Si la aguja queda a la derecha de la marca, vas adelantado.
- Todo atenuado si el dato es viejo (más de 6 h) o no hay dato («—» y el motivo).
- Si el tamaño lo permite: «reinicia mié 21:00 · hace X» (hora local) y la **sesión de 5 h** en una línea pequeña. En el tamaño mínimo, solo el medidor y el número.

Es parte de los Arcanos: [El Mazo](https://github.com/el-ermitanho/mazo-android) la abre y la actualiza.

## Uso

El dato no sale de Anthropic sino de **tu PC**: la línea de estado de Claude Code publica `uso.json` en un repositorio **privado** de GitHub y el celular lo lee. Formato y reglas: [`docs/contrato-uso.md`](docs/contrato-uso.md).

1. En el PC instala el script de línea de estado: [`pc/README.md`](pc/README.md). Crea el repositorio privado (por defecto `la-fuerza-datos`).
2. En GitHub crea **otro** token *fine-grained* para el celular: *Settings → Developer settings → Fine-grained tokens*, *Only select repositories* → solo `la-fuerza-datos`, *Permissions → Contents: Read-only*. Nada más.
3. Instala el APK (abajo), abre **La Fuerza** y escribe dueño, repositorio (`la-fuerza-datos`), rama (`main`) y ruta (`uso.json`). Guarda el repositorio, pega el token, guárdalo y toca **Probar**.
4. Agrega el widget (2×2 por defecto, redimensionable). Se actualiza cada 15 minutos con red; tócalo para actualizar al momento.

El dato solo se refresca cuando usas Claude Code en ese PC. Por eso el widget dice «hace X» y avisa **dato viejo** pasadas 6 h.

## Seguridad

- **Dos tokens distintos y mínimos**: el del PC escribe (*Contents: Read and write*), el del celular solo lee (*Contents: Read-only*), y los dos solo sobre el repositorio de datos. Revoca el del celular si lo pierdes.
- El repositorio de datos debe ser **privado**: `uso.json` solo trae porcentajes y fechas, pero no tiene por qué ser público.
- El token se guarda **cifrado con el Android Keystore** (AES-GCM), nunca se muestra después de guardarlo y se puede borrar desde la app. La pantalla de ajustes no sale en capturas ni en recientes (`FLAG_SECURE`).
- La app solo hace **GET** a `api.github.com`, **solo por HTTPS**, sin seguir redirecciones y con un tope de 4 KiB por respuesta. No hay servidores intermedios. No usa el token OAuth de Claude Code ni llama a la API de Anthropic.
- Sin copias de seguridad en la nube (`allowBackup=false` y reglas de extracción), sin permisos aparte de Internet.
- El registro de la app tapa lo que parezca un secreto (`github_pat_…`, `ghp_`/`gho_`/`ghs_…`, `sk-ant-…`, cabeceras Bearer/Basic).
- Al pasar de la 0.1 a la 0.2, la app borra la clave de administrador de Anthropic que guardaba antes y los ajustes que ya no usa.

## Cómo calcula

- **Semana usada**: `semana.porcentaje` de `uso.json` (0–100), que Claude Code entrega como `rate_limits.seven_day.used_percentage`.
- **Tiempo**: la ventana semanal termina en `semana.reinicia` y empieza 7 días antes; la marca de referencia indica cuánto pasó de esos 7 días.
- **Ritmo**: uso frente a tiempo, con 5 puntos de tolerancia (más de 5 por encima: vas adelantado; más de 5 por debajo: te sobra; 100 %: límite agotado).
- Si ya pasó `reinicia`, la semana se reinició: el widget marca 0 % y «Reiniciada, esperando dato nuevo» hasta que el PC publique otra vez.
- **Sesión de 5 h**: `sesion.porcentaje`, solo mientras no haya pasado su reinicio.
- **Dato viejo**: `actualizado` tiene más de 6 h.

## Código

- `dominio/` y `casos/`: reglas puras (ventana semanal, ritmo, medición), con pruebas.
- `datos/`: cliente de la API de contenidos de GitHub y lector de `uso.json`.
- `almacen/`: bóveda del token, repositorio de datos, última lectura y migración desde la 0.1.
- `widget/`: velocímetro (ángulos, marcas, zonas, colores y textos puros con pruebas; el dibujo va en un Bitmap con Canvas). `trabajo/`, `ui/`: Android.
- `registro/`: registro común de los Arcanos («Enviar registro» desde el ícono o desde El Mazo).

Compila con Android Studio (AGP 9.5, compileSdk 37.1, minSdk 26). Pruebas: `./gradlew testDebugUnitTest`.

## Descargar

APK firmado de la última versión de `main`: [la-fuerza.apk](https://github.com/el-ermitanho/el-ermitanho.github.io/releases/download/la-fuerza-ultima/la-fuerza.apk). Después de la primera instalación, El Mazo avisa y actualiza.
