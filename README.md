# Constancia

App Android nativa (Kotlin + Jetpack Compose + Material 3) para hábitos, tareas y constancia.
**Estado: fases 1, 2, 3 y 4 (partes 1–4) completas.** Para publicarla en GitHub e instalarla en el móvil: [PUBLICAR.md](PUBLICAR.md). Arquitectura, modelo de datos y reglas en [ARQUITECTURA.md](ARQUITECTURA.md).

## Abrir y ejecutar

1. Android Studio Ladybug (2024.2) o posterior, con JDK 17.
2. *File → Open* → carpeta `constancia`. Android Studio descarga Gradle 8.11.1 según
   `gradle/wrapper/gradle-wrapper.properties`. No se incluye `gradle-wrapper.jar`: para usar `./gradlew`
   desde la terminal, ejecuta una vez `gradle wrapper` con un Gradle local.
3. Ejecuta la configuración `app` en un dispositivo o emulador con Android 8.0 o superior.

## Funcionalidades

**Hoy**: tira de fechas para corregir días pasados, barra de progreso animada, check en un toque con
háptica, "2/3 esta semana" en los hábitos semanales y tareas con prioridad y subtareas. Al tocar una tarea
se abre su editor. Con pulsación larga sobre un hábito puedes completarlo con una nota, justificar el día
(máximo 2 al mes), ver sus estadísticas o editarlo.

**Hábitos**: lista, editor completo (icono, color, categoría, fecha de inicio, frecuencia y **recordatorios**
con hora y días) y hábitos archivados que se pueden restaurar.

**Detalle de hábito**: trayectoria ("Activo desde hace 3 meses y 12 días"), racha actual y mejor racha,
fuerza (0–100), constancia de la semana, del mes y total, progreso hacia el próximo hito, **calendario mensual**
(tocar un día lo marca o desmarca), mapa de calor de 6 meses, hitos y notas.

**Progreso**: resumen global, mapa de calor del último año, evolución mensual (6 meses), hitos desbloqueados
y fila por hábito con racha y fuerza.

**Hitos**: a los 7, 21, 30, 90, 180 y 365 días de racha. Se celebran con confeti y vibración sobre
cualquier pantalla, una sola vez cada uno.

**Tareas**: secciones Hoy y vencidas, Próximas y Sin fecha. Editor con título, fecha, prioridad, subtareas
y recordatorios. Las tareas vencidas pasan solas a hoy.

**Recordatorios y notificaciones**:
- Alarmas exactas con `AlarmManager`. Si el usuario no concede "Alarmas y recordatorios", el aviso usa una ventana de 10 minutos.
- Botones **Completar** y **Posponer 1 h** en la propia notificación, sin abrir la app.
- No avisa si el hábito ya está hecho o justificado, ni si el objetivo semanal ya está cumplido.
- Las alarmas se reprograman al reiniciar el móvil, al cambiar la hora o la zona horaria y al actualizar la app.
- Mantenimiento diario con WorkManager a las 00:05: pasa las tareas vencidas, evalúa hitos y resincroniza alarmas.
- Los permisos se piden en contexto, al añadir el primer recordatorio, nunca al arrancar.

**Ajustes**: tema, Material You, reprogramación automática por defecto y copia de seguridad.

**Copia de seguridad** (Ajustes → Copia de seguridad):
- Exportar a Google Drive, por correo o al dispositivo, con contraseña opcional (AES-256-GCM).
- Restaurar sustituye todos los datos, con un aviso que muestra qué se pierde y qué entra.
- Exportación CSV: un ZIP con hábitos y sus estadísticas, registros con notas, tareas, subtareas,
  recordatorios, hitos y evolución mensual, listo para Excel.
- No hay copias automáticas (`allowBackup=false`), por decisión expresa.

**Widget de racha** al estilo de Duolingo: muestra la racha global (días seguidos cumpliendo todo lo
programado) con mensaje y colores según el estado (a salvo, en riesgo o por empezar) y la semana de lunes a domingo.
Al tocarlo se abre la app. Tiene tres tamaños y se actualiza solo.

**Accesibilidad**: descripciones para TalkBack (estado de cada hábito, días del calendario, mapas de calor,
fuerza), encabezados, áreas táctiles de 48 dp, diseño que aguanta letra grande y respeto del ajuste
"Quitar animaciones" (sin confeti ni rebotes).

**Identidad**: icono de Sísifo empujando la roca ladera arriba, con versión monocroma para los iconos
temáticos y pantalla de arranque. Hay dos alternativas listas en `res/drawable/ic_launcher_*_alt_b|c`.

## Tests

- **Unitarios** (`app/src/test`, 43 tests: los anteriores más copia de seguridad, cifrado, CSV y racha global): rachas (diarias, por días concretos y semanales, con días justificados),
  trayectoria, constancia, fuerza, hitos, mapa de calor, evolución mensual, cálculo de la próxima alarma,
  límite de justificaciones y progreso diario.
- **Instrumentados** (`app/src/androidTest`): DAOs de Room en memoria.

## Versiones

AGP 8.7.3 · Kotlin 2.1.0 · KSP 2.1.0-1.0.29 · Compose BOM 2024.12.01 · Navigation 2.8.5 · Hilt 2.54 ·
Room 2.6.1 · DataStore 1.1.1 · WorkManager 2.10.0 · Glance 1.1.1 · SplashScreen 1.0.1 · compileSdk/targetSdk 35 · minSdk 26.
