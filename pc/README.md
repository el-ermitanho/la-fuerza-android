# La Fuerza en el PC (Windows)

Instala [Glances](https://github.com/nicolargo/glances) en su propia carpeta para que tu celular vea la CPU, la RAM y la red de este PC.

| Quiero | Comando |
|---|---|
| Instalar y emparejar | `powershell -NoProfile -ExecutionPolicy Bypass -File .\pc\Instalar.ps1` |
| Emparejar otra vez | `powershell -NoProfile -ExecutionPolicy Bypass -File "$env:LOCALAPPDATA\LaFuerzaPC\Instalar.ps1" -Emparejar` |
| Desinstalar | `powershell -NoProfile -ExecutionPolicy Bypass -File "$env:LOCALAPPDATA\LaFuerzaPC\Instalar.ps1" -Desinstalar` |

Necesita Python 3.11 a 3.14 de 64 bits. Está probado con 3.13.

## Qué hace

1. Crea `%LOCALAPPDATA%\LaFuerzaPC` con un entorno de Python (unos 45 MB). Las versiones y sumas están fijadas en `requisitos.txt`.
2. Crea un certificado propio de este PC.
3. Abre el puerto TCP 61208 en el firewall **solo para la red local**. Es lo único que pide permiso de administrador.
4. Pone un acceso en el Inicio de Windows: arranca con tu sesión, sin ventana.
5. Muestra el código para el celular. Cada código trae una clave nueva y **anula el anterior**: un PC se ve desde un solo celular.

## Ten en cuenta

- En una red pública o compartida, los demás equipos alcanzan el puerto, aunque sin la clave no obtienen datos. Si te preocupa, desinstala o apaga la regla del firewall allí.
- `llave.pem` es la identidad del PC y no está cifrada: la protege tu cuenta de Windows.
- Si el firewall tenía bloqueado Python en redes públicas, ese bloqueo gana sobre la regla nueva. Se quita en *Firewall de Windows Defender → Permitir una aplicación*.
- Si algo falla, mira `%LOCALAPPDATA%\LaFuerzaPC\registro.txt`.

## Pruebas

Con el Python del entorno instalado: `python -m unittest discover pc/pruebas`
