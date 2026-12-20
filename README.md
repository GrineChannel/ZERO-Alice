# ZERO: Alice

### ZERO Project
Всё начинается с нуля.

ZERO: Alice — персональный ИИ-помощник
для Android.

## Основные компоненты
- Alice AI
- Local AI Engine
- Cloud AI Engine
- Long-Term Memory
- Voice Assistant
- 3D Avatar
- Autonomous Engineering

## Developer
GrineChannel

## Studio
ZERO Project
## Установка и проверка на Android

- [Пошаговая инструкция для тестирования с телефона](docs/ANDROID_TESTING.md)
- [Сборки и APK в GitHub Actions](https://github.com/GrineChannel/ZERO-Alice/actions/workflows/android.yml)

Успешная сборка не заменяет проверку приложения на устройстве.

## Независимое ядро

Чат отправляет подготовленный локальный запрос через `AliceCoreApi` из отдельной библиотеки [my_aiAlice](https://github.com/GrineChannel/my_aiAlice). Модель Gemma, её загрузка, управление сессией, анализ памяти и интерфейс остаются в Android-приложении. Облачный провайдер не подключён; в этом адаптере используется только локальная генерация.

CI берет ядро по неизменяемому SHA `1c1b72215a4b571c8b2b8ebf0f85f373e578551f`, проверяет его модульные тесты, собирает AAR и подключает его к приложению. Для локальной сборки разместите AAR, собранный из этой ревизии, в `app/libs/alice-core.aar` (Gradle 8.9, Java 17, Android SDK 35). Бинарник не хранится в Git. Изменение закреплённой ревизии требует повторной проверки обоих проектов.

Интеграционные тесты с реальной моделью на смартфоне по-прежнему необходимы; JVM-тесты моста используют тестовый адаптер.
