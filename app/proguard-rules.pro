# Media3 / Room ya incluyen sus propias reglas de consumidor.
-keep class com.musicdelux.player.playback.PlaybackService { *; }

# jaudiotagger (escritura de etiquetas): usa clases de escritorio que Android no tiene.
-keep class org.jaudiotagger.** { *; }
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
-dontwarn org.jaudiotagger.**
