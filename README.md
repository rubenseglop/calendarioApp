# Calendario

Aplicación de calendario nativa para Android, en español, gratuita y sin publicidad. Reúne los eventos de los calendarios del dispositivo, la agenda diaria, los cumpleaños de los contactos y widgets personalizables.

<p align="center">
  **Android 10 (API 29) o superior** · **Versión 0.9.7** · **Interfaz en español**
</p>

## Calendario y eventos
- Vista mensual con navegación entre meses y acceso rápido al día actual.
- Indicadores para días con eventos y cumpleaños.
- Lectura, creación, edición y eliminación de eventos de los calendarios configurados en Android.
- Selección de calendario al crear eventos y filtros de calendarios visibles.
- Eventos de día completo, descripción, hora de inicio y fin.
- Duración y recordatorios predeterminados configurables.

## Agenda y cumpleaños
- Agenda de los eventos del día seleccionado, agrupada por fecha.
- Cumpleaños del día y próximos cumpleaños, diferenciados de los eventos.
- Lectura opcional de fechas de nacimiento desde los contactos locales.
- Cálculo de edad cuando se conoce el año de nacimiento.
- Compatibilidad con cumpleaños sin año y con el 29 de febrero.

## Apariencia y widgets
- Tema automático, claro u oscuro.
- Colores de acento configurables.
- Primer día de la semana configurable.
- Widget de calendario mensual con navegación.
- Widgets de agenda con horizonte y cantidad de eventos configurables.
- Widget de cumpleaños.
- Ajustes individuales de widgets, incluida la transparencia.

## Sincronización y privacidad
Los eventos se gestionan mediante el proveedor de calendarios de Android (CalendarContract) y utilizan las cuentas y calendarios configurados en el dispositivo. La sincronización con Google depende de los ajustes de Android y de la cuenta.

Los cumpleaños se leen localmente desde los contactos, solo si se concede el permiso. La aplicación no envía eventos ni contactos a servidores propios.

## Requisitos y permisos
- Android 10 (API 29) o posterior.
- READ_CALENDAR y WRITE_CALENDAR para consultar y gestionar eventos.
- READ_CONTACTS opcional para mostrar cumpleaños.

## Descargar
Versión estable: **0.9.7**. [Descargar desde GitHub Releases](https://github.com/rubenseglop/calendarioApp/releases).

## Actualizaciones
Al abrirse, la aplicación comprueba GitHub Releases y avisa si hay una versión más reciente. Puedes descargar el APK y abrir el instalador del sistema; Android siempre solicita confirmación antes de instalar.

GitHub Actions compila, firma y publica las versiones. Incrementa versionCode y actualiza versionName en app/build.gradle.kts para cada lanzamiento.

## Firma de publicación
Calendario utiliza el certificado maestro común a las nueve aplicaciones Android. La clave privada se almacena como secreto de GitHub Actions y no debe subirse al repositorio. Secretos: SIGNING_KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS y KEY_PASSWORD. Mantén una copia de seguridad segura de la clave maestra.

## Compilar
Con JDK 17, Android SDK y Gradle:

~~~bash
gradle :app:assembleDebug
~~~

APK de depuración: app/build/outputs/apk/debug/app-debug.apk.

## Licencia
Consulta el archivo LICENSE para conocer los términos de distribución.

## Licencia

Este proyecto se distribuye bajo la **Apache License 2.0**. Consulta el archivo [LICENSE](LICENSE) para ver el texto completo.

Copyright 2026 rubenseglop.
