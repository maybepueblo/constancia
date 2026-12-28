# Constancia: arquitectura, modelo de datos y plan por fases

> Estado: **fases 1, 2, 3 y 4 (copias, widget, accesibilidad, identidad) implementadas.** Las secciones de abajo describen el diseño; la sección 5 recoge las reglas finales.

## 1. Estructura de paquetes

Un único módulo Gradle `:app`, con las capas separadas por paquetes. Para una app personal es la opción
más simple. Si más adelante hace falta, cada paquete raíz puede pasar a ser su propio módulo (`:domain`, `:data`…)
sin cambiar las dependencias entre capas.

```
com.constancia.app
├── ConstanciaApp.kt                 @HiltAndroidApp
├── MainActivity.kt                  edge-to-edge + NavHost
│
├── core/                            utilidades transversales, sin lógica de negocio
│   ├── time/   DayOfWeekMask, TimeProvider (Clock + ZoneId inyectables → tests deterministas)
│   └── coroutines/   @IoDispatcher, @DefaultDispatcher, @ApplicationScope
│
├── domain/                          Kotlin puro (sin android.*)
│   ├── model/   Habit, HabitFrequency (sealed), HabitLog, Task, Subtask, Reminder, Milestone, enums
│   ├── repository/   HabitRepository, TaskRepository, ReminderRepository, StatsRepository (interfaces)
│   ├── stats/   StreakCalculator, ConsistencyCalculator, TrajectoryCalculator, MilestoneEvaluator  ← Fase 2
│   └── usecase/
│       ├── habit/   CreateHabit, UpdateHabit, ArchiveHabit, ToggleHabitLog, SetLogNote, ObserveHabitsForDate
│       ├── task/    CreateTask, ToggleTask, RescheduleTask, RollOverOverdueTasks, ObserveTasksForDate
│       └── today/   ObserveTodayOverview (hábitos + tareas + progreso del día)
│
├── data/
│   ├── local/
│   │   ├── db/         ConstanciaDatabase, Converters, migrations/
│   │   ├── entity/     HabitEntity, HabitLogEntity, TaskEntity, SubtaskEntity, ReminderEntity, MilestoneEntity
│   │   ├── dao/        HabitDao, HabitLogDao, TaskDao, ReminderDao, MilestoneDao
│   │   ├── relation/   HabitWithLogs, HabitWithReminders, HabitWithMilestones, TaskWithSubtasks, DailyCompletionCount
│   │   └── datastore/  UserPreferencesDataSource (tema, primer día de semana, auto-reprogramar por defecto…)
│   ├── mapper/         Entity ↔ Domain
│   └── repository/     implementaciones de domain.repository
│
├── notification/                     ← Fase 3
│   ├── NotificationChannels, ReminderNotifier
│   ├── alarm/      AlarmScheduler (interface) + ExactAlarmScheduler
│   ├── receiver/   ReminderAlarmReceiver, NotificationActionReceiver, RescheduleReceiver (boot/hora)
│   └── worker/     DailyMaintenanceWorker (rollover tareas + resync alarmas + evaluación hitos)
│
├── di/   DatabaseModule, DataStoreModule, RepositoryModule, DispatchersModule, TimeModule, (AlarmModule F3)
│
└── ui/
    ├── theme/        Color, Type, Theme (Dynamic Color + claro/oscuro)
    ├── navigation/   rutas type-safe (@Serializable), ConstanciaNavHost, BottomBar
    ├── components/   HabitCheckRow, TaskRow, DayProgressIndicator, DateStrip, PriorityChip, EmptyState…
    ├── today/        TodayScreen, TodayViewModel, TodayUiState
    ├── habit/        editor/ (crear/editar, bottom sheet rápido), detail/ (F2: calendario, notas, estadísticas)
    ├── task/         TaskListScreen, QuickAddTaskSheet
    └── progress/     ProgressScreen, Heatmap, MilestoneBadge (F2)
```

Reglas de dependencia: `ui → domain ← data`. Los ViewModels solo hablan con casos de uso. Los repositorios
exponen `Flow` de modelos de dominio, nunca entidades. Hilt une las implementaciones con sus interfaces.

