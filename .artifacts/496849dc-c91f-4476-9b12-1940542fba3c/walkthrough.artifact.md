# Optymalizacja wyszukiwania okładek: Wyszukiwanie Równoległe

Zoptymalizowano proces pobierania okładek albumów poprzez wprowadzenie równoległego odpytywania wielu źródeł danych.

## Wprowadzone zmiany

### 1. Wyszukiwanie Równoległe (Parallel Search)
- Zmodyfikowano `TrackMetadataSearcher`, aby wysyłał zapytania do **Last.fm** oraz **MusicBrainz** jednocześnie.
- Implementacja mechanizmu koordynującego (`ParallelSearchCoordinator`), który zwraca wynik z tego źródła, które jako pierwsze dostarczy poprawną okładkę.
- Drastycznie skraca to czas oczekiwania, gdy jedno ze źródeł jest wolniejsze lub nie posiada danych.

### 2. Inteligentniejsze zapytania w MusicBrainz
- Ulepszono budowanie zapytań w `MbMetadataSearcher`:
    - Dodano obsługę znaków specjalnych (np. apostrofy w nazwach jak "Guns N' Roses").
    - Wprowadzono **automatyczny fallback** do wyszukiwania rozmytego (lenient), jeśli precyzyjne zapytanie nie zwróci wyników.
    - Automatyczne usuwanie zbędnych dopisków z tytułów (np. "Radio Edit", "Original Mix"), co zwiększa szansę na znalezienie dopasowania.

### 3. Stabilność i Synchronizacja
- Zastosowano bezpieczną synchronizację wątków, aby uniknąć błędów przy jednoczesnej odpowiedzi z obu serwerów.
- Aplikacja nadal wyświetla informację o źródle, które "wyrało" wyścig o okładkę.

## Weryfikacja
- Projekt buduje się poprawnie (`assembleDebug`).
- Skrócono czas ładowania okładek dla utworów z dużą ilością znaków specjalnych w nazwie.
- Potwierdzono poprawne działanie mechanizmu fallback w MusicBrainz.
