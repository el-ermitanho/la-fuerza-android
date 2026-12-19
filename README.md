<img src="docs/carta.svg" width="140" align="right" alt="Carta VIII La Fuerza">

# VIII · La Fuerza

Widget de Android con un **velocímetro** del consumo de tu suscripción de Claude (Pro/Max):

- **Aguja y número grande**: cuánto llevas usado del **límite semanal** de la suscripción (escala 0–100 %, marcas cada 10 %).
- **Zonas de fondo**: verde hasta 70 %, ámbar hasta 90 %, rojo hasta 100 %. Encima, el tramo recorrido con el color del ritmo (te sobra, parejo, vas adelantado, límite agotado).
- **Marca de referencia** en el borde: cuánto pasó de la semana, «donde deberías ir». Si la aguja queda a la derecha de la marca, vas adelantado.
- Todo atenuado si el dato es viejo (más de 6 h), si su fecha está en el futuro o si no hay dato («—» y el motivo).
- Bajo el número: si el dato está vivo («hace 5 min», «dato viejo» o la falla). Si el tamaño lo permite, líneas cortas al lado o debajo, de la más a la menos importante: «dato viejo», «hace 5 min», el aviso, «↻ mié 21:00» (hora local del reinicio) y «sesión 23 %». En el tamaño mínimo (70 dp), solo el medidor y el número.

