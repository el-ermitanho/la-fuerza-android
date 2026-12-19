"""Con el Python del entorno de Glances: python -m unittest discover pc/pruebas"""

import base64
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import preparar


def abrir(codigo):
    cuerpo = codigo.removeprefix("LF1.")
    return json.loads(base64.urlsafe_b64decode(cuerpo + "=" * (-len(cuerpo) % 4)))


class PrepararTest(unittest.TestCase):
    def test_solo_redes_privadas(self):
        for d in ("10.0.0.1", "172.16.0.1", "172.31.0.1", "192.168.1.1"):
            self.assertTrue(preparar.es_privada(d), d)
        for d in ("8.8.8.8", "172.32.0.1", "127.0.0.1", "169.254.1.1"):
            self.assertFalse(preparar.es_privada(d), d)

    def test_codigo(self):
        codigo = preparar.codigo("Sala ñ", ["10.0.0.5"], 61208, "ab" * 32, "clave")
        self.assertNotIn("=", codigo)
        self.assertEqual({"n": "Sala ñ", "d": ["10.0.0.5"], "p": 61208, "h": "ab" * 32, "c": "clave"}, abrir(codigo))

    def test_el_nombre_se_limpia_y_se_recorta(self):
        self.assertEqual("ab", abrir(preparar.codigo("a\nb", [], 1, "", ""))["n"])
        self.assertEqual(40, len(abrir(preparar.codigo("x" * 60, [], 1, "", ""))["n"]))
        self.assertEqual("PC", abrir(preparar.codigo(" ", [], 1, "", ""))["n"])

    def test_emparejar_guarda_solo_el_hash_y_anula_la_clave_anterior(self):
        from glances.security import verify_password

        with tempfile.TemporaryDirectory() as d:
            carpeta = Path(d)
            preparar.crear_certificado(carpeta)
            huella = preparar.huella_del_certificado(carpeta)
            preparar.crear_certificado(carpeta)
            self.assertEqual(huella, preparar.huella_del_certificado(carpeta), "el certificado no se reemplaza")
            viejo = abrir(preparar.emparejar(carpeta))
            nuevo = abrir(preparar.emparejar(carpeta))
            conf = (carpeta / "glances.conf").read_text(encoding="utf-8")
            guardado = next(l for l in conf.splitlines() if l.startswith("password=")).removeprefix("password=")
            self.assertEqual(huella, nuevo["h"])
            self.assertNotIn(nuevo["c"], conf)
            self.assertTrue(verify_password(nuevo["c"], guardado))
            self.assertFalse(verify_password(viejo["c"], guardado))


if __name__ == "__main__":
    unittest.main()
