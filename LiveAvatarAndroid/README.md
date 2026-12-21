# Live Avatar — Android prototype 0.1

Первый технический прототип: фронтальная камера + MediaPipe Face Landmarker.
Показывает landmarks и несколько активных blendshape-каналов. Это ещё не финальный
3D-аватар и не готовый APK.

## Требования
- Android Studio с JDK 17
- Android SDK 36
- Android 8.0+ (minSdk 26)

## Модель MediaPipe
Скачайте официальный `face_landmarker.task` из раздела Face Landmarker Models:
https://ai.google.dev/edge/mediapipe/solutions/vision/face_landmarker

Поместите файл сюда:
`app/src/main/assets/face_landmarker.task`

## Сборка
Откройте папку проекта в Android Studio и дождитесь синхронизации Gradle.
Затем соберите APK через Build → Build APK(s).

## Следующий этап
1. Проверить ориентацию/зеркальность координат на A142.
2. Подключить 3D-модель персонажа и привязать blendshapes к мимике.
3. Добавить переключение аватаров и настройки камеры.
4. После проверки производительности — аппаратное кодирование и RTMP.
