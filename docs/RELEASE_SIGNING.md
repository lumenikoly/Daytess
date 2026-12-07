# Подпись релизов Daytess / Release signing

## Русский

Android устанавливает только подписанные APK. Debug-сборку Gradle подписывает автоматически; для релизов используется отдельный постоянный ключ.

### Однократная настройка GitHub Actions

В репозитории откройте **Settings → Secrets and variables → Actions → New repository secret** и добавьте:

| Secret | Значение |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Содержимое `private/release-signing/ANDROID_KEYSTORE_BASE64.txt` |
| `ANDROID_KEYSTORE_PASSWORD` | Поле с таким же именем в `private/release-signing/credentials.json` |
| `ANDROID_KEY_ALIAS` | Поле с таким же именем в `private/release-signing/credentials.json` |
| `ANDROID_KEY_PASSWORD` | Поле с таким же именем в `private/release-signing/credentials.json` |

Эти локальные файлы исключены из Git. Сам ключ находится в `private/release-signing/daytess-release.p12`. Сохраните папку с ключом и паролем в надёжной резервной копии. Используйте тот же ключ для следующих версий: другой ключ не позволит обновить уже установленный релиз.

После добавления секретов и публикации исправленного workflow запустите **Actions → Build release APK**, выберите обновлённую ветку и укажите нужный тег. Уже существующий релиз можно пересобрать: его APK будет заменён подписанным файлом. Workflow проверяет наличие секретов, выравнивает APK, подписывает его и проверяет подпись до загрузки в артефакты и GitHub Release. Без корректной подписи публикация не выполняется.

### Переход с debug-сборки

У debug и release разные ключи. Для перехода сохраните резервную копию данных в Daytess, убедитесь, что ZIP сохранён вне данных приложения, затем удалите debug-версию, установите подписанный релиз и восстановите копию. Разрешения телефона нужно выдать заново. Дальнейшие релизы с тем же ключом можно устанавливать поверх предыдущих.

Не публикуйте ключ, пароли или Base64-файл и не прикрепляйте их к релизу. GitHub Actions получает их только из repository secrets; временная копия ключа удаляется после подписания.

## English

Android only installs signed APKs. Gradle signs debug builds automatically; release builds use a separate permanent signing key.

In **Settings → Secrets and variables → Actions**, add the four repository secrets listed above. The Base64 file contains the encoded keystore, and `credentials.json` contains the passwords and alias. The local `private/release-signing` directory is excluded from Git. Keep a secure backup of the keystore and its password, and use the same key for every subsequent release.

After configuring the secrets and publishing the updated workflow, run **Build release APK** from the updated branch with the required release tag. An existing release can be rebuilt to replace its unsigned asset. The workflow aligns, signs and verifies the APK before publishing it. Missing credentials or an invalid signature stop publication.

Debug and release certificates differ. Before switching, export a Daytess backup outside the app's private storage, uninstall the debug build, install the signed release, restore the backup and grant phone permissions again. Later releases signed with the same key can update the installed release normally.

Never commit or publish the keystore, its Base64 encoding or passwords. The runner receives them through repository secrets and removes its temporary keystore after signing.
