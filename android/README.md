# Cuentas Claras para Android

La APK incluye la web y guarda los datos en el almacenamiento de la aplicación. Para trasladar las notas del navegador, exporta una copia JSON desde los ajustes e impórtala en la aplicación.

## Compilar una actualización

Usa Node.js, Python 3.9 o posterior, un JDK y el SDK de Android con la plataforma 35 y Build Tools 35.0.0. Incrementa `android:versionCode` y actualiza `android:versionName` en `AndroidManifest.xml`. Firma las actualizaciones con el mismo almacén de claves que la primera versión.

```powershell
python android/build.py --sdk "RUTA_AL_SDK" --keystore "RUTA_PRIVADA/cuentas-claras.p12"
```

El script solicita la contraseña, verifica la firma y guarda el archivo en `descargas/Cuentas-Claras.apk`. El sitio y la carpeta `descargas` se publican juntos. La descarga aparece en la portada al abrirla en un navegador Android.
