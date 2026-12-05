# Cuentas Claras para Android

Proyecto Android en Kotlin con Jetpack Compose y Material 3. Abre esta carpeta como proyecto en Android Studio. La app guarda el registro académico en el dispositivo. La pantalla de ajustes permite intercambiar copias JSON, texto o códigos QR con la web.

## Compilación

Usa JDK 17, la plataforma 37.1 del SDK y Android Studio con soporte para AGP 9.2. La app usa Kotlin 2.4.10 y Compose BOM 2026.11.01. Desde esta carpeta:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
.\gradlew.bat connectedDebugAndroidTest
```

La segunda orden necesita un emulador o dispositivo. La variante de depuración usa el identificador `co.cuentasclaras.app.debug` y se instala en paralelo. El APK de distribución mantiene `co.cuentasclaras.app`. Al actualizar la versión web empaquetada, un lector local recupera por única vez los datos académicos del origen anterior. Las pantallas de la app se dibujan con Compose.

## APK de distribución

Desde la raíz del repositorio:

```powershell
python android/build.py --sdk RUTA_AL_SDK --keystore RUTA_PRIVADA/cuentas-claras.p12
```

El script compila la variante release, la firma localmente, comprueba que el certificado coincide con el APK anterior y actualiza `descargas/Cuentas-Claras.apk`. Para firmar una compilación de Actions, añade `--unsigned RUTA/app-release-unsigned.apk`. La contraseña se solicita por terminal o se toma de la variable `CC_KEYSTORE_PASSWORD`. El flujo de GitHub compila ambas variantes y ejecuta las pruebas con un emulador.

Las lecturas con IA envían la imagen al proveedor configurado al seleccionarla. El modo de instrucciones y respuesta JSON funciona con una IA externa. Los archivos JSON omiten las credenciales. La transferencia por QR permite incluirlas de forma explícita. La clave que el usuario elige recordar se cifra con Android Keystore.
