# Daytess

Daytess — Android-приложение с русскоязычным интерфейсом для Xiaomi Smart Band 10. Оно использует Bluetooth и драйверы Gadgetbridge. История активности хранится на телефоне.

В приложении есть дневные цели по активности, история сна и показателей здоровья, журнал тренировок и экран управления браслетом. Сборка и автоматические проверки пройдены. Проверка сопряжения и фоновой синхронизации с физическим браслетом ещё предстоит. [План реализации](IMPLEMENTATION_PLAN.md)

На экране «Сегодня» видны шаги относительно цели и последние измерения. В «Истории» можно нажать на столбец недели и открыть этот день. Личный диапазон рассчитывается на телефоне. [Обзор экранов](ANALYTICS_CHECKLIST.md)

## Сборка

Понадобятся Git, JDK 21 и Android SDK. Установите платформу `platforms;android-37.0` и Build Tools `build-tools;36.0.0`, укажите каталоги JDK и SDK в `JAVA_HOME` и `ANDROID_HOME`.

Из корня клонированного репозитория запустите в PowerShell:

```powershell
.\gradlew.bat :band-api:test :band-ui:testDebugUnitTest :app:assembleOpenbandDebug
```

Для Linux и macOS команда выглядит так:

```sh
./gradlew :band-api:test :band-ui:testDebugUnitTest :app:assembleOpenbandDebug
```

Готовый APK находится в `app/build/outputs/apk/openband/debug/app-openband-debug.apk`. Его можно установить рядом с Gadgetbridge благодаря отдельному идентификатору `app.openband.android`.

## Release APK через GitHub Actions

Опубликуйте тег нужной версии, например v1.0.0. Workflow должен находиться в основной ветке репозитория.

В GitHub откройте Actions → Build release APK → Run workflow и укажите существующий тег в поле release_tag. Будет собран вариант openbandRelease из этого тега. APK доступен в артефакте Daytess-release-apk на странице завершённого запуска.

Release APK создаётся без подписи. Перед установкой и распространением подпишите его собственным постоянным ключом. Для обновлений приложения используйте тот же ключ. Версия внутри APK задаётся в app/build.gradle.kts выбранного тега.

## Разработка интерфейса с Live Edit

Для обновления Compose-интерфейса на телефоне без переустановки APK используйте [Live Edit в Android Studio](https://developer.android.com/develop/ui/compose/tooling/iterative-development#live-edit).

1. Откройте проект в Android Studio Rabbit 1 или новее и дождитесь синхронизации Gradle. Укажите установленный Android SDK и JDK для Gradle.
2. В `Settings → Editor → Live Edit` выберите `Live Edit → Push Edits Automatically`.
3. Подключите телефон с Android 11 или новее через ADB, выберите вариант сборки `openbandDebug` для модуля `app` и запустите приложение кнопкой `Run` в Studio.
4. Меняйте тела Compose-функций в редакторе Studio: изменения применяются к запущенному приложению автоматически. После изменения сигнатур, зависимостей или ресурсов снова нажмите `Run`.

## Исходный проект и лицензия

Daytess использует Gadgetbridge для подключения к браслету, Bluetooth-обмена, синхронизации, хранения измерений и управления устройством. Исходная база — ревизия Gadgetbridge e550703708. [Gadgetbridge на Codeberg](https://codeberg.org/Freeyourgadget/Gadgetbridge) · [Базовая ревизия](https://codeberg.org/Freeyourgadget/Gadgetbridge/commit/e550703708)

Daytess является модифицированной версией Gadgetbridge. По состоянию на 5 декабря 2026 года добавлены интерфейс Daytess на Compose, аналитика активности, сна и путешествий, адаптеры данных и вариант сборки для Xiaomi Smart Band 10. История Git Daytess начинается с отдельного начального коммита.

Daytess распространяется под GNU Affero General Public License версии 3 или, по вашему выбору, любой более поздней версии. Программа предоставляется без гарантий, включая гарантии пригодности для продажи и соответствия определённой цели. Полные условия использования, изменения и распространения приведены в [LICENSE](LICENSE).

Авторские права на исходные компоненты принадлежат их авторам. Сведения об авторах Gadgetbridge, copyright-уведомления в исходниках и условия для сторонних компонентов сохранены. [Авторы Gadgetbridge](CONTRIBUTORS.rst) · [README Gadgetbridge и лицензии стороннего кода](README.gadgetbridge.md#code-licenses) · [Лицензии графики](LICENSE.artwork) · [Лицензии библиотек](app/src/main/assets/licenses/)

При распространении APK предоставляется доступ к полным соответствующим исходникам этой версии, включая изменения Daytess и скрипты сборки, на условиях AGPL. Ссылка на соответствующий тег или архив исходников указывается рядом с APK.