## 2. Modelo de datos (tal como nació, Room v1; ver los cambios en 8 y 9)

| Tabla | Propósito | Claves e índices |
|---|---|---|
| `habits` | Definición del hábito: nombre, categoría, icono, color, `start_date`, frecuencia | `(archived, sort_order)`, `category` |
| `habit_logs` | 1 fila = 1 día cumplido (`DONE`) o justificado (`SKIPPED`) + nota | FK cascade → habits; **único `(habit_id, date)`**; `date` |
| `tasks` | Tareas puntuales: fecha, prioridad, completado, auto-reprogramación | `(completed, due_date)`, `completed_at` |
| `subtasks` | Checklist de una tarea | FK cascade → tasks; `(task_id, position)` |
| `reminders` | Hora + días activos; pertenece a un hábito **o** a una tarea | 2 FK nulables cascade; `enabled` |
| `milestones` | Hitos desbloqueados + flag `celebrated` | FK cascade → habits; **único `(habit_id, type)`** |

### Decisiones clave

- **Los logs son la única fuente de verdad.** Rachas, trayectoria y % de consistencia **no se guardan**:
  se calculan en `domain/stats` a partir de los logs. Así nunca se desincronizan, y corregir un día
  pasado recalcula todo automáticamente. Para cientos de días por hábito, el cálculo en memoria cuesta menos de un milisegundo.
- **Ausencia de fila = no cumplido.** No se generan filas "pendiente" ni "fallo" cada día, y por eso
  tampoco hace falta un proceso nocturno para crearlas.
- **`SKIPPED` (día justificado):** no suma ni resta. Se excluye del denominador y no rompe la racha.
  Es la base de "no penalizar un fallo puntual".
- **Fechas como `LocalDate` → epochDay.** Un día de hábito es un día civil, no un instante, así que no le afectan
  los cambios de zona horaria ni de horario de verano. Los `Instant` se reservan para auditoría (creación, completado).
- **Días de la semana como máscara de bits.** Permite filtrar en SQL los hábitos programados hoy:
  `(days_of_week & :dayBit) != 0`.
- **Prioridad como Int**, para `ORDER BY priority DESC`.
- **Hitos persistidos**: un logro no desaparece si después se rompe la racha, y solo se celebra una vez.
- **Archivar en vez de borrar** hábitos: se conserva el historial. Borrar elimina en cascada logs, recordatorios e hitos.
- `exportSchema = true` + migraciones explícitas. Nunca `fallbackToDestructiveMigration` en release.

## 3. Plan de desarrollo por fases

Cada fase termina en un build que compila y funciona.

### Fase 1: Base, persistencia y pantalla "Hoy"
1. Gradle con version catalog: Kotlin 2.x + Compose compiler plugin, AGP, Compose BOM, Material 3,
   Navigation Compose (rutas type-safe con kotlinx.serialization), Hilt + KSP, Room (KSP, `room.schemaLocation`),
   DataStore Preferences, lifecycle-runtime-compose. minSdk 26, sin desugaring.
2. `ConstanciaApp` (Hilt), `MainActivity` edge-to-edge, tema M3 con Dynamic Color y claro/oscuro.
3. Room (este esquema) + módulos Hilt + `TimeProvider` inyectable.
4. Modelos de dominio, mappers, repositorios y casos de uso de hábitos y tareas.
5. Navegación con barra inferior: **Hoy · Hábitos · Tareas · Progreso** (Progreso queda como placeholder hasta la F2).
6. **Pantalla Hoy**: tira de fechas para navegar y corregir días pasados, barra de progreso del día animada,
   hábitos con check en un toque (háptica + `animateContentSize`), contador "2/3 esta semana" en los hábitos semanales,
   tareas con prioridad, subtareas expandibles y botón "Mañana".
7. Alta rápida en un bottom sheet desde el FAB (hábito o tarea en menos de 3 s, con valores por defecto razonables), editor
   completo de hábito y nota opcional al marcar (pulsación larga).
