"""Compila o firma la versión nativa de Cuentas Claras para Android."""
import argparse
import getpass
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android"
DEST = ROOT / "descargas" / "Cuentas-Claras.apk"


def run(*args, **kwargs):
    return subprocess.run([str(a) for a in args], check=True, **kwargs)


def certificate(signer, apk):
    result = run("java", "-jar", signer, "verify", "--verbose", "--print-certs", apk,
                 capture_output=True, text=True)
    match = re.search(r"^Signer #1 certificate SHA-256 digest: ([0-9a-f]+)$", result.stdout, re.M)
    if not match:
        raise ValueError("No se pudo verificar el certificado del APK.")
    return match.group(1)


def version_code(tools, apk):
    aapt = tools / ("aapt2.exe" if os.name == "nt" else "aapt2")
    info = run(aapt, "dump", "badging", apk, capture_output=True, encoding="utf-8").stdout
    match = re.search(r"^package: name='co\.cuentasclaras\.app' versionCode='(\d+)'", info, re.M)
    if not match or "application-debuggable" in info:
        raise ValueError("Se requiere la variante release de co.cuentasclaras.app.")
    return int(match.group(1))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT"))
    parser.add_argument("--tools", type=Path, help="Ruta a Android SDK Build Tools")
    parser.add_argument("--unsigned", type=Path, help="APK release compilado por Gradle o GitHub Actions")
    parser.add_argument("--keystore", type=Path, required=True)
    parser.add_argument("--alias", default="cuentas-claras")
    args = parser.parse_args()
    if not args.sdk and not args.tools:
        parser.error("Indica la ruta del SDK de Android con --sdk.")
    tools = args.tools
    if tools is None:
        available = [d for d in (args.sdk / "build-tools").iterdir()
                     if re.fullmatch(r"\d+(\.\d+)+", d.name) and (d / "lib/apksigner.jar").is_file()]
        if not available:
            parser.error("Instala Android SDK Build Tools.")
        tools = max(available, key=lambda d: tuple(int(n) for n in d.name.split(".")))
    signer = tools / "lib/apksigner.jar"
    key = args.keystore.resolve()
    if not key.is_file() or key.is_relative_to(ROOT):
        parser.error("Indica un almacén de firma privado fuera del repositorio.")
    unsigned = args.unsigned
    if not unsigned:
        wrapper = ANDROID / ("gradlew.bat" if os.name == "nt" else "gradlew")
        buildenv = os.environ.copy()
        if args.sdk:
            buildenv["ANDROID_HOME"] = str(args.sdk.resolve())
        run(wrapper, "testReleaseUnitTest", "assembleRelease", cwd=ANDROID, env=buildenv)
        unsigned = ANDROID / "app/build/outputs/apk/release/app-release-unsigned.apk"
    with zipfile.ZipFile(unsigned) as apk:
        if "classes.dex" not in apk.namelist() or "assets/index.html" in apk.namelist():
            parser.error("El archivo debe ser el APK nativo de distribución.")
    code = version_code(tools, unsigned)
    if DEST.exists() and version_code(tools, DEST) > code:
        parser.error("El APK de destino tiene un código de versión más reciente.")
    signenv = os.environ.copy()
    if not signenv.get("CC_KEYSTORE_PASSWORD"):
        signenv["CC_KEYSTORE_PASSWORD"] = getpass.getpass("Contraseña de firma: ")
    DEST.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=DEST.parent) as staging:
        signed = Path(staging) / "Cuentas-Claras.apk"
        run("java", "-jar", signer, "sign", "--ks", key, "--ks-key-alias", args.alias, "--ks-pass",
            "env:CC_KEYSTORE_PASSWORD", "--v4-signing-enabled", "false", "--out", signed, unsigned, env=signenv)
        digest = certificate(signer, signed)
        if DEST.exists() and certificate(signer, DEST) != digest:
            raise ValueError("La firma difiere del APK anterior. Revisa el almacén de claves.")
        signed.replace(DEST)
        print(f"APK verificado: {DEST}\nCertificado SHA-256: {digest}")


if __name__ == "__main__":
    main()
