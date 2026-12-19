"""Prepara Glances para que un celular con La Fuerza vea este PC.

Uso (lo llama Instalar.ps1):
    preparar.py certificado <carpeta>   crea la llave y el certificado si no existen
    preparar.py emparejar   <carpeta>   clave nueva (la anterior deja de valer), glances.conf y código QR
"""

import base64
import datetime
import ipaddress
import json
import os
import secrets
import socket
import sys
from pathlib import Path

PUERTO = 61208
MAX_DIRECCIONES = 8
LARGO_DEL_NOMBRE = 40
PRIVADAS = [ipaddress.ip_network(red) for red in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16")]


def es_privada(direccion: str) -> bool:
    return any(ipaddress.ip_address(direccion) in red for red in PRIVADAS)


def direcciones() -> list[str]:
    """Las IPv4 privadas de las tarjetas en uso: la app no acepta otras."""
    import psutil

    activas = {nombre for nombre, estado in psutil.net_if_stats().items() if estado.isup}
    todas = [d.address for nombre, lista in psutil.net_if_addrs().items() if nombre in activas
             for d in lista if d.family == socket.AF_INET]
    return [d for d in todas if es_privada(d)][:MAX_DIRECCIONES]


def codigo(nombre: str, ips: list[str], puerto: int, huella: str, clave: str) -> str:
    """El texto del QR. El formato lo comprueba CodigoDeEmparejamiento en la app."""
    limpio = "".join(c for c in nombre if c.isprintable()).strip()[:LARGO_DEL_NOMBRE] or "PC"
    datos = {"n": limpio, "d": ips, "p": puerto, "h": huella, "c": clave}
    texto = json.dumps(datos, ensure_ascii=False, separators=(",", ":"))
    return "LF1." + base64.urlsafe_b64encode(texto.encode()).decode().rstrip("=")


def configuracion(carpeta: Path, hash_de_la_clave: str, puerto: int, escuchar: str) -> str:
    return f"""# Lo genera La Fuerza (preparar.py). Los cambios a mano se pierden al volver a emparejar.
[outputs]
bind_address={escuchar}
port={puerto}
password={hash_de_la_clave}
api_doc=False
enable_mcp=False
ssl_keyfile={carpeta / 'llave.pem'}
ssl_certfile={carpeta / 'certificado.pem'}
"""


def escribir(ruta: Path, texto: str) -> None:
    """De una vez: si algo falla a medias queda el archivo anterior."""
    temporal = ruta.with_suffix(".nuevo")
    temporal.write_text(texto, encoding="utf-8")
    os.replace(temporal, ruta)


def crear_certificado(carpeta: Path) -> None:
    from cryptography import x509
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import ec
    from cryptography.x509.oid import NameOID

    if (carpeta / "llave.pem").exists() and (carpeta / "certificado.pem").exists():
        return
    llave = ec.generate_private_key(ec.SECP256R1())
    nombre = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "La Fuerza")])
    ahora = datetime.datetime.now(datetime.timezone.utc)
    certificado = (
        x509.CertificateBuilder()
        .subject_name(nombre)
        .issuer_name(nombre)
        .public_key(llave.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(ahora - datetime.timedelta(days=1))
        .not_valid_after(ahora + datetime.timedelta(days=3650))
        .sign(llave, hashes.SHA256())
    )
    escribir(carpeta / "llave.pem", llave.private_bytes(
        serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()).decode())
    escribir(carpeta / "certificado.pem", certificado.public_bytes(serialization.Encoding.PEM).decode())


def huella_del_certificado(carpeta: Path) -> str:
    from cryptography import x509
    from cryptography.hazmat.primitives import hashes

    return x509.load_pem_x509_certificate((carpeta / "certificado.pem").read_bytes()).fingerprint(hashes.SHA256()).hex()


def emparejar(carpeta: Path, escuchar: str = "0.0.0.0", puerto: int = PUERTO) -> str:
    """La clave solo viaja en el código: aquí se guarda su hash. Por eso cada código anula el anterior."""
    from glances.security import hash_password

    ips = direcciones()
    if not ips:
        raise SystemExit("Este PC no está en ninguna red privada (wifi, cable o USB). Conéctalo y vuelve a intentar.")
    clave = secrets.token_urlsafe(32)
    texto = codigo(socket.gethostname(), ips, puerto, huella_del_certificado(carpeta), clave)
    escribir(carpeta / "glances.conf", configuracion(carpeta, hash_password(clave), puerto, escuchar))
    return texto


def mostrar(texto: str) -> None:
    """En una ventana, sin dejar la imagen en el disco. Si no hay ventanas, en la consola."""
    import segno

    qr = segno.make(texto, error="l", micro=False)
    try:
        import tkinter

        ventana = tkinter.Tk()
    except Exception:
        qr.terminal(compact=True)
        return
    ventana.title("La Fuerza: escanea este código con la app")
    ventana.attributes("-topmost", True)
    imagen = tkinter.PhotoImage(data=qr.png_data_uri(scale=7, border=4).split(",", 1)[1])
    tkinter.Label(ventana, image=imagen).pack()
    tkinter.Label(ventana, text="Abre La Fuerza en el celular y toca «Escanear código».\n"
                                "No le tomes foto ni lo compartas: permite ver los datos de este PC.").pack(padx=12, pady=6)

    def copiar() -> None:
        ventana.clipboard_clear()
        ventana.clipboard_append(texto)

    tkinter.Button(ventana, text="Copiar como texto", command=copiar).pack(pady=(0, 12))
    ventana.mainloop()


def main(argumentos: list[str]) -> None:
    if len(argumentos) != 2 or argumentos[0] not in ("certificado", "emparejar"):
        raise SystemExit(__doc__)
    carpeta = Path(argumentos[1]).resolve()
    if argumentos[0] == "certificado":
        crear_certificado(carpeta)
    else:
        mostrar(emparejar(carpeta))


if __name__ == "__main__":
    main(sys.argv[1:])
