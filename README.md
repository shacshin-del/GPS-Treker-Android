# GPS-Treker-Android

Базовое приложение Android для отслеживания GPS-положения на Kotlin.

## Требования

- Android Studio
- Android SDK Platform 35
- JDK 17

## Сборка

```powershell
.\gradlew.bat assembleDebug
```

## Возможности

- Интервал записи: 5, 10, 30, 60, 300 или 600 секунд
- Фоновая запись координат
- Автоматический KMZ-файл в папке Downloads/GPS-Treker в конце суток
- Ручной экспорт текущего трека в KMZ
