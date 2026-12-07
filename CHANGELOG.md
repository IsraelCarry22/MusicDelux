# Historial de versiones

Descarga el APK de cada versión en [Releases](../../releases). Para actualizar, instala el APK encima de la versión anterior
(o usa **Ajustes → Buscar actualizaciones** desde la v0.6.0).

<!-- v0.9.5 -->
## v0.9.5 — Ecualizador con más volumen

- **Ecualizador más fuerte y limpio**: antes, al subir cualquier banda, el ecualizador bajaba todo el volumen para evitar saturación, y por eso se escuchaba más bajo que otros reproductores con la misma curva. Ahora ya no resta volumen y suma una ganancia limpia de hasta 4 dB; un limitador rápido solo controla los picos que se pasarían, sin distorsión. Tus bandas y presets no cambian, y no hay barra nueva: funciona solo con el ecualizador encendido (Android 9 o superior).

<!-- v0.9.4 -->
## v0.9.4 — Menús con el color de tu tema y cola más clara

- **Menú de la canción y Detalles**: ahora usan el color de tu tema en lugar de un gris fijo, y el botón Aceptar usa tu color de acento.
- **Cola de reproducción**: la canción que suena ya no muestra la opción de quitarla al deslizarla, y su fila tiene un fondo sólido para que el nombre se lea bien.

<!-- v0.9.3 -->
## v0.9.3 — Color fijo en el reproductor

- **Mantener el color del tema al reproducir** (Ajustes → Apariencia): el reproductor, el mini reproductor y la letra usan el color sólido de tu tema en lugar de cambiar con el color de cada portada. En los temas claros los textos y botones pasan a ser oscuros para que se lean bien. Apagado, todo funciona como antes.

<!-- v0.9.2 -->
## v0.9.2 — Actualizaciones dentro de la app y portada ampliada

- **Actualizar sin salir de la app**: la versión nueva se descarga, se comprueba y se instala desde Music Delux, sin pasar por el gestor de archivos. La primera vez Android pide permitir "Instalar apps desconocidas" y confirmar; en Android 12 o superior las siguientes actualizaciones se instalan solas. Al terminar, una notificación avisa que ya tienes la versión nueva.
- **Notificación de reproducción**: ahora se ve solo la portada, ampliada para cubrir los bordes laterales (sin deformarla ni ponerle otra imagen de fondo).

<!-- v0.9.1 -->
## v0.9.1 — Colores del resumen anual y portada en la notificación

- **Tu año en música**: nuevas paletas de color en cada historia. Las formas del fondo ahora son del mismo tono que el fondo y los textos se ajustan solos para contrastar, así que todo se lee bien en cualquier pantalla.
- **Notificación de reproducción**: la portada ya no deja franjas vacías a los lados. Queda en el centro con su tamaño original y los bordes laterales se rellenan con la misma portada estirada.

<!-- v0.9.0 -->
## v0.9.0 — Temas, fotos de artistas y más

- **Temas sólidos**: 13 temas (Oscuro, Negro puro, Pizarra, Azul noche, Bosque, Vino, Café, Claro, Arena, Menta, Cielo, Lavanda y Rosa) que cambian el fondo de toda la app. En los temas claros los textos y la barra de estado se vuelven oscuros solos.
- **Fotos de artistas**: toca la foto en la página del artista (o en su menú ⋯) para buscarla en línea (Deezer, 1000 px), elegirla de la galería o del navegador. Se ve en Artistas, en "Tus artistas más escuchados" y en la página del artista.
- **Cambiar portada desde el reproductor**: mantén pulsada la portada de la canción que suena.
- **Siguiente / anterior siempre reproduce**, aunque la música estuviera en pausa.
- **Notificación**: la barra de tiempo ya no se encoge unos segundos al cambiar de canción.

**Letras**
- **Letras automáticas (LRCLIB)**: si una canción no tiene letra, se busca sincronizada en línea y se guarda en el teléfono.
- **Ajustar sincronización** ±0,5 s por canción, y **traducir la letra** al español (debajo de cada línea).

