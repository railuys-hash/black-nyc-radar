# Black NYC Radar 3.2
Free Android positioning assistant for NYC Black / Black SUV drivers. English UI; voice EN/ES. Interactive OpenStreetMap, GPS, historical ranking, hourly outlook, wait timer and public weather/event panel.
## Data and limitations
NYC TLC high-volume FHV completed trips for Uber/Lyft, all categories. Three latest available months plus the same calendar month last year (if published). Airport dropoffs TLC IDs 1,132,138; long trips >=10 miles. Hourly averages per weekday, not real-time requests or Black fares. Premium preference is a heuristic. Volume mode ranks by recent historical volume without distance penalty; airport/long modes prioritize the matching metric. Red/amber/green markers and official TLC zone polygons indicate relative rank, not surge or exact pickup locations. Weather is NWS forecast for Midtown; NYC event feed lists public permits, not hotel/convention bookings. NYC DOT recent sensor speeds (only valid readings from last 30 minutes) plus 511NY link provide traffic separately; traffic not scored. No live driver supply. GPS processed locally; map tiles use network. Use while parked. Wait timer in foreground only.
## Install
Releases are gated on TLC pipeline, unit tests, emulator test and APK compilation. Debug signing may differ between builds; uninstall older version if Android reports a signature conflict. Device microphone, TTS, GPS and Gemini Nano require physical verification. No paid services.

## Synchronization
Checks TLC, weather, permits and traffic on foreground entry and every ten minutes while active. Tap Last successful sync for each source's status, timestamps and manual refresh. Failed TLC requests retain saved history. The server checks for new TLC publications daily; trip records remain historical.