Es parte de los Arcanos: [El Mazo](https://github.com/el-ermitanho/mazo-android) la abre y la actualiza.

## Uso

El dato no sale de Anthropic sino de **tu PC**: la línea de estado de Claude Code publica `uso.json` en un repositorio **privado** de GitHub y el celular lo lee. Formato y reglas: [`docs/contrato-uso.md`](docs/contrato-uso.md).

1. En el PC instala el script de línea de estado: [`pc/README.md`](pc/README.md). Crea el repositorio privado (por defecto `la-fuerza-datos`).
2. En GitHub crea **otro** token *fine-grained* para el celular: *Settings → Developer settings → Fine-grained tokens*, *Only select repositories* → solo `la-fuerza-datos`, *Permissions → Contents: Read-only*. Nada más. Los tokens clásicos (`ghp_…`) no se aceptan: alcanzan a todos tus repositorios.
3. Instala el APK (abajo), abre **La Fuerza** y escribe dueño, repositorio (`la-fuerza-datos`), rama (`main`) y ruta (`uso.json`). Guarda el repositorio, pega el token, guárdalo y toca **Probar**. Además de leer `uso.json`, **Probar** pregunta a GitHub sin token si el repositorio se ve: si es público, lo avisa en grande en la pantalla y en el widget («Repo público») hasta que lo hagas privado y vuelvas a probar.
4. Agrega el widget (2×2 por defecto, redimensionable). Se actualiza cada 15 minutos con red; tócalo para actualizar al momento.

El dato solo se refresca cuando usas Claude Code en ese PC. Por eso el widget dice «hace X» y avisa **dato viejo** pasadas 6 h.

## Seguridad

- **Dos tokens distintos y mínimos**: el del PC escribe (*Contents: Read and write*), el del celular solo lee (*Contents: Read-only*), y los dos solo sobre el repositorio de datos. Revoca el del celular si lo pierdes.
- El celular solo acepta tokens *fine-grained* (`github_pat_…`). Si GitHub responde con la cabecera `x-oauth-scopes` (la mandan los tokens clásicos y los de OAuth), la lectura se rechaza con «Token clásico».
- El repositorio de datos debe ser **privado**: `uso.json` solo trae porcentajes y fechas, pero su historial muestra a qué horas trabajas. **Probar** lo comprueba (un GET sin token a `api.github.com/repos/{dueño}/{repo}`: si responde 200, es público).
- El token se guarda **cifrado con el Android Keystore** (AES-GCM), nunca se muestra después de guardarlo y se puede borrar desde la app. La pantalla de ajustes no sale en capturas ni en recientes (`FLAG_SECURE`).
- La app solo hace **GET** a `api.github.com`, **solo por HTTPS**, sin seguir redirecciones y con un tope de 4 KiB por respuesta. No hay servidores intermedios. No usa el token OAuth de Claude Code ni llama a la API de Anthropic.
- Sin copias de seguridad en la nube (`allowBackup=false` y reglas de extracción), sin permisos aparte de Internet.
- El registro de la app tapa lo que parezca un secreto (`github_pat_…`, `ghp_`/`gho_`/`ghs_…`, `sk-ant-…`, cabeceras Bearer/Basic), aunque vaya pegado a otra palabra.
- Al pasar de la 0.1 a la 0.2, la app borra la clave de administrador de Anthropic que guardaba antes (y comprueba que su llave ya no está en el Keystore; si no pudo, lo reintenta en el siguiente arranque) y los ajustes que ya no usa.
- **Si usaste la 0.1, revoca esa clave de administrador**: la app la borró del teléfono, pero sigue valiendo en Anthropic. *Console → Settings → Admin keys*. La pantalla de ajustes lo recuerda una vez después de actualizar.

## Cómo calcula

- **Semana usada**: `semana.porcentaje` de `uso.json` (0–100), que Claude Code entrega como `rate_limits.seven_day.used_percentage`.
- **Tiempo**: la ventana semanal termina en `semana.reinicia` y empieza 7 días antes; la marca de referencia indica cuánto pasó de esos 7 días.
- **Ritmo**: uso frente a tiempo, con 5 puntos de tolerancia (más de 5 por encima: vas adelantado; más de 5 por debajo: te sobra; 100 %: límite agotado).
- Si ya pasó `reinicia`, la semana se reinició: el widget marca 0 % y «Reiniciada, esperando dato nuevo» hasta que el PC publique otra vez.
- **Sesión de 5 h**: `sesion.porcentaje`, solo mientras no haya pasado su reinicio.
- **Dato viejo**: `actualizado` tiene más de 6 h, o está más de 10 min en el futuro (reloj del PC adelantado o dato alterado: «fecha futura»).
- Si `uso.json` llega malo (una fecha fuera de rango, una versión nueva), el widget conserva el último dato bueno y muestra el motivo («Dato inválido», «Formato nuevo»); con el tiempo pasa a «dato viejo». Si falla el acceso (token rechazado o clásico, sin permiso, no encontrado), el dato se descarta.

## Código

- `dominio/` y `casos/`: reglas puras (ventana semanal, ritmo, medición), con pruebas.
- `datos/`: cliente de la API de contenidos de GitHub y lector de `uso.json`.
- `almacen/`: bóveda del token, repositorio de datos, última lectura y migración desde la 0.1.
- `widget/`: velocímetro (ángulos, marcas, zonas, colores y textos puros con pruebas; el dibujo va en un Bitmap con Canvas). `trabajo/`, `ui/`: Android.
- Módulo `logica/` (Kotlin puro, sin Android): cálculos del monitor del celular que reemplazará al velocímetro en la 0.3. La app todavía no lo usa.
- `registro/`: registro común de los Arcanos («Enviar registro» desde el ícono o desde El Mazo); la parte pura (líneas, secretos, texto para enviar) en `FormatoDeRegistro`, con pruebas.

Compila con Android Studio (AGP 9.5, compileSdk 37.1, minSdk 26). Pruebas: `./gradlew :logica:test testDebugUnitTest`. Mutación de `logica/` con [PIT](https://pitest.org) (el CI exige 90 %): `./gradlew :logica:pitest`.

## Descargar

APK firmado de la última versión de `main`: [la-fuerza.apk](https://github.com/el-ermitanho/el-ermitanho.github.io/releases/download/la-fuerza-ultima/la-fuerza.apk). Después de la primera instalación, El Mazo avisa y actualiza.
