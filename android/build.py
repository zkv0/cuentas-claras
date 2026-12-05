"""Empaqueta la web actual en descargas/Cuentas-Claras.apk con el SDK de Android."""
import argparse
import getpass
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android"
DEST = ROOT / "descargas" / "Cuentas-Claras.apk"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_HOME"))
    parser.add_argument("--platform", type=Path, help="Ruta a android.jar")
    parser.add_argument("--tools", type=Path, help="Directorio de Android SDK Build Tools")
    parser.add_argument("--keystore", type=Path, required=True)
    parser.add_argument("--alias", default="cuentas-claras")
    args = parser.parse_args()
    sdk = args.sdk or Path("android-sdk")
    platform = (args.platform or sdk / "platforms/android-35/android.jar").resolve()
    tools = (args.tools or sdk / "build-tools/35.0.0").resolve()
    key = args.keystore.resolve()
    if not platform.is_file() or not (tools / "lib/d8.jar").is_file():
        parser.error("Indica el SDK con --sdk o pasa --platform y --tools.")
    if not key.is_file() or key.is_relative_to(ROOT):
        parser.error("Indica un almacén de firma existente fuera del directorio público del sitio.")
    signenv = os.environ.copy()
    if not signenv.get("CC_KEYSTORE_PASSWORD"):
        signenv["CC_KEYSTORE_PASSWORD"] = getpass.getpass("Contraseña del almacén de firma: ")
    suffix = ".exe" if os.name == "nt" else ""

    def run(*command, **kwargs):
        subprocess.run([str(arg) for arg in command], check=True, **kwargs)

    run("node", ROOT / "tools/build.mjs", cwd=ROOT)
    DEST.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        stage = Path(tmp)
        classes = stage / "classes"
        classes.mkdir()
        res = stage / "res/drawable-nodpi"
        res.mkdir(parents=True)
        shutil.copyfile(ROOT / "assets/icon-192.png", res / "icon.png")
        assets = stage / "assets"
        assets.mkdir()
        for folder in ("styles", "assets"):
            shutil.copytree(ROOT / folder, assets / folder, ignore=shutil.ignore_patterns("*.md"))
        shutil.copyfile(ROOT / "manifest.webmanifest", assets / "manifest.webmanifest")
        shutil.copyfile(ANDROID / "export.js", assets / "android-export.js")
        html = (ROOT / "index.html").read_text(encoding="utf-8")
        (assets / "index.html").write_text(html.replace("</head>",
            '<script defer src="./android-export.js"></script></head>'), encoding="utf-8")

        aapt = tools / ("aapt2" + suffix)
        run(aapt, "compile", "--dir", res.parent, "-o", stage / "res.zip")
        unsigned = stage / "unsigned.apk"
        run(aapt, "link", "-o", unsigned, "-I", platform, "--manifest", ANDROID / "AndroidManifest.xml",
            "-A", assets, stage / "res.zip")
        run("javac", "-encoding", "UTF-8", "-parameters", "-source", "8", "-target", "8", "-bootclasspath", platform,
            "-d", classes, ANDROID / "MainActivity.java")
        run("java", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--release",
            "--output", stage, *classes.rglob("*.class"))
        with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as apk:
            apk.write(stage / "classes.dex", "classes.dex")
        aligned = stage / "aligned.apk"
        run(tools / ("zipalign" + suffix), "-f", "4", unsigned, aligned)
        signer = tools / "lib/apksigner.jar"
        signed = stage / "signed.apk"
        run("java", "-jar", signer, "sign", "--ks", key, "--ks-key-alias", args.alias,
            "--ks-pass", "env:CC_KEYSTORE_PASSWORD", "--v4-signing-enabled", "false",
            "--out", signed, aligned, env=signenv)
        run("java", "-jar", signer, "verify", "--verbose", "--print-certs", signed)
        # Publish only after signature verification; replace the previous APK atomically.
        with tempfile.NamedTemporaryFile(dir=DEST.parent, suffix=".tmp", delete=False) as output:
            staged_apk = Path(output.name)
        try:
            shutil.copyfile(signed, staged_apk)
            staged_apk.replace(DEST)
        finally:
            staged_apk.unlink(missing_ok=True)
    run("node", ROOT / "tools/build.mjs", cwd=ROOT)
    print(DEST)


if __name__ == "__main__":
    main()