**Portadas y fotos**
- **MusicBrainz / Cover Art Archive** como tercera fuente de portadas (ideal para discos poco conocidos).
- **Arreglar fotos de artistas de todo**: pone foto a los artistas que no tienen.
- Las búsquedas masivas **siguen aunque cierres la app**, con una notificación de progreso (y botón Detener).

**Etiquetas y artistas**
- **Autocompletar / reconocer en línea** al editar etiquetas: busca por título o por el nombre del archivo y rellena título, artista, álbum, género, año y pista con un toque.
- **Biografía (Wikipedia) y artistas similares** en la página del artista; los que ya tienes se marcan y se pueden abrir.

**Reproducción**
- **Desliza una canción de la cola** a un lado para quitarla.
- **Reproducción sin fin**: al acabar la cola sigue con canciones parecidas.
- **Ecualizador automático por género** (rock, pop, reguetón, jazz…), sin cambiar el que elegiste.
- **Velocidad por canción** ("Recordar para esta canción") y **los archivos largos** (más de 20 min) siguen donde te quedaste.
- **Pantalla de bloqueo propia** (opcional): portada grande, la letra que suena y controles.

**⚠️ Importante: desinstala la versión anterior una sola vez**
- Desde esta versión Music Delux se firma con su propia clave (antes usaba una clave de pruebas de Android, que Google Play Protect marca como sospechosa). Por eso **la v0.9.0 no se instala encima de la v0.8.x**: haz un respaldo en Ajustes → Respaldo, desinstala la app, instala esta versión y restaura el respaldo. Las siguientes actualizaciones ya se instalan encima, como siempre.
- **Menos permisos**: la app ya no pide "Instalar apps desconocidas" (las actualizaciones se descargan con el gestor de descargas de Android y se instalan desde su notificación) ni "Mostrar sobre otras apps".

**Tu año en música (nuevo diseño)**
- Historias a pantalla completa con colores intensos, formas animadas y frases: minutos del año, cifras, tu género, artista y canción del año, tops, **tu personalidad musical**, mes a mes, reloj de tus horas favoritas, hábitos y un resumen final para compartir.
- **Tiempo real**: ahora se cuenta el tiempo que de verdad sonó cada canción (sin pausas ni saltos), no la suma de duraciones. El historial anterior se estima.
- Toca a la derecha para avanzar, a la izquierda para volver y mantén pulsado para pausar.

**Notificación**
- Al cambiar la portada (o las etiquetas) de una canción, la notificación del reproductor se actualiza al instante, sin cortar la música.

**Más**
- **Tema automático**: según el sistema o por horario (claro de día, oscuro de noche).
- **Compartir a Music Delux**: una imagen (portada o foto del artista) o un texto (letra) desde otra app.
- **Accesos directos** del icono: Continuar, Todo en aleatorio y Favoritas.
- **Tu semana en vivo**: tiempo escuchado por día, canción y artista de la semana.
- **Carpetas en árbol** además de la lista.
- El **respaldo** ahora incluye las fotos de artistas y los ajustes de sincronización de letras.

<!-- v0.8.3 -->
## v0.8.3 — Ajuste de widgets

- **Margen de 24 dp** arriba y abajo en cada widget.
- Todas las letras de los widgets **2 sp más pequeñas** (minimalista 2×2: título 15 sp, artista 11 sp).

<!-- v0.8.2 -->
## v0.8.2 — Widgets más finos

- **Letras y botones más pequeños** en todos los widgets (título 17 sp y artista 13 sp en el minimalista 2×2).
- **Margen arriba y abajo** en cada widget: ya no ocupan toda la celda (2×2, 2×3, 4×1…), se ven como tarjetas flotantes.
- El fondo difuminado se dibuja a la medida de la tarjeta, con las esquinas redondeadas completas.

<!-- v0.8.1 -->
## v0.8.1 — Widgets minimalistas mejorados

