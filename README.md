# Буквоград · Android TV

**An offline Russian alphabet game for children aged 4–5.** Explore letters, find the first sound in a word and build syllables using a TV remote. No account or internet connection required.

[Играть на сайте](https://azamat-n.github.io/bukvograd/) · [Скачать APK для ТВ](#скачать-демоверсию) · [Продуктовый кейс](docs/product.md) · [22 шага первого занятия](docs/lesson.md) · [Сборка](#сборка)

> **Copyright © 2026 Azamat Nugmanov. All rights reserved.**
>
> APK можно установить для себя и своей семьи. Код можно изучать и собирать локально для оценки. Для распространения копий, публикации в магазинах и коммерческого использования требуется письменное разрешение. [Условия использования / License](LICENSE)

![Выбор картинки по первому звуку](docs/hunt.png)

## Одно занятие с пультом

Ребёнок знакомится со звуком А. На экране появляются удочка, сова и арка. Нужно найти картинку, название которой начинается со звука А. Если задание вызвало трудности, игра может вернуться к этому звуку с другим примером. В конце занятия ребёнок собирает слоги и слова.

| Азбука · 33 буквы | Словарь · 109 карточек |
|---|---|
| ![Сетка букв](docs/grid.png) | ![Карточки слов](docs/album.png) |
| **Слоговой поезд** | **Итоги для родителей** |
| ![Сборка слогов](docs/train.png) | ![Итоги](docs/report.png) |

На главном экране выберите «Играть». Стрелки ← → переключают восемь занятий, OK начинает или продолжает выбранное. В «Азбуке» клавиши ↑ ↓ меняют букву, ← → листают примеры. История хранится на устройстве. У каждого занятия своя закладка, у семьи общий дневной лимит.

## Как это устроено

| Вопрос | Где посмотреть |
|---|---|
| Как подбираются задания и повторы? | [Course.kt](app/src/main/java/ru/bukvograd/Course.kt) · [Каталог](app/src/main/assets/course.json) |
| Как сохранить ответ при выходе? | [Save.kt](app/src/main/java/ru/bukvograd/Save.kt) · Room |
| Как связаны пульт, сцены и звук? | [MainActivity.kt](app/src/main/java/ru/bukvograd/MainActivity.kt) · [Scene.kt](app/src/main/java/ru/bukvograd/Scene.kt) |
| Как проверяется поведение? | [Модульные тесты](app/src/test/java/ru/bukvograd) · [Тесты на Android TV](app/src/androidTest/java/ru/bukvograd) |

## Сборка

Демонстрационная версия на основе 1.1.0. Идентификатор приложения `ru.bukvograd.demo`. Устанавливается отдельно от основной игры. Нужны JDK 17, Android SDK 36 и Android TV с Android 8.0 или новее. Для первой загрузки зависимостей нужен интернет.

```sh
git clone https://github.com/azamat-n/bukvograd.git
cd bukvograd
./gradlew testDebugUnitTest assembleDebug
```

В Windows запустите `./gradlew.bat testDebugUnitTest assembleDebug`. Путь к SDK задайте в ANDROID_HOME или local.properties. Файл появится в `app/build/v110/outputs/apk/debug/app-debug.apk`.

Для проверки на отдельном эмуляторе Android TV выполните `./gradlew connectedDebugAndroidTest`. Тесты могут изменять данные демонстрационной игры. Проверка образовательного эффекта с детьми пока не проводилась.

## Скачать демоверсию

[**Буквоград 1.1.0 для Android TV · APK**](https://github.com/azamat-n/bukvograd/releases/download/v1.1.0-demo/Bukvograd-1.1.0-demo.apk) · [Релиз и контрольная сумма](https://github.com/azamat-n/bukvograd/releases/tag/v1.1.0-demo)

Отладочная сборка для знакомства с проектом. Включает 280 локальных аудиозаписей. Для установки через ADB на подключённый тестовый телевизор или эмулятор выполните `adb install Bukvograd-1.1.0-demo.apk`.
