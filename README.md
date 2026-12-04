# Music Delux

Reproductor de música local para Android. Tu música nunca sale del teléfono. Internet se usa solo para
actualizaciones y, cuando tú lo pides, para buscar portadas (iTunes/Deezer) o abrir el navegador; sin conexión, nada de eso se intenta.
Inspirado en reproductores tipo DDMusic, con diseño y código propios.

## Descargar

1. Ve a **[Releases](../../releases/latest)** y descarga `MusicDelux-x.y.z.apk`.
2. Ábrelo en tu Android (8.0 o superior) y permite "Instalar apps desconocidas" si te lo pide.
3. Las siguientes versiones se instalan encima, sin perder nada; la app te avisa en **Ajustes → Actualizaciones**.

Novedades de cada versión: [CHANGELOG.md](CHANGELOG.md).

**Stack:** Kotlin · Jetpack Compose (Material 3) · Media3/ExoPlayer · Room · Coil · Palette.
`minSdk 26` (Android 8) · `targetSdk 35`.

## Novedades v0.8

- **Portadas en alta calidad** (iTunes hasta 3000 px, Deezer 1000 px) con **selector** por canción o álbum.
- **Arreglar portadas de todo** en segundo plano; al abrir la app solo avisa ("Buscar ahora / Después"), no descarga nada por su cuenta.
- **Navegador integrado** para buscar portadas o letras en la web.
- Sin conexión, todo lo en línea se omite al instante.

## Novedades v0.7

- **Aleatorio real**: la cola se revuelve y muestra lo que sonará después; al desactivarlo vuelve el orden original.
- **Cola arrastrable**: mantén pulsada una canción (o usa las rayitas) y arrástrala a su nuevo lugar.
- Al tocar una canción se abre el reproductor; botones de Ecualizador · Letras · Cola solo con icono.
- **Widgets minimalistas** 2×2 y 4×1 con la portada difuminada de fondo. Se quitó el visualizador.

## Novedades v0.6

- **Actualizaciones**: Ajustes revisa GitHub, muestra las novedades y te pregunta si quieres instalar la versión nueva.

## Novedades v0.5 (todo sin conexión)

- **Etiquetas dentro del archivo**: al editar, opción "Guardar también dentro del archivo" (MP3, FLAC, M4A, OGG, WAV…),
  incluida la portada personalizada. También en el menú de la canción y en Ajustes → Herramientas (todas a la vez).
- **Normalizar volumen**: mide cada canción (LUFS, BS.1770) y baja las más fuertes. Se mide sola al sonar o toda la biblioteca desde Ajustes.
- **Sin pausas**: pistas seguidas del mismo álbum no llevan fundido; opción para **saltar silencios**.
- **Tu año en música**: resumen anual en tarjetas (minutos, canción y artistas del año, géneros, mes a mes, hábitos, racha) para compartir como imagen.
- **Listas inteligentes con reglas** (género, artista, año, reproducciones, última vez, favorita…) que se actualizan solas.
- **Buscar duplicados** y borrar las copias de menor calidad.
- **Repetir tramo A‑B** desde el botón de arriba a la derecha del reproductor.
- **Modo karaoke** con la letra "pintándose" (palabra por palabra si el .lrc lo trae).
- **Respaldo y restauración** en un .zip (listas, favoritos, estadísticas, letras, portadas, ajustes y ecualizador).
- **Android Auto** (explorar favoritos, mixes, listas, álbumes y artistas) y **widgets nuevos**: barra 4×1 y portada 2×2; opción de fondo transparente.
- **Temas**: 8 colores de acento o **automático según la portada**, y modo **negro puro (AMOLED)**.

## Novedades v0.4

- **Iconos nuevos minimalistas** (trazo fino, puntas redondeadas) en toda la app, el widget y la notificación.
- **Ecualizador de 5 o 10 bandas** (31 Hz–16 kHz, ±15 dB, pasos de 0.5 dB) con presets propios en dos filas:
  Personalizado, Normal, Rock, Baile, Pop, R&B, Refuerzo de graves, Electrónico, Plano, Clásico, Jazz, Hip hop, Vocal, Metal.
  **Rock**: 31 Hz +5 · 62 +2 · 125 −3 · 250 −6 · 500 −3 · 1k +3 · 2k +6 · 4k +8 · 8k +8 · 16k +8.
  En Android 9+ usa DynamicsProcessing con limitador; en Android 8 adapta la curva al ecualizador del teléfono.

## Novedades v0.3

- **Menú de canción nuevo**: encabezado con detalles (ⓘ) y compartir; accesos rápidos *Establecer como tono de llamada*,
  *Cambiar portada* y *Editar etiquetas*; velocidad, temporizador, configuración, **Eliminar del dispositivo** y control de volumen.