8. Rollover de tareas vencidas al abrir la app.
9. Tests: Room (DAO en memoria) y ViewModel de Hoy.

**Criterio de cierre:** crear hábitos y tareas, marcarlos y corregir días anteriores, con todo persistido offline.

### Fase 2: Estadísticas, trayectoria e historial
1. `domain/stats` en Kotlin puro con tests unitarios exhaustivos:
   - `StreakCalculator`: racha actual y mejor racha según la frecuencia (días programados para diario o días concretos,
     semanas cumplidas para X veces por semana), respetando `SKIPPED`. Hoy aún no cuenta como fallo.
   - `TrajectoryCalculator`: `Period` desde `start_date` → "3 meses y 12 días" (con plurales mediante recursos).
   - `ConsistencyCalculator`: % semanal, mensual y global = cumplidos / programados (sin justificados), más una
     **puntuación de fuerza** con media móvil exponencial. Un fallo aislado la baja poco y la constancia la sube.
   - `MilestoneEvaluator`: inserta hitos con `insertIfAbsent` tras cada toggle.
2. Detalle de hábito: cabecera de trayectoria, rachas, calendario mensual paginado (marcar días desde él)
   y lista de notas.
3. Pestaña Progreso: heatmap tipo contribuciones (Canvas en Compose, 52 semanas), resumen por hábito,
   hitos desbloqueados y evolución mensual.
4. Celebración de hitos: `AnimatedVisibility`, confeti ligero en Canvas y háptica `CONFIRM` en API 30+.

### Fase 3: Notificaciones nativas con acciones rápidas
1. Canales de notificación y permiso `POST_NOTIFICATIONS` (Android 13+) pedido con contexto, no al arrancar.
2. Alarmas exactas: `SCHEDULE_EXACT_ALARM`. En Android 14+ viene denegado por defecto en instalaciones nuevas, así que
   hay que comprobar `canScheduleExactAlarms()`, llevar al usuario a ajustes y, si lo rechaza, usar `setWindow` como alternativa.
   No se usa `USE_EXACT_ALARM`, porque Google Play lo reserva para apps de alarma o calendario.
3. `ExactAlarmScheduler` con `setExactAndAllowWhileIdle` y una sola alarma "siguiente ocurrencia" por recordatorio,
   que se reprograma al dispararse. El `requestCode` es el id del recordatorio.
4. `ReminderAlarmReceiver`: si el hábito ya está hecho hoy, no notifica.
5. `NotificationActionReceiver` (`goAsync` + corrutina): **Completar** registra el log o marca la tarea;
   **Posponer 1 h** guarda `snoozed_until` y programa una alarma puntual.
6. `RescheduleReceiver`: `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED` y `MY_PACKAGE_REPLACED` → resincronizar.
7. `DailyMaintenanceWorker` (WorkManager, periódico de 24 h, poco después de medianoche): rollover de tareas,
   resincronización de alarmas como red de seguridad y evaluación de hitos.

## 4. Decisiones abiertas (a validar)

1. ✅ **Hitos = racha actual.** El hito de N días se desbloquea cuando la racha actual alcanza N días naturales
   (desde el primer día de la racha hasta hoy). Así, un hábito de L-X-V también llega a "30 días" en 30 días reales.
   Si la racha se rompe, los hitos ya conseguidos se conservan (cada hito se gana una sola vez por hábito).
2. ✅ **Días justificados (`SKIPPED`)**: sí, con un **límite de 2 por hábito y mes natural** (`JustificationPolicy.MAX_PER_MONTH`),
   aplicado en `JustifyDayUseCase`. Se hace con pulsación larga sobre el hábito → "Justificar este día". Quitar una justificación devuelve el cupo.
   Si al final se cumple un día justificado, tocar el check lo convierte en cumplido.
3. ✅ **Tareas sin fecha**: sí. Van en la bandeja "Sin fecha" de la pestaña Tareas (`due_date` nulo) y no aparecen en Hoy.
4. ✅ Paquete: `com.constancia.app`.

