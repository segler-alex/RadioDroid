# Optymalizacja wyszukiwania okładek (Równoległe zapytania)

Obecnie aplikacja wyszukuje okładki sekwencyjnie: najpierw pyta Last.fm, a dopiero po jego niepowodzeniu (lub braku okładki) odpytuje MusicBrainz. Powoduje to zauważalne opóźnienie, zwłaszcza jeśli pierwsze źródło wolno odpowiada.

## Proponowane Zmiany

### 1. Wyszukiwanie równoległe
- [MODIFY] [TrackMetadataSearcher.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/TrackMetadataSearcher.java):
    - Zmiana logiki z sekwencyjnej na równoległą.
    - Uruchomienie zapytań do Last.fm i MusicBrainz jednocześnie.
    - Implementacja mechanizmu `ParallelCallback`, który:
        - Zwróci pierwszy pomyślny wynik zawierający okładkę.
        - Jeśli oba źródła odpowiedzą (lub zawiodą), a tylko jedno ma okładkę – zwróci ten wynik.
        - Jeśli oba zawiodą – zwróci błąd.

### 2. Poprawa zapytań w MusicBrainz
- [MODIFY] [MbMetadataSearcher.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/station/live/metadata/musicbrainz/MbMetadataSearcher.java):
    - Dodanie "rozmytego" wyszukiwania. Jeśli zapytanie z cudzysłowami (`artist:"..." AND recording:"..."`) nie zwróci wyników, spróbuj zapytania bez nich lub z operatorem rozmytym.
    - Usunięcie zbędnych znaków z zapytania (np. dodatkowe spacje, nawiasy), które mogą psuć dopasowanie w bazie MusicBrainz.

## Weryfikacja
- Sprawdzenie czasu ładowania okładki dla znanych artystów (np. Guns N' Roses).
- Upewnienie się, że informacja o źródle ("Last.fm" lub "MusicBrainz + CAA") nadal wyświetla się poprawnie w zależności od tego, kto "wyrał" wyścig o metadane.

## Otwarte pytania
- Czy preferujemy Last.fm, jeśli oba źródła zwrócą wynik w tym samym czasie? (Zazwyczaj Last.fm ma lepszej jakości grafiki, więc tak, damy mu mały priorytet w przypadku remisu).
