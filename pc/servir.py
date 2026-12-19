"""Arranca Glances sin ventana. Con pythonw no hay consola, y Glances no arranca si no tiene dónde escribir."""

import runpy
import sys
from pathlib import Path

CARPETA = Path(__file__).resolve().parent

if __name__ == "__main__":
    # Se empieza de nuevo en cada arranque: así el registro no crece sin fin.
    sys.stdout = sys.stderr = open(CARPETA / "registro.txt", "w", encoding="utf-8", buffering=1)
    sys.argv = ["glances", "-s", "-C", str(CARPETA / "glances.conf"),
                "--disable-plugin", "all", "--enable-plugin", "cpu,mem,network", "--disable-webui"]
    runpy.run_module("glances", run_name="__main__")