## 5. Reglas implementadas (fases 2 y 3)

### Rachas (`domain/stats/HabitStatsCalculator`)
- **Hoy no rompe la racha** mientras no termine el día: si ayer cumpliste y hoy aún no, la racha sigue.
- **Días justificados**: congelan la racha. No la rompen, no suman días y no cuentan en la constancia.
- **Diarios y días concretos**: un día programado sin registro rompe la racha. La racha se mide en días
  naturales desde el primer cumplimiento, descontando los días justificados. Un hábito de L-X-V llega a
  "30 días" en 30 días reales.
- **X veces por semana**: la unidad es la semana (lunes a domingo). Una semana pasada incompleta rompe
  la racha al terminar; la semana en curso queda pendiente. Los días justificados reducen el objetivo de su semana
  y la primera semana parcial exige como mucho los días disponibles.
- **Hitos**: se desbloquean cuando la racha actual alcanza 7, 21, 30, 90, 180 o 365 días. Se guardan (no se
  pierden si la racha se rompe), se celebran una vez y se evalúan tras cada registro, al abrir la app y en el
  mantenimiento diario.

### Métricas
- **Constancia** = cumplidos / esperados, sin días justificados ni el día de hoy si está pendiente. En los hábitos semanales,
  la semana en curso se prorratea por los días transcurridos.
- **Fuerza** (0–100): media móvil exponencial con vida media de 14 ocurrencias (o 4 semanas). Un fallo aislado
  resta entre 1 y 6 puntos; la constancia la sube de forma sostenida.
- **Mapa de calor global**: cumplidos / esperados por día. Los hábitos semanales solo cuentan el día en que se hacen.

### Recordatorios (`notification/`)
- Una alarma "siguiente ocurrencia" por recordatorio (`requestCode` = id). Al dispararse se reprograma la siguiente.
- `NextTrigger` (dominio, testeado) calcula la próxima hora: respeta los días del recordatorio, los días
  programados del hábito, la fecha de inicio, el archivado y los aplazamientos guardados (`snoozed_until`).
- Receivers y worker obtienen dependencias con un `@EntryPoint` de Hilt, sin `@AndroidEntryPoint` ni `@HiltWorker`,
  así que no hace falta `hilt-work` ni un `Configuration.Provider`.

## 6. Fase 4

- **Copias** (`data/backup`): `BackupFile` v1 en JSON (fechas ISO, ids conservados). Con contraseña se cifra con
  AES-256-GCM y una clave derivada con PBKDF2-HMAC-SHA256 (120 000 iteraciones); GCM detecta la contraseña errónea
  y la manipulación. La importación valida todo antes de tocar la base de datos y reemplaza en una sola transacción
  (`BackupDao.replaceAll`): si falla algo, los datos actuales quedan intactos. Después se reprograman las alarmas.
- **Racha global** (`GlobalStreakCalculator`): un día cuenta si se cumplen todos los hábitos diarios o de días
  concretos programados (los justificados no se exigen). Los hábitos semanales no se exigen por día, pero hacer uno
  convierte un día de descanso en día completo. Hoy pendiente no rompe la racha.
- **Widget** (`widget/`): Glance con `SizeMode.Responsive` (pequeño, mediano y grande). `WidgetSync` observa los
  historiales y redibuja solo si cambia lo que se ve. El cambio de día lo cubre el worker de las 00:05.
- **Distribución**: GitHub Actions (`.github/workflows/release.yml`) compila, prueba, firma y publica el APK al
  subir una etiqueta `vX.Y.Z`. La firma se lee de variables de entorno o de `keystore.properties`. Guía en `PUBLICAR.md`.

## 7. Versión 1.1

- **Motor de color** (`core/color`, Kotlin puro y testeado). `ThemePalette.build(colores, oscuro)` genera
  todos los roles de Material 3 a partir de las cinco zonas. Los acentos tienen al menos un contraste de 3:1
  con el fondo, el texto al menos 4.5:1 y las tarjetas siempre se distinguen del fondo. En modo oscuro, los
  fondos claros se oscurecen conservando el tono.
