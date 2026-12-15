# Cuenta Fácil

Aplicación Android sencilla para registrar gastos personales en pesos argentinos. Sin cuentas, publicidad, servidor ni permiso de internet.

## Primera versión (0.1.0)
- Inicio con total del día y del mes, y últimos gastos.
- Alta, edición y eliminación de gastos; opción de deshacer eliminación.
- Categorías opcionales, fecha automática y fecha editable.
- Historial con búsqueda y resumen mensual por categoría.
- Room/SQLite local, importes en centavos enteros, tema claro/oscuro del sistema.
- Android 8.0 o superior.

## Compilar en GitHub
1. Crear un repositorio vacío (público o privado).
2. Subir el contenido de esta carpeta, incluyendo `.github/workflows/build.yml`.
3. Ir a Actions > Build Android APK > Run workflow (o hacer push a main/dev).
4. Descargar el artefacto `CuentaFacil-debug`, descomprimirlo e instalar el APK en Android.

GitHub Actions instala Java 17, Android SDK 35 y Gradle 8.11.1, ejecuta pruebas y lint, y compila el APK. No hace falta instalar Android Studio en la PC. El Gradle Wrapper binario no está incluido; el workflow usa una versión fijada de Gradle directamente. Para generar el wrapper posteriormente: `gradle wrapper --gradle-version 8.11.1`.

## Advertencia sobre el APK de prueba
Los APK debug de diferentes runners pueden tener firmas diferentes. No usar esta versión para datos importantes hasta configurar una firma permanente y copias de seguridad. Desinstalar la app borra los datos locales. Conservar el identificador `com.cuentafacil`, incrementar versionCode y agregar migraciones de Room para futuras versiones. No usar migraciones destructivas. El esquema inicial de Room estará disponible en el artefacto build-reports; incorporarlo al repositorio después del primer build exitoso.

## Pendiente
Firma permanente, releases automáticos, exportación CSV, backup/restauración, accesos a compras frecuentes, entrada por voz y actualizaciones desde GitHub. No se han incluido claves ni credenciales.

## Verificación manual
Registrar un gasto, cerrar y abrir la aplicación, comprobar que persiste; editarlo, cambiar su fecha, eliminarlo y deshacer; verificar totales y búsqueda; probar modo oscuro y tamaño de fuente grande. Los tests unitarios validan el formato y análisis de importes.
