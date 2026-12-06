<img src="docs/carta.svg" width="140" align="right" alt="Carta VIII La Fuerza">

# VIII · La Fuerza

Widget de Android con dos barras:

- **Tokens**: lo que tu organización lleva gastado en la API de Anthropic desde el último reinicio, frente a un presupuesto semanal que defines tú.
- **Semana**: cuánto pasó de la semana. Con el reinicio por defecto (miércoles 21:00), el miércoles a las 21:00 marca 0 % y el miércoles siguiente a las 20:59 marca 100 %.

Debajo, el **ritmo**: si gastas más rápido que el tiempo, parejo, más despacio o si ya agotaste el presupuesto.

Es parte de los Arcanos: [El Mazo](https://github.com/el-ermitanho/mazo-android) la abre y la actualiza.

## Uso

1. Instala el APK (abajo) y abre **La Fuerza**.
2. Pega una **clave de administrador** de tu organización de Anthropic (Console → Settings → Admin keys). El informe de uso no acepta claves normales de API.
3. Escribe tu presupuesto semanal en tokens (opcional), y el día, la hora y la zona del reinicio.
4. Agrega el widget a la pantalla de inicio. Se actualiza cada 15 minutos; tócalo para actualizar al momento.

Nada viene configurado en el código: clave, presupuesto y reinicio los pone cada persona en la app.

## Seguridad

Una clave de administrador puede administrar toda la organización. Por eso:

- Crea **una clave solo para esta app** y revócala si pierdes el teléfono.
- La clave se guarda **cifrada con el Android Keystore**, nunca se muestra después de guardarla y se puede borrar desde la app.
- La app solo hace **lecturas** (GET) al informe de uso, **solo por HTTPS** a `api.anthropic.com`. No hay servidores intermedios.
- Sin copias de seguridad en la nube (`allowBackup=false` y reglas de extracción), sin permisos aparte de Internet.
- El registro de la app tapa cualquier cosa que parezca una clave.

## Cómo calcula

- Usa el [Usage API](https://platform.claude.com/docs/en/manage-claude/usage-cost-api) (`/v1/organizations/usage_report/messages`, cubetas de 1 hora). El inicio se redondea a la hora UTC: si tu reinicio no cae en hora en punto, cuenta también lo de esa primera hora.
- Tokens que cuentan: entrada sin caché y salida siempre; escrituras y lecturas de caché, según los ajustes.
- El informe de Anthropic puede tardar unos minutos en reflejar el uso más reciente.

## Código

- `dominio/` y `casos/`: reglas puras (semana, presupuesto, ritmo), con pruebas.
- `datos/`: cliente del Usage API.
- `almacen/`: bóveda de la clave y ajustes. `widget/`, `trabajo/`, `ui/`: Android.
- `registro/`: registro común de los Arcanos («Enviar registro» desde el ícono o desde El Mazo).

Compila con Android Studio (AGP 9.4, compileSdk 37, minSdk 26). Pruebas: `./gradlew testDebugUnitTest`.

## Descargar

APK firmado de la última versión de `main`: [la-fuerza.apk](https://github.com/el-ermitanho/el-ermitanho.github.io/releases/download/la-fuerza-ultima/la-fuerza.apk). Después de la primera instalación, El Mazo avisa y actualiza.