- **Widget minimalista 2×2** con título y artista más grandes (24 y 17 sp), botones más grandes y mejor espaciado.
- **Ya no se recorta arriba ni abajo**: el widget mide su alto real y elige el diseño normal o el compacto (en widgets muy bajos oculta el artista).
- Fondo difuminado dibujado a la medida de cada widget.
- Barra minimalista 4×1 con texto más grande.

<!-- v0.8.0 -->
## v0.8.0 — Portadas en alta calidad y navegador

- **Portadas en línea** con **iTunes** (hasta 3000 px) y **Deezer** (1000 px), gratis y sin cuentas.
- **Selector de portada**: en *Cambiar portada* ves varias opciones con su fuente y resolución; aplícala a la canción o a **todo el álbum**. También desde la galería.
- **Arreglar portadas de todo** (Ajustes → En línea): busca en segundo plano las portadas que faltan o se ven borrosas y solo las cambia si la nueva es mejor. Opción **Solo con Wi‑Fi**.
- **Sin cargas al abrir**: la app no descarga nada por su cuenta. Revisa en el teléfono qué portadas se pueden mejorar y te avisa en Ajustes (**Buscar ahora** o **Después**).
- **Navegador dentro de la app**: busca la portada en la web y mantén pulsada la imagen para usarla, o copia una letra y guárdala con un toque (desde la pantalla de letras).
- **Sin conexión, cero esperas**: si no hay Internet, todo lo en línea (también las actualizaciones) se omite al instante.
- Cola: las rayitas para arrastrar ahora están a la **izquierda**.

<!-- v0.7.0 -->
## v0.7.0 — Cola arrastrable, aleatorio real y widgets minimalistas

- **Aleatorio de verdad**: al activarlo, la cola se revuelve y muestra en orden exactamente lo que sonará después. Al desactivarlo vuelve el orden original, sin cortar la canción actual.
- **Cola nueva**: para mover una canción, arrástrala desde las rayitas (o mantén pulsada la fila) hasta donde quieras; la lista se desplaza sola en los bordes. Sin botones de subir, bajar ni quitar.
- **El reproductor se abre** al tocar una canción, además de empezar a sonar.
- Botones de **Ecualizador, Letras y Cola** solo con icono.
- **Widgets minimalistas** nuevos: 2×2 y barra 4×1 con la portada difuminada y estirada de fondo, título, artista y controles (botón de reproducir con degradado).
- Se quitó el visualizador de audio.

<!-- v0.6.0 -->
## v0.6.0 — Actualizaciones automáticas

- **Buscar actualizaciones**: nueva sección en Ajustes que revisa GitHub y avisa cuando hay una versión nueva.
- Muestra las novedades y pregunta si quieres **Instalar**, **Ahora no** u **Omitir esta versión**.
- La descarga verifica el archivo y abre el instalador de Android; tus listas, favoritos y ajustes se conservan.
- Revisión automática al abrir la app (máximo dos veces al día), con un punto de aviso en el icono de Ajustes. Se puede desactivar.
- Privacidad: Internet se usa **solo** para buscar y descargar actualizaciones. Tu música, letras y portadas siguen siendo locales.

<!-- v0.5.0 -->
## v0.5.0 — Funciones extra sin conexión

- **Guardar etiquetas dentro del archivo** (MP3, FLAC, M4A, OGG, WAV…), incluida la portada personalizada; también todas a la vez desde Ajustes.
- **Normalizar volumen**: mide cada canción (LUFS, BS.1770) y baja las más fuertes para que todas suenen parecido.
- **Sin pausas** entre pistas seguidas del mismo álbum y opción para **saltar silencios**.
- **Tu año en música**: resumen anual en tarjetas (minutos, canción y artistas del año, géneros, mes a mes, hábitos, rachas) para compartir como imagen.
- **Listas inteligentes con reglas** (género, artista, año, reproducciones, última vez escuchada, favorita…) que se actualizan solas.
- **Buscar duplicados** y borrar las copias de menor calidad.
- **Visualizador** de audio (barras o rayos alrededor del vinilo), sin permiso de micrófono.
- **Repetir tramo A‑B** desde el reproductor.
- **Modo karaoke**: la letra se va pintando mientras suena (palabra por palabra con LRC mejorado).
- **Respaldo y restauración** en un .zip: listas, favoritos, estadísticas, letras, portadas, ajustes y ecualizador.
- **Android Auto** y **widgets nuevos**: barra 4×1 y portada 2×2, con opción de fondo transparente.
- **Temas**: 8 colores de acento, acento automático según la portada y modo negro puro (AMOLED).

