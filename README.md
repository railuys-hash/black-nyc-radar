# Black NYC Radar
Aplicación Android para orientar conductores Black y Black SUV en Manhattan. Datos históricos de viajes completados Uber/Lyft publicados por TLC; no mide solicitudes en vivo, vehículos disponibles, ni clase Black. Las recomendaciones son heurísticas, no probabilidades. GPS se procesa en el dispositivo. No requiere API de pago.
## APK
Actions > Build and update > último run exitoso > Artifacts > Black-NYC-Radar. Descomprime el ZIP e instala el APK de prueba en Android. La firma de depuración del runner puede cambiar entre builds; para actualizaciones de APK se necesita una firma persistente. Los datos se actualizan independientemente del APK.
## Datos
El workflow semanal consulta los archivos mensuales oficiales, resume los últimos tres meses disponibles y publica data/radar.json en este repositorio. Si falla, conserva la última versión. La app muestra la fecha de origen y obtiene el JSON al abrir. Sin datos, solo muestra heurística premium explícitamente etiquetada.
## Pruebas
El workflow ejecuta pruebas del motor y compila el APK. GPS, reconocimiento de voz, TTS y Gemini Nano requieren prueba en dispositivo físico. Mapa esquemático, no para navegación; enlaces abren Google Maps. Usar estacionado.