- **Preferencias**: `theme_preset` y `theme_colors` en DataStore. El antiguo interruptor de Material You pasa
  a ser un tema más. Editar una zona cambia al tema "Personalizado".
- **Widget**: `WidgetRenderer` dibuja la escena (lienzo de 200×200, escalado) en un Bitmap a la medida exacta
  (`SizeMode.Exact`, máximo 720 px de lado). `widgetPose()` decide la postura y `ThemePalette.widgetGradient`
  el degradado por estado. `WidgetSync` también redibuja si cambia el color del widget.

## 8. Versión 1.2

- **Base de datos v2** (`MIGRATION_1_2`): añade `habit_schedules` (hábito, desde qué día, frecuencia, en pausa). Solo
  hay filas si el hábito cambió alguna vez; sin filas, la frecuencia actual vale para todo su pasado.
- **`HabitTimeline`** dice qué regla regía cada día. La usan rachas, constancia, fuerza, mapas de calor, calendario,
  la pantalla Inicio y la racha global. La pausa (archivado) cierra la racha, pero no cuenta como fallo.
- Una semana partida por un cambio exige la parte proporcional del objetivo, redondeada hacia abajo.
- **Cambio de día**: `TimeProvider.observeToday()` en pantallas abiertas y `MidnightAlarm` con la app cerrada.
  WorkManager queda como red de seguridad.
- **Widget**: los datos se observan dentro de `provideContent`, porque Glance no repite `provideGlance` mientras su
  sesión sigue abierta.
- **Hilos**: estadísticas, cifrado y JSON se calculan fuera del hilo de la interfaz.
- **Cifrado**: 600 000 iteraciones de PBKDF2. Las copias antiguas se abren igual, porque el número va en el archivo.
- **CI** (`.github/workflows/ci.yml`): tests y compilación en cada subida a `main`.

## 9. Versión 1.3

- **Base de datos v3** (`MIGRATION_2_3`): solo columnas nuevas. `habits`: `kind`, `target_amount`, `unit`, `day_part`.
  `habit_logs`: `amount`. `tasks`: `repeat_rule`, `repeat_day`, `next_task_id`. Copia de seguridad v3.
- **`LogStatus`** gana `PARTIAL` (a medias) y `RELAPSED` (recaída). Ningún cálculo lee los registros en bruto:
  `HabitStatsCalculator.effectiveStatuses` (o `HabitHistory.statuses`) los traduce antes. A medias es no cumplido; en lo que
  se evita, todo día pasado sin recaída es un día cumplido y hoy queda abierto hasta que acaba.
- **Racha global** (`GlobalStreakCalculator`). Hoy: `COMPLETE` solo si no falta nada de Inicio. Días pasados: los
  semanales se juzgan por semanas completas (`failedWeekEnds`). `atRisk` distingue "si no lo haces, pierdes la racha" de
  "queda un semanal con margen".
- **Tareas repetidas** (`RepeatSchedule`, `TaskDao.completeAndRepeat`): solo hay una instancia abierta por serie. La fecha
  sale de la original, no de la pospuesta, y `repeat_day` recuerda el 31 tras un mes corto.
- **Temporizador** (`timer/HabitTimer`): guarda la hora de inicio en DataStore. La cuenta la pinta el sistema en la
  notificación y una alarma lo termina, así que no hace falta un servicio en primer plano.
- **Arte** (`core/art`): `SisyphusArt` define las escenas como datos en Kotlin puro y `ArtRenderer` las pinta en
  cualquier `Canvas` (widget, tarjeta principal, montaña, imagen compartida). Los vectores del icono, de la notificación y
  de la vista previa salen de esos mismos datos.
- **Patrones** (`PatternsCalculator`): 12 semanas, mínimos de muestra y diferencias de 20–30 puntos. Con cuatro hábitos
  al azar, menos de uno de cada diez casos da una pareja falsa (hay un test que lo vigila).
- **Bloqueo** (`ui/lock/AppLock`): usa la seguridad del móvil, sin claves propias. Vuelve a pedirse tras un minuto fuera.