<!-- v0.4.0 -->
## v0.4.0 — Iconos nuevos y ecualizador de 10 bandas

- **Iconos minimalistas** de trazo fino en toda la app, el widget y la notificación.
- **Ecualizador de 5 o 10 bandas** (31 Hz – 16 kHz, ±15 dB, pasos de 0.5 dB) con escala y valores por banda.
- Presets propios en dos filas: Personalizado, Normal, Rock, Baile, Pop, R&B, Refuerzo de graves, Electrónico, Plano, Clásico, Jazz, Hip hop, Vocal y Metal.
- Preset **Rock**: 31 Hz +5 · 62 +2 · 125 −3 · 250 −6 · 500 −3 · 1k +3 · 2k +6 · 4k +8 · 8k +8 · 16k +8.
- Tus ajustes "Personalizado" se guardan aparte; limitador para evitar distorsión con realces fuertes.

<!-- v0.3.1 -->
## v0.3.1 — Correcciones

- **Mis favoritos** y todas las listas: botón **Orden** (original, título, artista, álbum, recién añadidas) junto a los filtros de género, artista y álbum.
- **Barra A–Z** también en favoritos, listas, mixes, álbumes, artistas, géneros y carpetas.
- **Corazón de favoritos** y botón de detener en los controles multimedia de Android (notificación y ajustes rápidos).
- Portadas personalizadas visibles en la notificación.

<!-- v0.3.0 -->
## v0.3.0 — Menú de canción y edición

- **Menú de canción nuevo**: detalles, compartir, *Establecer como tono*, *Cambiar portada*, *Editar etiquetas*, velocidad, temporizador, eliminar del dispositivo y volumen.
- **Detalles** de la canción (formato, tasa de bits, ruta…) con botones Editar / Aceptar.
- **Editar etiquetas** (título, artista, álbum, género, año, pista) y **portada personalizada**, con opción de restablecer.
- **Widget 4×2** con la portada estirada y difuminada, controles, progreso, favorito y detener.
- Filtros de género / artista / álbum también en *Mis favoritos* y en cada lista propia.

<!-- v0.2.0 -->
## v0.2.0 — Inicio tipo mix y fundido cruzado

- **Pantalla de inicio** con *Tus mixes*, Recomendados, Recién agregadas, Lo más escuchado del mes y de siempre, Tus artistas y "Tu mes en música".
- **Filtros** por género, artista y álbum en todas las pestañas, y **barra A–Z** para saltar por letra.
- **Fundido cruzado real** entre canciones (0–12 s) y entrada suave al cambiar de canción.
- **Animaciones** al añadir a favoritos, listas o cola.
- Reproductor con Ecualizador · Letras · Cola abajo y el resto en el menú ⋯.
- Textos e iconos en blanco.

<!-- v0.1.0 -->
## v0.1.0 — Primera versión

- Reproductor de música local para Android, sin conexión.
- Biblioteca automática: canciones, listas, carpetas, álbumes, artistas y géneros; búsqueda sin acentos; ocultar carpetas y audios cortos.
- Listas automáticas (favoritos, últimos agregados, recientes, más reproducidos) y listas propias.
- Reproductor con color de la portada, modo vinilo, aleatorio, repetir, cola editable, mini‑reproductor y controles en la notificación.
- **Letras sincronizadas** (.lrc, incrustadas o pegadas), **ecualizador** con efectos, **velocidad y tono**, **temporizador de apagado**.