- **Detalles** en hoja inferior (formato, tasa de bits, fecha añadida, ruta…) con botones EDITAR / ACEPTAR.
- **Editar etiquetas** (título, artista, álbum, género, año, pista) y **portada personalizada**. Se guardan en la app
  (el archivo original no se toca) y se pueden restablecer.
- **Widget** 4×2: portada estirada a todo el widget, difuminada a la izquierda y nítida a la derecha,
  reproducir/pausa, anterior/siguiente, progreso, **favorito** y detener.
- Filtros por género/artista/álbum también en *Mis favoritos* y en cada lista propia.

## Novedades v0.2

- **Inicio tipo "mix"**: saludo, accesos rápidos, *Tus mixes* (por artista y género, cambian cada día),
  Recomendados para ti, Recién agregadas, Lo más escuchado **este mes**, Tus artistas más escuchados,
  Más escuchadas de **todos los tiempos**, Para volver a escuchar, Aún sin escuchar y "Tu mes en música".
- **Filtros** por género / artista / álbum en Canciones, Carpetas, Álbumes, Artistas, Géneros y en cada detalle.
- **Barra A–Z vertical** para saltar por letra (con burbuja de la letra actual).
- **Fundido cruzado real** entre canciones (dos reproductores, curva de igual potencia), 0–12 s en Ajustes;
  al saltar de canción entra con una apertura suave.
- **Animaciones**: corazón con rebote y destello; aviso flotante al añadir a favoritos, listas o cola.
- Reproductor: abajo solo Ecualizador · Letras · Cola; el resto (velocidad, temporizador, ir a álbum/artista,
  añadir a lista, compartir, detalles) en el menú ⋯ junto al botón de estilo.
- Textos e iconos ahora en blanco (antes algunos salían en negro).

## Funciones (v0.1)

**Biblioteca**
- Escaneo automático de MediaStore y re-escaneo al detectar archivos nuevos.
- Pestañas: Para ti · Canciones · Listas · Carpetas · Álbumes · Artistas · Géneros.
- Ordenar canciones (título, artista, álbum, fecha, duración), búsqueda sin acentos.
- Ocultar carpetas (p. ej. tonos, WhatsApp) e ignorar audios cortos.

**Listas**
- Automáticas: Mis favoritos, Últimos agregados, Reproducciones recientes, Más reproducidos.
- Listas propias: crear, renombrar, borrar, reordenar, añadir desde cualquier canción/álbum/carpeta.

**Reproductor**
- Fondo dinámico con el color de la portada, modo portada o **vinilo girando**.
- Aleatorio, repetir (todo / una), ±10 s, deslizar hacia abajo para cerrar.
- Mini-reproductor con progreso circular; desliza a los lados para cambiar de canción.
- Cola editable (subir, bajar, quitar, saltar).
- Notificación y controles de pantalla de bloqueo/auriculares (MediaSession).
- Recuerda la cola y la posición al reabrir la app.
- Pausa automática al desconectar los audífonos.

**Más allá del original**
- **Letras sincronizadas**: lee `.lrc` junto al archivo, letras incrustadas (ID3 USLT / FLAC) o importadas/pegadas; toca una línea para saltar a ella.
- **Ecualizador** con presets del sistema y bandas personalizadas, refuerzo de graves, virtualizador, reverberación y **amplificador de volumen**.
- **Velocidad y tono** independientes (0.5×–2×).
- **Temporizador de apagado** con desvanecimiento suave del volumen.
- Compartir archivo, ver detalles técnicos de la canción.

## Compilar

Requiere JDK 17+ y Android SDK (platform 35). Ajusta `local.properties` (`sdk.dir=`) si tu SDK está en otra ruta.

```powershell
.\gradlew assembleDebug     # app\build\outputs\apk\debug\app-debug.apk
.\gradlew assembleRelease   # app\build\outputs\apk\release\app-release.apk (optimizado, firmado con la clave debug)
```

**Publicar una versión:** sube `versionCode`/`versionName` en `app/build.gradle.kts`, compila, agrega la sección a
`CHANGELOG.md` y crea la release con el APK (`gh release create vX.Y.Z MusicDelux-X.Y.Z.apk --notes-file notas.md`).
Todas las versiones deben firmarse con la **misma clave** para que se actualicen encima.

## Estructura

```
app/src/main/java/com/musicdelux/player/
├─ MusicApp.kt / MainActivity.kt   arranque, permisos, contenedor de dependencias
├─ data/        MediaScanner, MusicRepository, Room (listas, favoritos, historial), portadas
├─ playback/    PlaybackService (Media3), PlayerConnection, efectos de audio, temporizador
├─ lyrics/      cargador y parser de letras (.lrc, ID3, FLAC)
└─ ui/          Compose: home, detail, player, equalizer, search, settings, components
```
