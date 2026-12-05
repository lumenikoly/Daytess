<div align="center">

# Daytess

**Активность, сон и путешествия — с Xiaomi Smart Band 10.**

Android 7.0+ · Kotlin & Jetpack Compose · Данные на телефоне

[Возможности](#возможности) · [Сборка](#сборка) · [Разработка](#разработка) · [Лицензия](#исходный-проект-и-лицензия)

</div>

Daytess — приложение для браслета с русскоязычным интерфейсом. Показывает, как прошёл день, хранит историю измерений и тренировок, собирает итоги поездок. Подключение и синхронизация работают на базе Gadgetbridge; история и расчёты остаются на телефоне.

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/today.png" alt="Сегодня: ночной пейзаж, шаги и дневная цель" width="220" /></td>
    <td align="center" width="25%"><img src="docs/screenshots/history.png" alt="История: длительность и фазы сна" width="220" /></td>
    <td align="center" width="25%"><img src="docs/screenshots/training.png" alt="Тренировки: недельная сводка и журнал занятий" width="220" /></td>
    <td align="center" width="25%"><img src="docs/screenshots/band.png" alt="Браслет: заряд, синхронизация и будильники" width="220" /></td>
  </tr>
  <tr>
    <td align="center"><b>Сегодня</b></td>
    <td align="center"><b>История</b></td>
    <td align="center"><b>Тренировки</b></td>
    <td align="center"><b>Браслет</b></td>
  </tr>
</table>

<sub>Скриншоты приложения на телефоне. Показаны демонстрационные данные отладочной сборки.</sub>

## Возможности

- **День в одном экране.** Шаги и цель, сон, пульс, стресс и кислород. Пейзаж меняется вместе со временем суток.
- **История измерений.** Графики за день, неделю и 30 дней. Выбор точки на графике, фазы сна и привычное время засыпания и подъёма.
- **Личный диапазон.** Сравнение с собственной историей: сколько обычно спишь, как меняется пульс и темп ходьбы. Пропуски измерений не считаются нулями.
- **Журнал тренировок.** Длительность, расстояние, калории и пульс; сводки по видам спорта и подробности каждого занятия.
- **Путешествия.** Дневник поездки, общие шаги и расстояние, самый активный день, сон и архив итогов.
- **Управление браслетом.** Синхронизация, поиск устройства, будильники, настройки измерений и уведомлений, циферблаты и приложения.

Проект развивается. Сопряжение и фоновая синхронизация с физическим Smart Band 10 ещё требуют проверки. Доступность настроек зависит от возможностей браслета.

## Сборка

Нужны **JDK 21**, Android SDK с платформой `platforms;android-37.0` и Build Tools `build-tools;36.0.0`. Укажите пути в `JAVA_HOME` и `ANDROID_HOME` либо задайте SDK через `local.properties`.

В корне репозитория:

```powershell
# Windows / PowerShell
.\gradlew.bat :app:assembleOpenbandDebug
```

```sh
# Linux / macOS
./gradlew :app:assembleOpenbandDebug
```

APK: `app/build/outputs/apk/openband/debug/app-openband-debug.apk`.

Установка на подключённый телефон:

```sh
adb install -r app/build/outputs/apk/openband/debug/app-openband-debug.apk
```

Идентификатор приложения — `app.openband.android`: Daytess можно установить рядом с Gadgetbridge.

## Разработка

| Модуль | Назначение |
| --- | --- |
| `band-ui` | Экраны и графики на Jetpack Compose |
| `band-api` | Модели данных и контракты |
| `app/src/openband` | Интеграция Daytess с Gadgetbridge |
| `app` | Android-приложение, Bluetooth и драйверы устройств |

Для работы над интерфейсом без браслета соберите вариант с демонстрационными данными:

```powershell
.\gradlew.bat :app:assembleOpenbandDebug -PdaytessDemo=true
```

Демонстрационные записи включаются только в debug-сборке и при отсутствии сопряжённого Mi Band 10. По умолчанию этот режим выключен.

Проверки модулей:

```powershell
.\gradlew.bat :band-api:test :band-ui:testDebugUnitTest
```

В Linux и macOS используйте `./gradlew` вместо `.\gradlew.bat`.

<details>
<summary>Обновление интерфейса через Live Edit</summary>

Откройте проект в Android Studio и выберите вариант `openbandDebug` модуля `app`. В `Settings → Editor → Live Edit` включите `Push Edits Automatically`, затем запустите приложение на телефоне с Android 11 или новее кнопкой `Run`.

Изменения тел Compose-функций применяются к запущенному приложению. После изменения сигнатур, зависимостей или ресурсов запустите `Run` ещё раз.

</details>

Подробнее: [устройство экранов](docs/design/wellness-screens.md) · [режим путешествия](TRAVEL_MODE.md) · [аналитика](ANALYTICS_CHECKLIST.md) · [план реализации](IMPLEMENTATION_PLAN.md).

## Release APK через GitHub Actions

Опубликуйте тег нужной версии, например v1.0.0. Workflow должен находиться в основной ветке репозитория.

В GitHub откройте Actions → Build release APK → Run workflow и укажите существующий тег в поле release_tag. Будет собран вариант openbandRelease из этого тега. APK доступен в артефакте Daytess-release-apk на странице завершённого запуска.

Release APK создаётся без подписи. Перед установкой и распространением подпишите его собственным постоянным ключом. Для обновлений приложения используйте тот же ключ. Версия внутри APK задаётся в app/build.gradle.kts выбранного тега.

## Исходный проект и лицензия

Daytess использует Gadgetbridge для подключения к браслету, Bluetooth-обмена, синхронизации, хранения измерений и управления устройством. Исходная база — ревизия Gadgetbridge e550703708. [Gadgetbridge на Codeberg](https://codeberg.org/Freeyourgadget/Gadgetbridge) · [Базовая ревизия](https://codeberg.org/Freeyourgadget/Gadgetbridge/commit/e550703708)

Daytess является модифицированной версией Gadgetbridge. По состоянию на 5 декабря 2026 года добавлены интерфейс Daytess на Compose, аналитика активности, сна и путешествий, адаптеры данных и вариант сборки для Xiaomi Smart Band 10. История Git Daytess начинается с отдельного начального коммита.

Daytess распространяется под GNU Affero General Public License версии 3 или, по вашему выбору, любой более поздней версии. Программа предоставляется без гарантий, включая гарантии пригодности для продажи и соответствия определённой цели. Полные условия использования, изменения и распространения приведены в [LICENSE](LICENSE).

Авторские права на исходные компоненты принадлежат их авторам. Сведения об авторах Gadgetbridge, copyright-уведомления в исходниках и условия для сторонних компонентов сохранены. [Авторы Gadgetbridge](CONTRIBUTORS.rst) · [README Gadgetbridge и лицензии стороннего кода](README.gadgetbridge.md#code-licenses) · [Лицензии графики](LICENSE.artwork) · [Лицензии библиотек](app/src/main/assets/licenses/)

При распространении APK предоставляется доступ к полным соответствующим исходникам этой версии, включая изменения Daytess и скрипты сборки, на условиях AGPL. Ссылка на соответствующий тег или архив исходников указывается рядом с APK.
